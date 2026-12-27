package lu.unreal.omnius.examples.memory;

import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;

/**
 * One training run on a task, and how it ended.
 *
 * <p>A run is solved as soon as the best genome of a generation gets at least 95% of its training cases and at least
 * 95% of the test cases right. The test cases are the same in all generations and never count for the score.
 *
 * @param level the task
 * @param variant the kind of brain
 * @param seed the seed of the run
 * @param solved whether the run was solved
 * @param generations how many generations were trained until it was solved, or the most allowed if it wasn't
 * @param testShare the share of the test cases that the best genome of the last generation got right, from 0 to 1
 */
record MemoryRun(Level level, Variant variant, long seed, boolean solved, int generations, double testShare) {
    private static final int POPULATION = 150;
    private static final int TRAINING_CASES = 40;
    private static final int TEST_CASES = 200;
    private static final double SOLVED_SHARE = 0.95;
    // Keys that keep the random numbers of the training cases and of the test cases apart.
    private static final long TRAINING_KEY = 1;
    private static final long TEST_KEY = 2;

    /**
     * Trains until the run is solved, or for the given number of generations. It uses only the calling thread, so
     * that several runs can train at the same time.
     */
    static MemoryRun train(Level level, Variant variant, long seed, int mostGenerations) {
        if (mostGenerations < 1) {
            throw new IllegalArgumentException("the number of generations must be at least 1: " + mostGenerations);
        }
        TrainerSettings settings = TrainerSettings.builder().populationSize(POPULATION).parallel(false).build();
        Trainer trainer = Trainer.create(Neat.create(variant.settings(), seed), settings);
        var test = new Exam(level.cases(TEST_CASES, SeededRandom.derived(seed, TEST_KEY)));
        while (true) {
            var training = new Exam(level.cases(TRAINING_CASES,
                    SeededRandom.derived(seed, TRAINING_KEY, trainer.generation())));
            Genome best = trainer.evolve((genome, random) -> training.take(genome).score()).best();
            int generations = trainer.generation();
            boolean last = generations == mostGenerations;
            // The test takes long, so only a genome that does well in training takes it.
            boolean promising = training.take(best).correctShare() >= SOLVED_SHARE;
            if (promising || last) {
                double testShare = test.take(best).correctShare();
                boolean solved = promising && testShare >= SOLVED_SHARE;
                if (solved || last) {
                    return new MemoryRun(level, variant, seed, solved, generations, testShare);
                }
            }
        }
    }
}
