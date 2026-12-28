package lu.unreal.omnius.neat;

import lu.unreal.omnius.genome.Genome;

/** What a {@link CrossoverStrategy} can use. */
public final class CrossoverContext {
    private final Neat neat;

    CrossoverContext(Neat neat) {
        this.neat = neat;
    }

    /** {@return the settings of the {@link Neat}} */
    public Settings settings() {
        return neat.settings();
    }

    /** {@return the generator to use for random choices} */
    public SeededRandom random() {
        return neat.random();
    }

    /**
     * Combines two genomes as {@link Neat#crossover} does without a strategy.
     *
     * @param first one parent
     * @param second the other parent; may be the same
     * @param dominance which parent passes on the genes that only one of them has
     * @return the child
     * @throws IllegalArgumentException if the dominance is {@code null}, or a parent doesn't match the {@link Neat}
     */
    public Genome standard(Genome first, Genome second, Dominance dominance) {
        return neat.standardCrossover(first, second, dominance);
    }
}
