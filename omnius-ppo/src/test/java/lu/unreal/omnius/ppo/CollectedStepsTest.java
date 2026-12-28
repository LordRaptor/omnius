package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CollectedStepsTest {
    @Test
    void explainedVarianceNeedsDifferentReturns() {
        var steps = new CollectedSteps(PpoSettings.builder(1, ActionSpace.choices(2), 2).stepsPerRound(50).build());
        for (int i = 0; i < 100; i++) {
            steps.estimates[i] = Math.sin(i);
            steps.returns[i] = 0.3 - steps.estimates[i] + steps.estimates[i];
        }
        assertTrue(Double.isNaN(steps.explainedVariance()));
        for (int i = 0; i < 100; i++) {
            // Half of the deviation is foreseen, so the errors have a quarter of the variance.
            steps.returns[i] = 2 * steps.estimates[i] + 7;
        }
        assertEquals(0.75, steps.explainedVariance(), 1e-12);
    }

    @Test
    void advantagesStopWhereGamesDo() {
        var steps = new CollectedSteps(PpoSettings.builder(1, ActionSpace.choices(2), 2).stepsPerRound(4).minibatches(1)
                .build());
        StepEnd run = StepEnd.RUNNING;
        // World 0: ends after the second step. World 1: is cut off after the third.
        double[] rewards = {1, 10, 2, 20, 3, 30, 4, 40};
        double[] estimates = {0.5, 5, 0.6, 6, 0.7, 7, 0.8, 8};
        StepEnd[] ends = {run, run, StepEnd.ENDED, run, run, StepEnd.CUT_OFF, run, run};
        System.arraycopy(rewards, 0, steps.rewards, 0, 8);
        System.arraycopy(estimates, 0, steps.estimates, 0, 8);
        System.arraycopy(ends, 0, steps.ends, 0, 8);
        steps.cutOffEstimates[5] = 100;
        steps.computeAdvantages(new double[] {0.9, 9}, 0.9, 0.5);

        double[] expected = new double[8];
        expected[6] = 4 + 0.9 * 0.9 - 0.8;
        expected[4] = 3 + 0.9 * 0.8 - 0.7 + 0.45 * expected[6];
        expected[2] = 2 - 0.6;
        expected[0] = 1 + 0.9 * 0.6 - 0.5 + 0.45 * expected[2];
        expected[7] = 40 + 0.9 * 9 - 8;
        expected[5] = 30 + 0.9 * 100 - 7;
        expected[3] = 20 + 0.9 * 7 - 6 + 0.45 * expected[5];
        expected[1] = 10 + 0.9 * 6 - 5 + 0.45 * expected[3];
        for (int i = 0; i < 8; i++) {
            assertEquals(expected[i], steps.advantages[i], 1e-12, "step " + i);
            assertEquals(expected[i] + estimates[i], steps.returns[i], 1e-12);
        }
    }
}
