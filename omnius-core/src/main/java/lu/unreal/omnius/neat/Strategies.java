package lu.unreal.omnius.neat;

/**
 * How a {@link Neat} mutates and crosses genomes. Strategies never change; the methods return new ones. They apply wherever
 * the {@link Neat} is used, so also in a trainer. How a trainer chooses parents is part of its own settings.
 *
 * <p>Strategies of your own are code and not saved with the {@link Neat}. Pass them again when you load it.
 */
public final class Strategies {
    private static final Strategies STANDARD = new Strategies(null, null);

    private final MutationStrategy mutation;
    private final CrossoverStrategy crossover;

    private Strategies(MutationStrategy mutation, CrossoverStrategy crossover) {
        this.mutation = mutation;
        this.crossover = crossover;
    }

    /** {@return the usual mutation and crossover, as {@link Neat#mutate} and {@link Neat#crossover} describe them} */
    public static Strategies standard() {
        return STANDARD;
    }

    /**
     * Replaces the mutation.
     *
     * @param strategy how genomes are mutated
     * @return new strategies with that mutation and the crossover of these
     * @throws IllegalArgumentException if the strategy is {@code null}
     */
    public Strategies withMutation(MutationStrategy strategy) {
        if (strategy == null) {
            throw new IllegalArgumentException("mutation strategy must not be null");
        }
        return new Strategies(strategy, crossover);
    }

    /**
     * Replaces the crossover.
     *
     * @param strategy how genomes are combined
     * @return new strategies with that crossover and the mutation of these
     * @throws IllegalArgumentException if the strategy is {@code null}
     */
    public Strategies withCrossover(CrossoverStrategy strategy) {
        if (strategy == null) {
            throw new IllegalArgumentException("crossover strategy must not be null");
        }
        return new Strategies(mutation, strategy);
    }

    /** {@return the mutation of the caller, or {@code null} for the one of this library} */
    MutationStrategy mutation() {
        return mutation;
    }

    /** {@return the crossover of the caller, or {@code null} for the one of this library} */
    CrossoverStrategy crossover() {
        return crossover;
    }
}
