package lu.unreal.omnius.species;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * Groups genomes into species of similar ones, and keeps track of the species over time. Call {@link #assign} with
 * all current genomes whenever the species should be brought up to date, such as once per generation.
 *
 * <p>Each species has a representative, one of its members at the last assignment. The {@link Neat} must still know
 * the numbers of the representatives at the next one, so if you call {@link Neat#forgetExcept}, list them along
 * with the living genomes, or make sure that they are among these. If a representative was forgotten, assign throws
 * an exception. {@code assign(List.of())} starts over by dropping all species.
 *
 * <p>The random choices come from the {@linkplain Neat#random() generator of the Neat}, so the same seed and calls
 * always give the same species.
 *
 * <p>Not thread-safe: only one thread may use an instance, or its Neat, at a time.
 */
public final class Speciation {
    private static final String FORMAT = "omnius-speciation";
    private static final int FORMAT_VERSION = 1;

    private final Neat neat;
    private final SpeciationSettings settings;
    /** The living species, by id. */
    private final List<Species> species = new ArrayList<>();
    private int nextId;
    private double threshold;

    private Speciation(Neat neat, SpeciationSettings settings) {
        this.neat = neat;
        this.settings = settings;
        threshold = neat.settings().compatibilityThreshold();
    }

    /**
     * Starts without any species, with the compatibility threshold of the Neat's settings.
     *
     * @param neat the run whose genomes are grouped
     * @param settings how the threshold is adjusted
     * @return the new instance
     * @throws IllegalArgumentException if an argument is {@code null}, or the threshold is to be adjusted and
     *         starts below its minimum
     */
    public static Speciation create(Neat neat, SpeciationSettings settings) {
        if (neat == null) {
            throw new IllegalArgumentException("neat must not be null");
        }
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        double start = neat.settings().compatibilityThreshold();
        if (settings.targetSpecies() > 0 && settings.minimumThreshold() > start) {
            throw new IllegalArgumentException("minimumThreshold " + settings.minimumThreshold()
                    + " is above the compatibility threshold " + start);
        }
        return new Speciation(neat, settings);
    }

    /**
     * Loads an instance that {@link #toJson} saved. It continues exactly where the saved one was.
     *
     * @param neat the run whose genomes are grouped, loaded from what was saved at the same moment
     * @param json the JSON text
     * @return the instance
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid speciation document, or the Neat rejects a
     *         representative
     */
    public static Speciation fromJson(Neat neat, String json) {
        if (neat == null) {
            throw new IllegalArgumentException("neat must not be null");
        }
        return SavedObject.read(json, FORMAT, FORMAT_VERSION, saved -> {
            SavedObject settings = saved.object("settings");
            var speciation = new Speciation(neat, new SpeciationSettings(settings.integer("targetSpecies"),
                    settings.number("thresholdStep"), settings.number("minimumThreshold")));
            speciation.readState(saved);
            return speciation;
        });
    }

    private void readState(SavedObject saved) {
        threshold = saved.number("threshold");
        if (threshold < 0) {
            throw saved.invalid("threshold must not be negative: " + threshold);
        }
        if (settings.targetSpecies() > 0 && threshold < settings.minimumThreshold()) {
            throw saved.invalid("threshold " + threshold + " is below minimumThreshold "
                    + settings.minimumThreshold());
        }
        if (settings.targetSpecies() == 0 && threshold != neat.settings().compatibilityThreshold()) {
            throw saved.invalid("threshold " + threshold + " is fixed, but differs from the compatibilityThreshold of "
                    + "the Neat, " + neat.settings().compatibilityThreshold());
        }
        nextId = saved.integer("nextSpeciesId");
        if (nextId < 0 || nextId == Integer.MAX_VALUE) {
            throw saved.invalid("nextSpeciesId must be at least 0 and below " + Integer.MAX_VALUE + ": " + nextId);
        }
        species.addAll(saved.objects("species", one -> new Species(one.integer("id"),
                one.document("representative", Genome::fromJson), one.integer("size"))));
        int previous = -1;
        for (Species living : species) {
            if (living.id() <= previous) {
                throw saved.invalid("the species ids must be ascending, but " + living.id() + " follows "
                        + previous);
            }
            if (living.id() >= nextId) {
                throw saved.invalid("species id " + living.id() + " is not below nextSpeciesId, " + nextId);
            }
            previous = living.id();
        }
        checkRepresentatives();
    }

    /**
     * Saves the settings, the threshold and the species as a JSON object, which can be part of a larger JSON document.
     * The {@link Neat} is not included: save it at the same moment with {@link Neat#toJson}.
     *
     * @return the JSON text, for {@link #fromJson}
     * @throws IllegalStateException if the Neat has forgotten the numbers of a representative, as the document could
     *         then not be loaded
     */
    public String toJson() {
        try {
            checkRepresentatives();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
        return SaveWriter.document(FORMAT, FORMAT_VERSION, out -> {
            out.object("settings", to -> {
                to.integer("targetSpecies", settings.targetSpecies());
                to.number("thresholdStep", settings.thresholdStep());
                to.number("minimumThreshold", settings.minimumThreshold());
            });
            out.number("threshold", threshold);
            out.integer("nextSpeciesId", nextId);
            out.objects("species", species, (to, one) -> {
                to.integer("id", one.id());
                to.integer("size", one.size());
                to.document("representative", one.representative().toJson());
            });
        });
    }

    /** {@return how the threshold is adjusted} */
    public SpeciationSettings settings() {
        return settings;
    }

    /**
     * Sorts the genomes into species. In the order of the list, each genome joins the first species, by id, whose
     * representative is closer to it than the {@link #threshold()}, or else founds a new species as its
     * representative. Species without members disappear, and their ids are not used again. Then each species gets a
     * random one of its members as representative, and the threshold moves as the {@link SpeciationSettings} say.
     *
     * <p>An empty list removes all species and leaves the threshold as it is.
     *
     * @param genomes all current genomes, each matching the Neat's numbers; the same one may be listed twice
     * @return the species id of each genome, in the order of the list
     * @throws IllegalArgumentException if the list or a genome in it is {@code null}, or the {@link Neat} rejects a
     *         genome or a representative; nothing changes then
     * @throws IllegalStateException if a new species is needed and there are no ids left; nothing changes then
     */
    public int[] assign(List<Genome> genomes) {
        if (genomes == null) {
            throw new IllegalArgumentException("genomes must not be null");
        }
        if (genomes.isEmpty()) {
            species.clear();
            return new int[0];
        }
        // Everything is checked before anything changes; a founder would otherwise never be compared.
        for (int i = 0; i < genomes.size(); i++) {
            check(genomes.get(i), "genome " + i);
        }
        checkRepresentatives();
        var groups = new ArrayList<Group>();
        for (Species living : species) {
            groups.add(new Group(living.id(), living.representative()));
        }

        int[] ids = new int[genomes.size()];
        int id = nextId;
        for (int i = 0; i < ids.length; i++) {
            Genome genome = genomes.get(i);
            Group home = null;
            for (Group group : groups) {
                if (compatible(genome, group.representative)) {
                    home = group;
                    break;
                }
            }
            if (home == null) {
                home = new Group(id, genome);
                id = after(id);
                groups.add(home);
            }
            home.members.add(genome);
            ids[i] = home.id;
        }

        nextId = id;
        species.clear();
        for (Group group : groups) {
            int size = group.members.size();
            if (size > 0) {
                species.add(new Species(group.id, group.members.get(neat.random().nextInt(size)), size));
            }
        }
        adjustThreshold();
        return ids;
    }

    /** {@return the living species, by id; a copy that later assignments don't change} */
    public List<Species> species() {
        return List.copyOf(species);
    }

    /** {@return the distance below which genomes belong to one species} */
    public double threshold() {
        return threshold;
    }

    /**
     * Says whether two genomes are close enough for one species. Unlike {@link Neat#compatible}, this uses the
     * current {@link #threshold()}.
     *
     * @param a a genome that matches the Neat's numbers
     * @param b another one
     * @return whether their {@linkplain Neat#distance distance} is below the threshold
     * @throws IllegalArgumentException if the {@link Neat} rejects a genome
     */
    public boolean compatible(Genome a, Genome b) {
        return neat.distance(a, b) < threshold;
    }

    /** Integer.MAX_VALUE stays unused, also as the next id, so that a full instance can still be saved and loaded. */
    private static int after(int id) {
        if (id >= Integer.MAX_VALUE - 1) {
            throw new IllegalStateException("there are no species ids left");
        }
        return id + 1;
    }

    private void checkRepresentatives() {
        for (Species living : species) {
            check(living.representative(), "representative of species " + living.id());
        }
    }

    /** Has the Neat check a genome, and names the genome if it is rejected. */
    private void check(Genome genome, String name) {
        if (genome == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        try {
            neat.distance(genome, genome);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(name + " was rejected: " + e.getMessage(), e);
        }
    }

    private void adjustThreshold() {
        int target = settings.targetSpecies();
        if (target == 0) {
            return;
        }
        if (species.size() > target) {
            threshold += settings.thresholdStep();
        } else if (species.size() < target) {
            threshold = Math.max(settings.minimumThreshold(), threshold - settings.thresholdStep());
        }
    }

    /** A species while its members are being collected. */
    private static final class Group {
        private final int id;
        private final Genome representative;
        private final List<Genome> members = new ArrayList<>();

        private Group(int id, Genome representative) {
            this.id = id;
            this.representative = representative;
        }
    }
}
