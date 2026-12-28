package lu.unreal.omnius.ppo;

import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * The steps of one round, in which every world takes the same number of them. A step of one world has the position
 * {@code step * worlds + world}. The arrays are used again in every round.
 */
final class CollectedSteps {
    private final int worlds;
    private final int inputs;
    private final ActionSpace actions;
    /** As the networks saw them, so already normalised. */
    final double[][] observations;
    final int[][] choices;
    final double[][] values;
    /** Which options were possible. A row is {@code null} if all were. */
    final boolean[][] possible;
    final double[] logProbabilities;
    /** What the value network expected. */
    final double[] estimates;
    final double[] rewards;
    final StepEnd[] ends;
    /** What the value network expected after a step whose game was cut off, otherwise 0. */
    final double[] cutOffEstimates;
    final double[] advantages;
    final double[] returns;

    CollectedSteps(PpoSettings settings) {
        worlds = settings.worlds();
        inputs = settings.inputs();
        actions = settings.actions();
        int size = settings.stepsPerRound() * worlds;
        observations = new double[size][inputs];
        choices = new int[size][actions.options().size()];
        values = new double[size][actions.continuousValues()];
        possible = new boolean[size][];
        logProbabilities = new double[size];
        estimates = new double[size];
        rewards = new double[size];
        ends = new StepEnd[size];
        cutOffEstimates = new double[size];
        advantages = new double[size];
        returns = new double[size];
    }

    int size() {
        return rewards.length;
    }

    /**
     * Computes how much better each action was than expected (GAE), and what the value network should have expected.
     *
     * @param lastEstimates for each world, what the value network expects after the last step; only used if its game
     *        goes on
     */
    void computeAdvantages(double[] lastEstimates, double discount, double decay) {
        for (int world = 0; world < worlds; world++) {
            double nextEstimate = lastEstimates[world];
            double nextAdvantage = 0;
            for (int i = size() - worlds + world; i >= 0; i -= worlds) {
                double after = switch (ends[i]) {
                    case RUNNING -> nextEstimate;
                    case ENDED -> 0;
                    case CUT_OFF -> cutOffEstimates[i];
                };
                double surprise = rewards[i] + discount * after - estimates[i];
                advantages[i] = surprise + (ends[i] == StepEnd.RUNNING ? discount * decay * nextAdvantage : 0);
                returns[i] = advantages[i] + estimates[i];
                nextAdvantage = advantages[i];
                nextEstimate = estimates[i];
            }
        }
    }

    /** {@return how much of the variance of the returns the estimates explain} */
    double explainedVariance() {
        double[] errors = new double[size()];
        for (int i = 0; i < errors.length; i++) {
            errors[i] = returns[i] - estimates[i];
        }
        double variance = variance(returns);
        double largest = Arrays.stream(returns).map(Math::abs).max().orElse(0);
        // Equal returns can differ in their last digits.
        return variance <= 1e-24 * largest * largest ? Double.NaN : 1 - variance(errors) / variance;
    }

    private static double variance(double[] values) {
        double average = 0;
        for (double value : values) {
            average += value / values.length;
        }
        double sum = 0;
        for (double value : values) {
            sum += (value - average) * (value - average);
        }
        return sum / values.length;
    }

    void write(SaveWriter out, int steps) {
        int size = steps * worlds;
        out.numbers("observations", flat(observations, size));
        out.integers("choices", Arrays.stream(choices, 0, size).flatMapToInt(Arrays::stream).toArray());
        out.numbers("values", flat(values, size));
        if (Arrays.stream(possible, 0, size).anyMatch(row -> row != null)) {
            int options = actions.totalOptions();
            int[] flags = new int[Math.multiplyExact(size, options)];
            for (int i = 0; i < flags.length; i++) {
                boolean[] row = possible[i / options];
                flags[i] = row == null || row[i % options] ? 1 : 0;
            }
            out.integers("possible", flags);
        }
        out.numbers("logProbabilities", Arrays.copyOf(logProbabilities, size));
        out.numbers("estimates", Arrays.copyOf(estimates, size));
        out.numbers("rewards", Arrays.copyOf(rewards, size));
        out.constants("ends", Arrays.asList(ends).subList(0, size));
        out.numbers("cutOffEstimates", Arrays.copyOf(cutOffEstimates, size));
    }

    private static double[] flat(double[][] rows, int size) {
        return Arrays.stream(rows, 0, size).flatMapToDouble(Arrays::stream).toArray();
    }

    void read(SavedObject saved, int steps) {
        int size = steps * worlds;
        fill(saved, "observations", observations, size, inputs);
        fill(saved, "values", values, size, actions.continuousValues());
        int[] allChoices = saved.integers("choices");
        int perStep = actions.options().size();
        checkLength(saved, "choices", allChoices.length, size, perStep);
        for (int i = 0; i < allChoices.length; i++) {
            int choice = i % perStep;
            if (allChoices[i] < 0 || allChoices[i] >= actions.options().get(choice)) {
                throw saved.invalid("choices[" + i + "] is not an option: " + allChoices[i]);
            }
            choices[i / perStep][choice] = allChoices[i];
        }
        if (saved.has("possible")) {
            readPossible(saved, size);
        }
        fill(saved, "logProbabilities", logProbabilities, size);
        fill(saved, "estimates", estimates, size);
        fill(saved, "rewards", rewards, size);
        fill(saved, "cutOffEstimates", cutOffEstimates, size);
        List<StepEnd> allEnds = saved.constants("ends", StepEnd.class);
        checkLength(saved, "ends", allEnds.size(), size, 1);
        for (int i = 0; i < size; i++) {
            ends[i] = allEnds.get(i);
        }
    }

    private void readPossible(SavedObject saved, int size) {
        int[] flags = saved.integers("possible");
        int options = actions.totalOptions();
        checkLength(saved, "possible", flags.length, size, options);
        for (int step = 0; step < size; step++) {
            boolean[] row = new boolean[options];
            for (int i = 0; i < options; i++) {
                row[i] = flags[step * options + i] != 0;
            }
            Checks.mask(row, actions);
            int start = 0;
            for (int choice = 0; choice < choices[step].length; choice++) {
                if (!row[start + choices[step][choice]]) {
                    throw saved.invalid("step " + step + " has a choice that was not possible");
                }
                start += actions.options().get(choice);
            }
            possible[step] = row;
        }
    }

    private static void fill(SavedObject saved, String name, double[] target, int size) {
        double[] all = saved.numbers(name);
        checkLength(saved, name, all.length, size, 1);
        System.arraycopy(all, 0, target, 0, size);
    }

    private static void fill(SavedObject saved, String name, double[][] target, int size, int width) {
        double[] all = saved.numbers(name);
        checkLength(saved, name, all.length, size, width);
        for (int i = 0; i < size; i++) {
            System.arraycopy(all, i * width, target[i], 0, width);
        }
    }

    private static void checkLength(SavedObject saved, String name, int length, int size, int width) {
        if (length != (long) size * width) {
            throw saved.invalid(name + " must have " + (long) size * width + " elements: " + length);
        }
    }
}
