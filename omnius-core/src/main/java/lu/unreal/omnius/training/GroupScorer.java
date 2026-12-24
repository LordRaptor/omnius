package lu.unreal.omnius.training;

import java.util.List;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.genome.Genome;

/**
 * Tries out a whole generation at once, for games in which the players share a world, and says how well each did.
 *
 * <p>It is called once per generation, on the thread that called the trainer. It must not use the
 * {@link lu.unreal.omnius.neat.Neat} of the trainer. For repeatable runs, the scores may only depend on the
 * arguments.
 */
@FunctionalInterface
public interface GroupScorer {
    /**
     * Scores all genomes of a generation.
     *
     * @param genomes the whole generation, in the order of {@link Trainer#genomes()}; the list cannot be changed
     * @param random a generator for this call alone, which gives the same numbers in every run with the same seed
     * @return one finite score per genome, in the same order; higher is better, and negative ones are fine
     */
    double[] score(List<Genome> genomes, RandomGenerator random);
}
