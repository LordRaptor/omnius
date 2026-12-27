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
 * <p>With a {@link BehaviourDistance}, genomes are also told apart by what they do. Wherever this class speaks of a
 * distance, that is included.
 *
 * <p>Not thread-safe: only one thread may use an instance, or its Neat, at a time.
 */
public final class Speciation {
    private static final String FORMAT = "omnius-speciation";
    /** The newest version. Without a behaviour distance, version 1 is written, so that older libraries read it. */
    private static final int FORMAT_VERSION = 2;

    private final Neat neat;
    private final SpeciationSettings settings;
    private final BehaviourDistance behaviour;
    /** The living species, by id. */
    private final List<Species> species = new ArrayList<>();
    private int nextId;
    private double threshold;

    private Speciation(Neat neat, SpeciationSettings settings, BehaviourDistance behaviour) {
        this.neat = neat;
        this.settings = settings;
        this.behaviour = behaviour;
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
        return create(neat, settings, BehaviourDistance.none());
    }

    /**
     * Starts without any species, and groups genomes by their behaviour, too.
     *
     * @param neat the run whose genomes are grouped
     * @param settings how the threshold is adjusted
     * @param behaviour what the behaviour of genomes adds to their distance
     * @return the new instance
     * @throws IllegalArgumentException if an argument is {@code null}, or the threshold is to be adjusted and
     *         starts below its minimum
     */
    public static Speciation create(Neat neat, SpeciationSettings settings, BehaviourDistance behaviour) {
        if (neat == null) {
            throw new IllegalArgumentException("neat must not be null");
        }
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        checkGiven(behaviour);
        double start = neat.settings().compatibilityThreshold();
        if (settings.targetSpecies() > 0 && settings.minimumThreshold() > start) {
            throw new IllegalArgumentException("minimumThreshold " + settings.minimumThreshold()
                    + " is above the compatibility threshold " + start);
        }
        return new Speciation(neat, settings, behaviour);
    }

    /**
     * Loads an instance that {@link #toJson} saved. It continues exactly where the saved one was.
     *
     * @param neat the run whose genomes are grouped, loaded from what was saved at the same moment
     * @param json the JSON text
     * @return the instance
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid speciation document, the Neat rejects a
     *         representative, or the instance used a {@link BehaviourDistance}; load it with
     *         {@link #fromJson(Neat, String, BehaviourDistance)} then
     */
    public static Speciation fromJson(Neat neat, String json) {
        return read(neat, json, null);
    }

    /**
     * Loads an instance that {@link #toJson} saved, and lets it use the given behaviour distance. That is code and not part
     * of the document, so pass it here again. With the same function and weight, the instance continues exactly where the
     * saved one was. If the function uses inputs that you recorded, save and load those yourself. They must be there
     * before the next {@link #assign}, not when loading, as this doesn't call the function.
     *
     * <p>What you pass counts from now on, whatever the saved instance used: another function or weight, one where there
     * was none, or {@link BehaviourDistance#none()} to go on without. The species and the threshold stay as they were
     * saved, and the next assignment groups the genomes anew.
     *
     * @param neat the run whose genomes are grouped, loaded from what was saved at the same moment
     * @param json the JSON text
     * @param behaviour what the behaviour of genomes adds to their distance from now on
     * @return the instance
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid speciation document, or the Neat rejects a
     *         representative
     */
    public static Speciation fromJson(Neat neat, String json, BehaviourDistance behaviour) {
        checkGiven(behaviour);
        return read(neat, json, behaviour);
    }

    /** Loads an instance with the given behaviour distance. If that is {@code null}, the saved one must not have any. */
    private static Speciation read(Neat neat, String json, BehaviourDistance behaviour) {
        if (neat == null) {
            throw new IllegalArgumentException("neat must not be null");
        }
        return SavedObject.read(json, FORMAT, FORMAT_VERSION, saved -> {
            checkSavedBehaviour(saved, behaviour != null);
            SavedObject settings = saved.object("settings");
            var speciation = new Speciation(neat, new SpeciationSettings(settings.integer("targetSpecies"),
                    settings.number("thresholdStep"), settings.number("minimumThreshold")),
                    behaviour == null ? BehaviourDistance.none() : behaviour);
            speciation.readState(saved);
            return speciation;
        });
    }

