package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.neat.SeededRandom;
import org.junit.jupiter.api.Test;

class ActionDistributionTest {
    private static final ActionSpace SPACE = ActionSpace.mixed(new int[] {3, 2}, 2);
    private static final double[] OUTPUTS = {0.5, -1, 2, 0.1, 0.4, 1.5, -0.7};
    private static final boolean[] MASK = {true, false, true, true, true};

    private final double[] logDeviations = {Math.log(0.5), Math.log(2)};
    private final ActionDistribution distribution = new ActionDistribution(SPACE, logDeviations);

    @Test
    void probabilitiesFollowTheOutputs() {
        distribution.set(OUTPUTS, null);
        double sum = Math.exp(0.5) + Math.exp(-1) + Math.exp(2);
        assertEquals(Math.exp(-1) / sum, distribution.probability(0, 1), 1e-15);
        distribution.set(OUTPUTS, MASK);
        assertEquals(0, distribution.probability(0, 1));
        assertEquals(Math.exp(2) / (Math.exp(0.5) + Math.exp(2)), distribution.probability(0, 2), 1e-15);
        double first = distribution.probability(0, 2);
        double second = distribution.probability(1, 0);
        double density = Math.exp(-0.5 * 4) / (0.5 * Math.sqrt(2 * Math.PI))
                * Math.exp(-0.5 * 0.25) / (2 * Math.sqrt(2 * Math.PI));
        assertEquals(Math.log(first * second * density),
                distribution.logProbability(new int[] {2, 0}, new double[] {2.5, 0.3}), 1e-12);
        double entropy = -first * Math.log(first) - (1 - first) * Math.log(1 - first)
                - second * Math.log(second) - (1 - second) * Math.log(1 - second)
                + 0.5 * Math.log(2 * Math.PI * Math.E * 0.25) + 0.5 * Math.log(2 * Math.PI * Math.E * 4);
        assertEquals(entropy, distribution.entropy(), 1e-12);
    }

    @Test
    void survivesExtremeOutputs() {
        distribution.set(new double[] {5000, -5000, 0, -3000, -3000, 0, 0}, null);
        assertEquals(1, distribution.probability(0, 0));
        assertEquals(0.5, distribution.probability(1, 1));
        assertTrue(Double.isFinite(distribution.entropy()));
        assertEquals(-10000, distribution.logProbability(new int[] {1, 0}, new double[2])
                - distribution.logProbability(new int[] {0, 0}, new double[2]), 1e-9);
    }

    @Test
    void drawsAsOftenAsItSays() {
        distribution.set(OUTPUTS, MASK);
        var random = new SeededRandom(3);
        var action = new Action(SPACE);
        int draws = 200_000;
        int[] first = new int[3];
        int second = 0;
        double sum = 0;
        double squares = 0;
        for (int i = 0; i < draws; i++) {
            distribution.sample(random, action);
            first[action.choice(0)]++;
            second += action.choice(1);
            sum += action.value(1);
            squares += (action.value(1) + 0.7) * (action.value(1) + 0.7);
        }
        assertEquals(0, first[1]);
        assertEquals(distribution.probability(0, 2), (double) first[2] / draws, 0.005);
        assertEquals(distribution.probability(1, 1), (double) second / draws, 0.005);
        assertEquals(-0.7, sum / draws, 0.02);
        assertEquals(4, squares / draws, 0.06);
        distribution.best(action);
        assertEquals(2, action.choice(0));
        assertEquals(1, action.choice(1));
        assertEquals(1.5, action.value(0));
    }

    @Test
    void neverBestAtTheImpossible() {
        distribution.set(OUTPUTS, new boolean[] {false, true, false, true, false});
        var action = new Action(SPACE);
        distribution.best(action);
        assertEquals(1, action.choice(0));
        assertEquals(0, action.choice(1));
        assertEquals(1, distribution.probability(0, 1));
    }
}
