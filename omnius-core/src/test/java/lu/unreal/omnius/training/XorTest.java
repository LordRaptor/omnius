package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Trains XOR with the default settings. New genomes can't solve it, as it takes at least one hidden node. */
class XorTest {
    private static final int GENERATIONS = 150;
    private static final double[][] INPUTS = {{0, 0}, {0, 1}, {1, 0}, {1, 1}};
    private static final double[] EXPECTED = {0, 1, 1, 0};

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10})
    void isSolved(long seed) {
        Settings settings = Settings.builder(2, 1, BrainKind.withoutMemory()).build();
        Trainer trainer = Trainer.create(Neat.create(settings, seed), TrainerSettings.builder().build());
        boolean solved = false;
        while (!solved && trainer.generation() < GENERATIONS) {
            solved = solves(trainer.evolve((genome, random) -> score(genome)).best());
        }
        assertTrue(solved, () -> "not solved after " + GENERATIONS + " generations, best score " + trainer.bestScore());
    }

    /** The score of the NEAT paper: 16 if all outputs are exact. */
    private static double score(Genome genome) {
        Brain brain = Brain.of(genome);
        double error = 0;
        for (int i = 0; i < INPUTS.length; i++) {
            error += Math.abs(brain.tick(INPUTS[i])[0] - EXPECTED[i]);
        }
        return (4 - error) * (4 - error);
    }

    private static boolean solves(Genome genome) {
        Brain brain = Brain.of(genome);
        for (int i = 0; i < INPUTS.length; i++) {
            double output = brain.tick(INPUTS[i])[0];
            if (EXPECTED[i] == 1 ? !(output > 0.5) : !(output < 0.5)) {
                return false;
            }
        }
        return true;
    }
}
