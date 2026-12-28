package lu.unreal.omnius.neat;

import lu.unreal.omnius.genome.Genome;

/**
 * Combines two genomes in a way of your own. Pass it to a {@link Neat} with {@link Strategies#withCrossover}.
 *
 * <p>Build the child with {@link Genome#of} from genes of the parents. Genes that mean the same have the same number in
 * both: {@code innovation} for connections and {@code id} for nodes. You may change weights, activations and the like, but not
 * make up numbers; new connections and nodes are the task of a mutation. The {@link Neat} rejects a child that doesn't match
 * it. Weights and {@code keep} are not held within the limits of the settings here.
 *
 * <p>For repeatable runs, take random numbers only from {@link CrossoverContext#random()}, and let nothing else that can
 * differ between runs decide anything. Don't call the {@link Neat} itself. A {@code Trainer} whose crossover throws an
 * exception or returns something invalid can't be used any more.
 */
@FunctionalInterface
public interface CrossoverStrategy {
    /**
     * Creates the child of two genomes. It is mutated afterwards if it was made by {@link Neat#breed} or a trainer.
     *
     * @param first one parent
     * @param second the other parent; may be the same
     * @param dominance which parent is meant to pass on the genes that only one of them has; a trainer names the one with
     *        the higher score, or neither if they are equal
     * @param context the random numbers, the settings and the usual crossover
     * @return the child, which may be one of the parents
     */
    Genome cross(Genome first, Genome second, Dominance dominance, CrossoverContext context);
}
