package lu.unreal.omnius.training;

import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.SpeciationSettings;

/**
 * How a {@link Trainer} scores genomes and breeds the next generation. Settings never change. Create them with
 * {@link #builder}.
 */
public final class TrainerSettings {
    /** How many elites a species has by default, and in documents of version 1. */
    static final int DEFAULT_ELITES = 1;

    private final int populationSize;
    private final Selection selection;
    private final boolean parallel;
    private final int elitesPerSpecies;
    private final int eliteMinimumSpeciesSize;
    private final double mutationOnlyProbability;
    private final double interspeciesProbability;
    private final int speciesStagnationLimit;
    private final int populationStagnationLimit;
    private final SpeciationSettings speciation;
    private final BehaviourDistance behaviour;

    private TrainerSettings(Builder builder) {
        populationSize = builder.populationSize;
        selection = builder.selection;
        parallel = builder.parallel;
        elitesPerSpecies = builder.elitesPerSpecies;
        eliteMinimumSpeciesSize = builder.eliteMinimumSpeciesSize;
        mutationOnlyProbability = builder.mutationOnlyProbability;
        interspeciesProbability = builder.interspeciesProbability;
        speciesStagnationLimit = builder.speciesStagnationLimit;
        populationStagnationLimit = builder.populationStagnationLimit;
        speciation = builder.speciation;
        behaviour = builder.behaviour;
    }

    /**
     * Starts settings with their default values.
     *
     * @return a new builder; {@link Builder#build()} checks the values
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Reads what {@link #write} wrote.
     *
     * @param elitesPerSpecies depends on the version of the document, which only the trainer knows
     * @param selection replaces the saved selection, which must be valid anyway, unless it is {@code null}
     * @param speciation is saved elsewhere, as part of the {@code Speciation}
     * @param behaviour is code, which can't be saved
     */
    static TrainerSettings read(SavedObject saved, int elitesPerSpecies, Selection selection,
            SpeciationSettings speciation, BehaviourDistance behaviour) {
        return builder()
                .populationSize(saved.integer("populationSize"))
                .selection(Selections.read(saved.object("selection"), selection))
                .parallel(saved.flag("parallel"))
                .elitesPerSpecies(elitesPerSpecies)
                .eliteMinimumSpeciesSize(saved.integer("eliteMinimumSpeciesSize"))
                .mutationOnlyProbability(saved.number("mutationOnlyProbability"))
                .interspeciesProbability(saved.number("interspeciesProbability"))
                .speciesStagnationLimit(saved.integer("speciesStagnationLimit"))
                .populationStagnationLimit(saved.integer("populationStagnationLimit"))
                .speciation(speciation)
                .behaviour(behaviour)
                .build();
    }

    /** Writes everything but the settings for speciation and the behaviour distance. */
    void write(SaveWriter out) {
        out.integer("populationSize", populationSize);
        out.object("selection", to -> Selections.write(to, selection));
        out.flag("parallel", parallel);
        if (elitesPerSpecies != DEFAULT_ELITES) {
            out.integer("elitesPerSpecies", elitesPerSpecies);
        }
        out.integer("eliteMinimumSpeciesSize", eliteMinimumSpeciesSize);
        out.number("mutationOnlyProbability", mutationOnlyProbability);
        out.number("interspeciesProbability", interspeciesProbability);
        out.integer("speciesStagnationLimit", speciesStagnationLimit);
        out.integer("populationStagnationLimit", populationStagnationLimit);
    }

    /** {@return the number of genomes in every generation, at least 1} */
    public int populationSize() {
        return populationSize;
    }

    /** {@return how parents are chosen within a species} */
    public Selection selection() {
        return selection;
    }

    /** {@return whether a {@link Scorer} is called from several threads at once} */
    public boolean parallel() {
        return parallel;
    }

    /** {@return how many of the best members of a large enough species survive unchanged, or 0 for none} */
    public int elitesPerSpecies() {
        return elitesPerSpecies;
    }

    /** {@return the number of members from which the best ones of a species survive unchanged} */
    public int eliteMinimumSpeciesSize() {
        return eliteMinimumSpeciesSize;
    }

    /** {@return the probability that a child has only one parent} */
    public double mutationOnlyProbability() {
        return mutationOnlyProbability;
    }

    /** {@return the probability that the second parent comes from another species} */
    public double interspeciesProbability() {
        return interspeciesProbability;
    }

    /** {@return after how many generations without improvement a species stops breeding, or 0 for never} */
    public int speciesStagnationLimit() {
        return speciesStagnationLimit;
    }

    /** {@return after how many generations without improvement only the two best species breed, or 0 for never} */
    public int populationStagnationLimit() {
        return populationStagnationLimit;
    }

    /** {@return how the species threshold is adjusted} */
    public SpeciationSettings speciation() {
        return speciation;
    }

    /** {@return what the behaviour of genomes adds to their distance when species are assigned} */
    public BehaviourDistance behaviour() {
        return behaviour;
    }

