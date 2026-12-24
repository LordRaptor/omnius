package lu.unreal.omnius.examples.xor;

import java.io.PrintStream;
import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.training.GenerationReport;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import lu.unreal.omnius.viewer.GenomeWindow;

/**
 * Trains a network to compute XOR: the output should be 1 if exactly one of the two inputs is 1. No network without
 * hidden nodes can do that, so this shows that evolution adds the structure a task needs.
 *
 * <p>Options: {@code --seed <number>} for another run, and {@code --headless} to not open a window with the result.
 */
public final class Xor {
    private static final double[][] INPUTS = {{0, 0}, {0, 1}, {1, 0}, {1, 1}};
    private static final double[] EXPECTED = {0, 1, 1, 0};
    private static final int MOST_GENERATIONS = 500;

    private Xor() { }

    /**
     * Trains, prints the progress and shows the result.
     *
     * @param args the options
     */
    public static void main(String... args) {
        long seed = 1;
        boolean headless = false;
        for (int i = 0; i < args.length; i++) {
            if (args[i].equals("--headless")) {
                headless = true;
            } else if (args[i].equals("--seed") && i + 1 < args.length) {
                seed = Long.parseLong(args[++i]);
            } else {
                throw new IllegalArgumentException("unknown or incomplete option: " + args[i]
                        + " (there are --seed <number> and --headless)");
            }
        }

        Genome best = train(seed, System.out);
        Brain brain = Brain.of(best);
        for (double[] input : INPUTS) {
            System.out.printf("%.0f xor %.0f = %.3f%n", input[0], input[1], brain.tick(input)[0]);
        }
        if (!headless) {
            GenomeWindow window = GenomeWindow.open("XOR, seed " + seed);
            window.view().showGenome(best);
            window.view().setInputLabels(List.of("a", "b"));
            window.view().setOutputLabels(List.of("a xor b"));
        }
    }

    /** Trains until a network has all four answers right, and returns the best one. */
    static Genome train(long seed, PrintStream out) {
        // XOR needs no memory: the answer depends only on the current inputs.
        Settings settings = Settings.builder(2, 1, BrainKind.withoutMemory()).build();
        Trainer trainer = Trainer.create(Neat.create(settings, seed), TrainerSettings.builder().build());
        while (trainer.generation() < MOST_GENERATIONS) {
            GenerationReport report = trainer.evolve((genome, random) -> score(genome));
            boolean solved = isSolvedBy(report.best());
            if (solved || report.generation() % 5 == 0) {
                out.printf("generation %3d: best score %5.2f of 16, average %5.2f, %2d species%n",
                        report.generation(), report.bestScore(), report.averageScore(), report.species().size());
            }
            if (solved) {
                out.println("solved in generation " + report.generation());
                return report.best();
            }
        }
        out.println("not solved after " + MOST_GENERATIONS + " generations");
        return trainer.best();
    }

    /** The score of the NEAT paper: 16 if all four answers are exact, and less the further off they are. */
    private static double score(Genome genome) {
        Brain brain = Brain.of(genome);
        double error = 0;
        for (int i = 0; i < INPUTS.length; i++) {
            error += Math.abs(brain.tick(INPUTS[i])[0] - EXPECTED[i]);
        }
        return (4 - error) * (4 - error);
    }

    /** An answer counts as right if it is on the correct side of 0.5. */
    private static boolean isSolvedBy(Genome genome) {
        Brain brain = Brain.of(genome);
        for (int i = 0; i < INPUTS.length; i++) {
            if (brain.tick(INPUTS[i])[0] > 0.5 != (EXPECTED[i] == 1)) {
                return false;
            }
        }
        return true;
    }
}
