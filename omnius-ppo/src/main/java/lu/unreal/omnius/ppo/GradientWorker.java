package lu.unreal.omnius.ppo;

import java.util.Arrays;
import lu.unreal.omnius.network.Network;
import lu.unreal.omnius.network.NetworkPass;

/**
 * Computes the losses and gradients of a part of a minibatch, on one thread. The results of all parts are then added.
 */
final class GradientWorker {
    /** What the losses need besides the steps, the same for all parts of a minibatch. */
    record Batch(int size, double averageAdvantage, double advantageDeviation, boolean policyLearns, double clipRange,
            double valueClipRange, double entropyBonus) {
    }

    private final NetworkPass policyPass;
    private final NetworkPass valuePass;
    private final ActionDistribution distribution;
    private final double[] policySlopes;
    private final double[] valueSlope = new double[1];
    /** The arrays of the network, then one for the deviations. */
    final double[][] policyGradient;
    final double[][] valueGradient;
    /** Sums over the steps, divided by the size of the minibatch. */
    double policyLoss;
    double valueLoss;
    double entropy;
    double kl;
    double clipped;

    GradientWorker(ActionSpace actions, Network policy, double[] logDeviations, Network value) {
        policyPass = new NetworkPass(policy);
        valuePass = new NetworkPass(value);
        distribution = new ActionDistribution(actions, logDeviations);
        policySlopes = new double[actions.outputs()];
        double[][] gradient = policy.newGradient();
        policyGradient = Arrays.copyOf(gradient, gradient.length + 1);
        policyGradient[gradient.length] = new double[logDeviations.length];
        valueGradient = value.newGradient();
    }

    /** @param order the positions of the steps; those from {@code from} to before {@code to} are used */
    void compute(CollectedSteps steps, int[] order, int from, int to, Batch batch) {
        clear();
        for (int i = from; i < to; i++) {
            if (batch.policyLearns()) {
                addPolicy(steps, order[i], batch);
            }
            addValue(steps, order[i], batch);
        }
    }

    private void clear() {
        for (double[] row : policyGradient) {
            Arrays.fill(row, 0);
        }
        for (double[] row : valueGradient) {
            Arrays.fill(row, 0);
        }
        policyLoss = 0;
        valueLoss = 0;
        entropy = 0;
        kl = 0;
        clipped = 0;
    }

    private void addPolicy(CollectedSteps steps, int step, Batch batch) {
        double share = 1.0 / batch.size();
        distribution.set(policyPass.forward(steps.observations[step]), steps.possible[step]);
        double logRatio = distribution.logProbability(steps.choices[step], steps.values[step])
                - steps.logProbabilities[step];
        double ratio = Math.exp(logRatio);
        double advantage = (steps.advantages[step] - batch.averageAdvantage()) / batch.advantageDeviation();
        double gain = ratio * advantage;
        double clippedGain = Math.clamp(ratio, 1 - batch.clipRange(), 1 + batch.clipRange()) * advantage;
        policyLoss -= share * Math.min(gain, clippedGain);
        entropy += share * distribution.entropy();
        kl += share * (ratio - 1 - logRatio);
        clipped += Math.abs(ratio - 1) > batch.clipRange() ? share : 0;
        // Where the clipped gain counts, it doesn't change with the ratio.
        double byLogProbability = gain <= clippedGain ? -share * gain : 0;
        distribution.gradient(steps.choices[step], steps.values[step], byLogProbability,
                -share * batch.entropyBonus(), policySlopes, policyGradient[policyGradient.length - 1]);
        policyPass.backward(policySlopes, policyGradient);
    }

    private void addValue(CollectedSteps steps, int step, Batch batch) {
        double share = 1.0 / batch.size();
        double estimate = valuePass.forward(steps.observations[step])[0];
        double error = estimate - steps.returns[step];
        double loss = error * error;
        double slope = error;
        if (batch.valueClipRange() > 0) {
            double before = steps.estimates[step];
            double limited = before
                    + Math.clamp(estimate - before, -batch.valueClipRange(), batch.valueClipRange());
            double limitedError = limited - steps.returns[step];
            if (limitedError * limitedError > loss) {
                loss = limitedError * limitedError;
                // Outside the range, the limited estimate doesn't change.
                slope = 0;
            }
        }
        valueLoss += share * 0.5 * loss;
        valueSlope[0] = share * slope;
        valuePass.backward(valueSlope, valueGradient);
    }

    /** Adds the results of another part to this one. */
    void add(GradientWorker other) {
        add(policyGradient, other.policyGradient);
        add(valueGradient, other.valueGradient);
        policyLoss += other.policyLoss;
        valueLoss += other.valueLoss;
        entropy += other.entropy;
        kl += other.kl;
        clipped += other.clipped;
    }

    private static void add(double[][] sum, double[][] values) {
        for (int row = 0; row < sum.length; row++) {
            for (int i = 0; i < sum[row].length; i++) {
                sum[row][i] += values[row][i];
            }
        }
    }
}
