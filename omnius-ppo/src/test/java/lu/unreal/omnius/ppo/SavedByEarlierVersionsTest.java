package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Documents that a released version wrote must always load and mean the same. Never change the files. */
class SavedByEarlierVersionsTest {
    /** How the file was made: a learner with everything there is, in the middle of its second round. */
    static Ppo learner() {
        PpoSettings settings = PpoSettings.builder(2, ActionSpace.mixed(new int[] {3, 2}, 1), 2).stepsPerRound(4)
                .policyLayers(List.of(3)).valueLayers(List.of(2)).minibatches(2).normalizeObservations(true)
                .learningRate(Schedule.linear(0.01, 0.001, 10)).targetKl(0.5).valueClipRange(2).build();
        Ppo ppo = Ppo.create(settings, 4);
        for (int step = 0; step < 6; step++) {
            double[][] observations = {{step, 0.5}, {-1, step * 0.25}};
            ppo.act(observations, new boolean[][] {null, {true, false, true, true, true}});
            ppo.reward(new double[] {step, 1}, new StepEnd[] {StepEnd.RUNNING,
                    step % 2 == 0 ? StepEnd.CUT_OFF : StepEnd.ENDED}, observations);
            if (ppo.readyToLearn()) {
                ppo.learn(observations);
            }
        }
        return ppo;
    }

    @Test
    void version270() throws IOException {
        String saved;
        try (InputStream file = getClass().getResourceAsStream("/lu/unreal/omnius/saved/v2.7.0/ppo.json")) {
            saved = new String(file.readAllBytes(), StandardCharsets.UTF_8);
        }
        Ppo ppo = Ppo.fromJson(saved);
        assertEquals(1, ppo.round());
        assertEquals(12, ppo.totalSteps());
        assertEquals(2, ppo.stepsUntilLearning());
        assertEquals(10, ppo.settings().learningRate().rounds());
        assertEquals(saved, ppo.toJson());
    }
}
