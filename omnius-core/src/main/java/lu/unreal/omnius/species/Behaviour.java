package lu.unreal.omnius.species;

import lu.unreal.omnius.genome.Genome;

/**
 * Describes what a genome does by a list of numbers, its signature, so that a {@link BehaviourDistance} can compare
 * genomes by it. A signature can be the outputs of the brain for a few fixed situations, for example.
 *
 * <p>The function must give an answer for any genome, at any time. A {@link Speciation} also asks about the
 * representatives of its species, which come from the assignment before. So a table with what the current genomes did in
 * their games is not enough.
 *
 * <p>For repeatable runs, the signature may only depend on the genes and on what is the same for all genomes of an
 * assignment. In particular:
 *
 * <ul>
 * <li>Take a new brain for each genome, or {@linkplain lu.unreal.omnius.brain.Brain#reset() reset} it, also between
 * situations that don't belong together. A brain with memory would otherwise start with what is left of earlier ones.
 * <li>Situations may change from one assignment to the next, such as inputs recorded in the newest games. All signatures
 * are computed again each time, so those of one assignment always belong together. But they must not change during an
 * assignment, and what you record must not depend on the order of threads.
 * <li>Don't use the {@link lu.unreal.omnius.neat.Neat} of the run or its random generator. A signature that needs chance
 * can start a {@link lu.unreal.omnius.neat.SeededRandom} of its own with the same seed for every genome.
 * </ul>
 */
@FunctionalInterface
public interface Behaviour {
    /**
     * Describes one genome.
     *
     * @param genome the genome to describe
     * @return its signature: at least one number, all finite, and as many as for the other genomes of the same assignment.
     *         It is copied, so the same array may be used again
     */
    double[] signature(Genome genome);
}