    private static void checkSavedBehaviour(SavedObject saved, boolean given) {
        if (saved.version() == 1) {
            return;
        }
        double weight = saved.number("behaviourWeight");
        if (!(weight > 0)) {
            throw saved.invalid("behaviourWeight must be above 0: " + weight);
        }
        if (!given) {
            throw saved.invalid("it used a behaviour distance with the weight " + weight + ", whose function can't be "
                    + "saved; pass that again with Speciation.fromJson(neat, json, behaviour), or for a trainer with "
                    + "Trainer.fromJson(json, selection, behaviour)");
        }
    }

    private static void checkGiven(BehaviourDistance behaviour) {
        if (behaviour == null) {
            throw new IllegalArgumentException("behaviour must not be null; BehaviourDistance.none() turns it off");
        }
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
     * The {@link Neat} is not included: save it at the same moment with {@link Neat#toJson}. Of a
     * {@link BehaviourDistance}, only the weight is, and it has to be passed to
     * {@link #fromJson(Neat, String, BehaviourDistance)} again.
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
        return SaveWriter.document(FORMAT, behaviour.counts() ? FORMAT_VERSION : 1, out -> {
            out.object("settings", to -> {
                to.integer("targetSpecies", settings.targetSpecies());
                to.number("thresholdStep", settings.thresholdStep());
                to.number("minimumThreshold", settings.minimumThreshold());
            });
            if (behaviour.counts()) {
                out.number("behaviourWeight", behaviour.weight());
            }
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
     * <p>With a {@link BehaviourDistance}, its function is called before anything changes, on this thread: once for every
     * different genome in the list, and then for the representatives that are not in it. Nothing is kept for the next
     * assignment, so genomes are always compared by what the function says now.
     *
     * @param genomes all current genomes, each matching the Neat's numbers; the same one may be listed twice
     * @return the species id of each genome, in the order of the list
     * @throws IllegalArgumentException if the list or a genome in it is {@code null}, the {@link Neat} rejects a
     *         genome or a representative, or a {@linkplain Behaviour#signature signature} is {@code null}, empty, not finite
     *         or not as long as the others; nothing changes then, nor if the function throws an exception, which is
     *         passed on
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
        var signatures = new Signatures(behaviour);
        double[][] ofGenomes = new double[genomes.size()][];
        for (int i = 0; i < ofGenomes.length; i++) {
            ofGenomes[i] = signatures.of(genomes.get(i), "genome " + i);
        }
        var groups = new ArrayList<Group>();
        for (Species living : species) {
            Genome representative = living.representative();
            groups.add(new Group(living.id(), representative,
                    signatures.of(representative, "the representative of species " + living.id())));
        }

        int[] ids = new int[genomes.size()];
        int id = nextId;
        for (int i = 0; i < ids.length; i++) {
            Genome genome = genomes.get(i);
            Group home = null;
            for (Group group : groups) {
                double distance = neat.distance(genome, group.representative);
                if (distance < threshold && distance + behaviour.between(ofGenomes[i], group.signature) < threshold) {
                    home = group;
                    break;
                }
            }
            if (home == null) {
                home = new Group(id, genome, ofGenomes[i]);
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

    /** {@return the distance below which genomes belong to one species, behaviour included} */
    public double threshold() {
        return threshold;
    }

    /**
     * Says whether two genomes are close enough for one species. Unlike {@link Neat#compatible}, this uses the
     * current {@link #threshold()} and the {@link BehaviourDistance}, if there is one.
     *
     * <p>Signatures are not remembered from {@link #assign}. So every call computes those of both genomes, unless they are
     * too far apart by their genes already. If the function lets brains run for long, avoid comparing many pairs this way.
     *
     * @param a a genome that matches the Neat's numbers
     * @param b another one
     * @return whether their distance is below the threshold
     * @throws IllegalArgumentException if the {@link Neat} rejects a genome, or a signature is not valid, as in
     *         {@link #assign}; an exception of the function is passed on
     */
    public boolean compatible(Genome a, Genome b) {
        double distance = neat.distance(a, b);
        if (!(distance < threshold)) {
            return false;
        }
        var signatures = new Signatures(behaviour);
        return distance + behaviour.between(signatures.of(a, "a"), signatures.of(b, "b")) < threshold;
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
        private final double[] signature;
        private final List<Genome> members = new ArrayList<>();

        private Group(int id, Genome representative, double[] signature) {
            this.id = id;
            this.representative = representative;
            this.signature = signature;
        }
    }
}