    /** Collects the values of new {@link TrainerSettings}. Every setting has a default. */
    public static final class Builder {
        // The default values.
        private int populationSize = 150;
        private Selection selection = Selections.topShare(0.2);
        private boolean parallel = true;
        private int elitesPerSpecies = DEFAULT_ELITES;
        private int eliteMinimumSpeciesSize = 6;
        private double mutationOnlyProbability = 0.25;
        private double interspeciesProbability = 0.001;
        private int speciesStagnationLimit = 15;
        private int populationStagnationLimit = 20;
        private SpeciationSettings speciation = SpeciationSettings.fixed();
        private BehaviourDistance behaviour = BehaviourDistance.none();

        private Builder() {
        }

        /**
         * The number of genomes in every generation. The default is 150.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder populationSize(int value) {
            populationSize = value;
            return this;
        }

        /**
         * How parents are chosen within a species. The default is the {@linkplain Selections#topShare top share} of
         * 0.2.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder selection(Selection value) {
            selection = value;
            return this;
        }

        /**
         * Whether a {@link Scorer} is called from several threads at once. The results are the same either way. The
         * default is {@code true}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder parallel(boolean value) {
            parallel = value;
            return this;
        }

        /**
         * How many of the best members of a species survive unchanged, if it has at least
         * {@link #eliteMinimumSpeciesSize} members. Of equal scores, the genome that comes first in the generation counts as
         * better. 0 turns this off. The default is 1.
         *
         * <p>They take places from the species' share of the next generation, so there are never more of them than places.
         * If they take all, the species has no children in that generation. So keep this number well below the usual share of a
         * species: with too many, little new is tried. A species that may not breed because of a
         * stagnation limit keeps none. Survivors are scored again like all others.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder elitesPerSpecies(int value) {
            elitesPerSpecies = value;
            return this;
        }

        /**
         * In species with at least this many members, the best ones survive unchanged, as many as
         * {@link #elitesPerSpecies} says. The default is 6.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder eliteMinimumSpeciesSize(int value) {
            eliteMinimumSpeciesSize = value;
            return this;
        }

        /**
         * The probability that a child is a mutated copy of one parent; otherwise it has two. The only
         * member of a species never mates, so all its children are mutated copies. The default is 0.25.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder mutationOnlyProbability(double value) {
            mutationOnlyProbability = value;
            return this;
        }

        /**
         * If a child has two parents, the probability that the second one comes from another species. The default is
         * 0.001.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder interspeciesProbability(double value) {
            interspeciesProbability = value;
            return this;
        }

        /**
         * A species that hasn't beaten its best score for this many generations stops breeding, unless it holds the
         * best score of all. If that would leave no species, the one that is currently best breeds. 0 turns this off.
         * The default is 15.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder speciesStagnationLimit(int value) {
            speciesStagnationLimit = value;
            return this;
        }

        /**
         * When the best score of all hasn't been beaten for this many generations, only the two species that are
         * currently best breed, once. This overrides the {@linkplain #speciesStagnationLimit limit for species}: the two
         * breed even if they reached it, and no other does, not even the one that holds the best score of all. 0 turns
         * this off. The default is 20.
         *
         * <p>This gives a stuck training a new start, but costs variety: the two may play the same strategy, and all
         * others are lost then. To keep different strategies alive, turn it off or raise it. If scores depend on luck, a
         * single lucky one can be hard to beat, so the limit is reached more often.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder populationStagnationLimit(int value) {
            populationStagnationLimit = value;
            return this;
        }

        /**
         * How the species threshold is adjusted. By default it is {@linkplain SpeciationSettings#fixed() fixed}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder speciation(SpeciationSettings value) {
            speciation = value;
            return this;
        }

        /**
         * What the behaviour of genomes adds to their distance when species are assigned. By default it is
         * {@linkplain BehaviourDistance#none() nothing}.
         *
         * <p>The trainer calls the function after all genomes of a generation have been scored, one genome after the other on
         * the thread that called the trainer, even if the scorer runs in parallel. If the function fails or a signature is not
         * valid, the trainer stays as it was, and the generation has to be scored again.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder behaviour(BehaviourDistance value) {
            behaviour = value;
            return this;
        }

        /**
         * Creates the settings. Later changes to this builder don't affect them.
         *
         * @return the settings
         * @throws IllegalArgumentException if a value is not allowed
         */
        public TrainerSettings build() {
            check(populationSize >= 1, "populationSize must be at least 1", populationSize);
            check(selection != null, "selection must not be null", null);
            check(elitesPerSpecies >= 0, "elitesPerSpecies must be at least 0", elitesPerSpecies);
            check(eliteMinimumSpeciesSize >= 1, "eliteMinimumSpeciesSize must be at least 1",
                    eliteMinimumSpeciesSize);
            checkProbability(mutationOnlyProbability, "mutationOnlyProbability");
            checkProbability(interspeciesProbability, "interspeciesProbability");
            check(speciesStagnationLimit >= 0, "speciesStagnationLimit must be at least 0", speciesStagnationLimit);
            check(populationStagnationLimit >= 0, "populationStagnationLimit must be at least 0",
                    populationStagnationLimit);
            check(speciation != null, "speciation must not be null", null);
            check(behaviour != null, "behaviour must not be null", null);
            return new TrainerSettings(this);
        }

        private static void checkProbability(double value, String name) {
            check(value >= 0 && value <= 1, name + " must be within 0 to 1", value);
        }

        private static void check(boolean valid, String rule, Object value) {
            if (!valid) {
                throw new IllegalArgumentException(rule + ": " + value);
            }
        }
    }
}
