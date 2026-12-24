package lu.unreal.omnius.training;

import java.util.random.RandomGenerator;
import lu.unreal.omnius.genome.Genome;

/**
 * Tries out one genome, for example by letting its brain play a game, and says how well it did.
 *
 * <p>Unless {@link TrainerSettings#parallel()} is turned off, a scorer is called from several threads at once. It
 * must not change anything that these calls share, and must not use the {@link lu.unreal.omnius.neat.Neat} of the
 * trainer. For repeatable runs, the score may only depend on the arguments.
 */
@FunctionalInterface
public interface Scorer {
    /**
     * Scores one genome.
     *
     * @param genome the genome to try out
     * @param random a generator for this call alone, which gives the same numbers in every run with the same seed
     * @return the score, a finite number; higher is better, and negative ones are fine
     */
    double score(Genome genome, RandomGenerator random);
}
