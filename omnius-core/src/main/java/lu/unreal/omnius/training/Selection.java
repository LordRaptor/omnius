package lu.unreal.omnius.training;

import java.util.random.RandomGenerator;

/**
 * Chooses which member of a species becomes a parent. {@link Selections} has the usual ways to do that.
 *
 * <p>For repeatable runs, the choice may only depend on the arguments.
 */
@FunctionalInterface
public interface Selection {
    /**
     * Chooses one member. A trainer asks once for every parent it needs.
     *
     * @param scores the scores of all members, best first, at least one; do not change the array
     * @param random the generator to use for random choices
     * @return the position of the chosen member in the array
     */
    int select(double[] scores, RandomGenerator random);
}
