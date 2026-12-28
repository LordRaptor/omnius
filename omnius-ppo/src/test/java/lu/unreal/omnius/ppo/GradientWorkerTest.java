package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.network.Network;
import lu.unreal.omnius.network.NetworkPass;
import org.junit.jupiter.api.Test;

/** Compares the gradients of the whole losses with numerical ones, and the losses with the formulas. */
class GradientWorkerTest {
    private static final int STEPS = 40;
    private static final double ENTROPY_BONUS = 0.05;

    private final SeededRandom random = new SeededRandom(11);

    @Test
    void choices() {
        check(ActionSpace.choices(3, 2), true, 0);
    }

    @Test
    void continuousValues() {
        check(ActionSpace.continuous(2), false, 0);
    }

    @Test
    void bothWithLimitedValues() {
        check(ActionSpace.mixed(new int[] {4}, 1), true, 0.3);
    }

    /** A range that no estimate leaves must be the same as none, also in the last digits. */
    @Test
    void wideValueRangeChangesNothing() {
        PpoSettings settings = PpoSettings.builder(4, ActionSpace.choices(2), 1).stepsPerRound(STEPS)
                .valueLayers(List.of(5)).build();
        Network policy = Network.create(settings.policyShape(), 1, random);
        Network value = Network.create(settings.valueShape(), 1, random);
        CollectedSteps steps = steps(settings, policy, value, new double[0], false);
        int[] order = IntStream.range(0, STEPS).toArray();
        var limited = new GradientWorker(settings.actions(), policy, new double[0], value);
        var free = new GradientWorker(settings.actions(), policy, new double[0], value);
        limited.compute(steps, order, 0, STEPS, new GradientWorker.Batch(STEPS, 0, 1, true, 0.2, 1e6, 0));
        free.compute(steps, order, 0, STEPS, new GradientWorker.Batch(STEPS, 0, 1, true, 0.2, 0, 0));
        assertArrayEquals(free.valueGradient, limited.valueGradient);
        assertEquals(free.valueLoss, limited.valueLoss);
    }

    private void check(ActionSpace space, boolean masks, double valueClipRange) {
        PpoSettings settings = PpoSettings.builder(4, space, 1).stepsPerRound(STEPS).policyLayers(List.of(6))
                .valueLayers(List.of(5)).build();
        Network policy = Network.create(settings.policyShape(), 1, random);
        Network value = Network.create(settings.valueShape(), 1, random);
        double[] logDeviations = random.doubles(space.continuousValues(), -0.5, 0.5).toArray();
        CollectedSteps steps = steps(settings, policy, value, logDeviations, masks);
        var worker = new GradientWorker(space, policy, logDeviations, value);
        var batch = new GradientWorker.Batch(STEPS, 0.1, 1.3, true, 0.2, valueClipRange, ENTROPY_BONUS);
        int[] order = IntStream.range(0, STEPS).toArray();

        worker.compute(steps, order, 0, STEPS, batch);
        assertTrue(worker.clipped > 0.1 && worker.clipped < 0.9, "both cases must occur: " + worker.clipped);
        double[][] policyGradient = copy(worker.policyGradient);
        double[][] valueGradient = copy(worker.valueGradient);
        double[][] policyParameters = Arrays.copyOf(policy.parameters(), policy.parameters().length + 1);
        policyParameters[policyParameters.length - 1] = logDeviations;
        compare(policyParameters, policyGradient, worker, steps, order, batch,
                w -> w.policyLoss - ENTROPY_BONUS * w.entropy);
        compare(value.parameters(), valueGradient, worker, steps, order, batch, w -> w.valueLoss);

        // Two halves are as good as the whole.
        var other = new GradientWorker(space, policy, logDeviations, value);
        worker.compute(steps, order, 0, 13, batch);
        other.compute(steps, order, 13, STEPS, batch);
        worker.add(other);
        for (int row = 0; row < policyGradient.length; row++) {
            for (int i = 0; i < policyGradient[row].length; i++) {
                assertEquals(policyGradient[row][i], worker.policyGradient[row][i], 1e-12);
            }
        }
    }

    private static double[][] copy(double[][] rows) {
        return Arrays.stream(rows).map(double[]::clone).toArray(double[][]::new);
    }

    private static void compare(double[][] parameters, double[][] gradient, GradientWorker worker, CollectedSteps steps,
            int[] order, GradientWorker.Batch batch, ToDoubleFunction<GradientWorker> loss) {
        double largest = 0;
        for (int row = 0; row < parameters.length; row++) {
            for (int i = 0; i < parameters[row].length; i++) {
                double before = parameters[row][i];
                parameters[row][i] = before + 1e-6;
                worker.compute(steps, order, 0, STEPS, batch);
                double more = loss.applyAsDouble(worker);
                parameters[row][i] = before - 1e-6;
                worker.compute(steps, order, 0, STEPS, batch);
                double less = loss.applyAsDouble(worker);
                parameters[row][i] = before;
                assertEquals((more - less) / 2e-6, gradient[row][i], 1e-7, "row " + row + ", number " + i);
                largest = Math.max(largest, Math.abs(gradient[row][i]));
            }
        }
        assertTrue(largest > 0.01, "the gradient is suspiciously small: " + largest);
    }

    /** Steps with actions of the policy, and log probabilities and estimates as if it had changed since. */
    private CollectedSteps steps(PpoSettings settings, Network policy, Network value, double[] logDeviations,
            boolean masks) {
        var steps = new CollectedSteps(settings);
        var player = new Policy(settings.actions(), policy, logDeviations, null).newPlayer();
        var estimate = new NetworkPass(value);
        var distribution = new ActionDistribution(settings.actions(), logDeviations);
        for (int i = 0; i < STEPS; i++) {
            System.arraycopy(random.doubles(4, -1, 1).toArray(), 0, steps.observations[i], 0, 4);
            if (masks && i % 2 == 0) {
                steps.possible[i] = new boolean[settings.actions().totalOptions()];
                Arrays.fill(steps.possible[i], true);
                steps.possible[i][i % 3] = false;
            }
            Action action = player.sample(steps.observations[i], steps.possible[i], random);
            steps.choices[i] = action.choices.clone();
            steps.values[i] = action.values.clone();
            distribution.set(outputs(player), steps.possible[i]);
            steps.logProbabilities[i] = distribution.logProbability(action.choices, action.values)
                    + random.nextDouble(-0.4, 0.4);
            steps.advantages[i] = random.nextGaussian();
            steps.estimates[i] = estimate.forward(steps.observations[i])[0] + random.nextDouble(-0.6, 0.6);
            steps.returns[i] = steps.estimates[i] + random.nextGaussian();
        }
        return steps;
    }

    private static double[] outputs(PolicyPlayer player) {
        int layer = player.pass().network().shape().layers() - 1;
        return IntStream.range(0, player.pass().network().shape().outputs())
                .mapToDouble(node -> player.pass().value(layer, node)).toArray();
    }
}
