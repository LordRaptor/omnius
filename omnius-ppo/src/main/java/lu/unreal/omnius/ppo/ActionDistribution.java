package lu.unreal.omnius.ppo;

import java.util.random.RandomGenerator;

/**
 * How likely each action is, given the outputs of the policy network. Choices have a probability for each option, and
 * continuous values a normal distribution. Creates no objects after its own creation.
 */
final class ActionDistribution {
    private static final double HALF_LOG_TWO_PI = 0.5 * StrictMath.log(2 * Math.PI);

    private final int[] options;
    private final int totalOptions;
    private final double[] logDeviations;
    /** By option, those of all choices one after the other. An option that is not possible has 0. */
    private final double[] probabilities;
    private final double[] logProbabilities;
    private final double[] means;

    /** @param logDeviations the live array with the logarithm of the deviation of each continuous value */
    ActionDistribution(ActionSpace space, double[] logDeviations) {
        options = space.options().stream().mapToInt(count -> count).toArray();
        totalOptions = space.totalOptions();
        this.logDeviations = logDeviations;
        probabilities = new double[totalOptions];
        logProbabilities = new double[totalOptions];
        means = new double[space.continuousValues()];
    }

    /** @param possible which options can be chosen, or {@code null} for all; at least one of each choice */
    void set(double[] outputs, boolean[] possible) {
        int start = 0;
        for (int count : options) {
            int end = start + count;
            double highest = Double.NEGATIVE_INFINITY;
            for (int i = start; i < end; i++) {
                if (possible == null || possible[i]) {
                    highest = Math.max(highest, outputs[i]);
                }
            }
            double sum = 0;
            for (int i = start; i < end; i++) {
                probabilities[i] = possible == null || possible[i] ? Math.exp(outputs[i] - highest) : 0;
                sum += probabilities[i];
            }
            double logSum = Math.log(sum);
            for (int i = start; i < end; i++) {
                probabilities[i] /= sum;
                logProbabilities[i] = possible == null || possible[i] ? outputs[i] - highest - logSum : 0;
            }
            start = end;
        }
        System.arraycopy(outputs, totalOptions, means, 0, means.length);
    }

    void sample(RandomGenerator random, Action action) {
        int start = 0;
        for (int choice = 0; choice < options.length; choice++) {
            double left = random.nextDouble();
            int chosen = -1;
            for (int option = 0; option < options[choice]; option++) {
                double probability = probabilities[start + option];
                if (probability > 0) {
                    // Stays at the last one if the probabilities add up to a little less than 1.
                    chosen = option;
                    left -= probability;
                    if (left < 0) {
                        break;
                    }
                }
            }
            action.choices[choice] = chosen;
            start += options[choice];
        }
        for (int i = 0; i < means.length; i++) {
            action.values[i] = means[i] + deviation(i) * random.nextGaussian();
        }
    }

    /** The first one of several equally likely options. */
    void best(Action action) {
        int start = 0;
        for (int choice = 0; choice < options.length; choice++) {
            int best = 0;
            for (int option = 1; option < options[choice]; option++) {
                if (probabilities[start + option] > probabilities[start + best]) {
                    best = option;
                }
            }
            action.choices[choice] = best;
            start += options[choice];
        }
        System.arraycopy(means, 0, action.values, 0, means.length);
    }

    double logProbability(int[] choices, double[] values) {
        double sum = 0;
        int start = 0;
        for (int choice = 0; choice < options.length; choice++) {
            sum += logProbabilities[start + choices[choice]];
            start += options[choice];
        }
        for (int i = 0; i < means.length; i++) {
            double distance = (values[i] - means[i]) / deviation(i);
            sum -= 0.5 * distance * distance + logDeviations[i] + HALF_LOG_TWO_PI;
        }
        return sum;
    }

    double entropy() {
        double sum = 0;
        for (int i = 0; i < totalOptions; i++) {
            sum -= probabilities[i] * logProbabilities[i];
        }
        for (double logDeviation : logDeviations) {
            sum += logDeviation + 0.5 + HALF_LOG_TWO_PI;
        }
        return sum;
    }

    /**
     * Computes how a result changes with the outputs of the network and with the deviations.
     *
     * @param byLogProbability how it changes with {@link #logProbability} of the action
     * @param byEntropy how it changes with {@link #entropy}
     * @param byOutput is overwritten
     * @param byLogDeviation is added to
     */
    void gradient(int[] choices, double[] values, double byLogProbability, double byEntropy, double[] byOutput,
            double[] byLogDeviation) {
        int start = 0;
        for (int choice = 0; choice < options.length; choice++) {
            int end = start + options[choice];
            double entropy = 0;
            for (int i = start; i < end; i++) {
                entropy -= probabilities[i] * logProbabilities[i];
            }
            for (int i = start; i < end; i++) {
                double chosen = i == start + choices[choice] ? 1 : 0;
                byOutput[i] = byLogProbability * (chosen - probabilities[i])
                        - byEntropy * probabilities[i] * (logProbabilities[i] + entropy);
            }
            start = end;
        }
        for (int i = 0; i < means.length; i++) {
            double deviation = deviation(i);
            double distance = (values[i] - means[i]) / deviation;
            byOutput[totalOptions + i] = byLogProbability * distance / deviation;
            byLogDeviation[i] += byLogProbability * (distance * distance - 1) + byEntropy;
        }
    }

    double probability(int choice, int option) {
        if (option < 0 || option >= options[choice]) {
            throw new IndexOutOfBoundsException("choice " + choice + " has no option " + option);
        }
        int start = 0;
        for (int i = 0; i < choice; i++) {
            start += options[i];
        }
        return probabilities[start + option];
    }

    double mean(int index) {
        return means[index];
    }

    double deviation(int index) {
        return Math.exp(logDeviations[index]);
    }
}
