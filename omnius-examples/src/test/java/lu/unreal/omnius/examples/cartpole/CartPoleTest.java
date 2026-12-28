package lu.unreal.omnius.examples.cartpole;

import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.ppo.EnvironmentTrainer;
import lu.unreal.omnius.ppo.PolicyPlayer;
import lu.unreal.omnius.ppo.StepEnd;
import lu.unreal.omnius.ppo.StepResult;
import org.junit.jupiter.api.Test;

class CartPoleTest {
    @Test
    void learnsToBalance() {
        for (int seed = 1; seed <= 3; seed++) {
            EnvironmentTrainer trainer = CartPole.trainer(seed);
            double average = 0;
            // The settings are for 150 rounds; most runs are done long before.
            for (int round = 0; round < 150 && average < 475; round++) {
                trainer.learnRound();
                if (round % 10 == 9) {
                    average = play(trainer.ppo().policy().newPlayer());
                }
            }
            assertTrue(average >= 475, "seed " + seed + ": " + average);
        }
    }

    /** {@return the average reward of games it hasn't learned from} */
    private static double play(PolicyPlayer player) {
        var game = new CartPole();
        double[] observation = new double[4];
        double sum = 0;
        for (int i = 0; i < 20; i++) {
            game.reset(SeededRandom.derived(1000, i), observation);
            StepResult result;
            do {
                result = game.step(player.best(observation), observation);
                sum += result.reward();
            } while (result.end() == StepEnd.RUNNING);
        }
        return sum / 20;
    }
}
