package lu.unreal.omnius.neat;

/**
 * Mutates genomes in a way of your own. Pass it to a {@link Neat} with {@link Strategies#withMutation}.
 *
 * <p>To add something to the usual mutation, call {@link GenomeEditor#standard()} before or after your own changes:
 *
 * <pre>{@code
 * MutationStrategy strategy = genome -> {
 *     genome.standard();
 *     if (genome.random().nextDouble() < 0.05) {
 *         genome.addRandomNode();
 *     }
 * };
 * }</pre>
 *
 * <p>For repeatable runs, take random numbers only from {@link GenomeEditor#random()}, and let nothing else that can differ
 * between runs decide anything. Don't call the {@link Neat} itself. A {@code Trainer} whose mutation throws an exception
 * can't be used any more.
 */
@FunctionalInterface
public interface MutationStrategy {
    /**
     * Changes the copy of a parent into its child. Doing nothing is allowed; the child then equals the parent.
     *
     * @param genome the copy to change; it can't be used any more after this method has returned
     */
    void mutate(GenomeEditor genome);
}
