package lu.unreal.omnius.examples.cartpole;

import java.util.random.RandomGenerator;
import lu.unreal.omnius.ppo.Action;
import lu.unreal.omnius.ppo.ActionSpace;
import lu.unreal.omnius.ppo.Environment;
import lu.unreal.omnius.ppo.EnvironmentTrainer;
import lu.unreal.omnius.ppo.Ppo;
import lu.unreal.omnius.ppo.PpoSettings;
import lu.unreal.omnius.ppo.RoundReport;
import lu.unreal.omnius.ppo.Schedule;
import lu.unreal.omnius.ppo.StepResult;

/**
 * Trains a network to balance a pole on a cart by pushing the cart left or right, the usual first test for PPO. The
 * numbers are those of CartPole-v1 in Gymnasium, where an average reward of 475 counts as solved; 500 is the most.
 *
 * <p>Takes the seed as an argument, 1 if not given.
 */
public final class CartPole implements Environment {
    private static final int LONGEST = 500;
    private static final int ROUNDS = 150;

    private static final double GRAVITY = 9.8;
    private static final double POLE_MASS = 0.1;
    private static final double TOTAL_MASS = 1.1;
    /** From the cart to the middle of the pole. */
    private static final double HALF_LENGTH = 0.5;
    private static final double FORCE = 10;
    private static final double SECONDS = 0.02;

    private double position;
    private double speed;
    private double angle;
    private double turning;
    private int time;

    static PpoSettings settings() {
        return PpoSettings.builder(4, ActionSpace.choices(2), 8)
                .stepsPerRound(128)
                .learningRate(Schedule.linear(1e-3, 0, ROUNDS))
                .build();
    }

    static EnvironmentTrainer trainer(long seed) {
        return EnvironmentTrainer.create(Ppo.create(settings(), seed), CartPole::new, seed);
    }

    static void main(String[] arguments) {
        EnvironmentTrainer trainer = trainer(arguments.length == 0 ? 1 : Long.parseLong(arguments[0]));
        IO.println("round  average reward  entropy  explained variance");
        for (int round = 1; round <= ROUNDS; round++) {
            RoundReport report = trainer.learnRound();
            if (round % 10 == 0) {
                IO.println("%5d  %14.1f  %7.3f  %18.3f".formatted(round, report.averageReward(),
                        report.learning().entropy(), report.learning().explainedVariance()));
            }
        }
    }

    @Override
    public void reset(RandomGenerator random, double[] observation) {
        position = random.nextDouble(-0.05, 0.05);
        speed = random.nextDouble(-0.05, 0.05);
        angle = random.nextDouble(-0.05, 0.05);
        turning = random.nextDouble(-0.05, 0.05);
        time = 0;
        look(observation);
    }

    @Override
    public StepResult step(Action action, double[] observation) {
        double force = action.choice(0) == 1 ? FORCE : -FORCE;
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double push = (force + POLE_MASS * HALF_LENGTH * turning * turning * sin) / TOTAL_MASS;
        double turningChange = (GRAVITY * sin - cos * push)
                / (HALF_LENGTH * (4.0 / 3 - POLE_MASS * cos * cos / TOTAL_MASS));
        double speedChange = push - POLE_MASS * HALF_LENGTH * turningChange * cos / TOTAL_MASS;
        position += SECONDS * speed;
        speed += SECONDS * speedChange;
        angle += SECONDS * turning;
        turning += SECONDS * turningChange;
        time++;
        look(observation);
        if (Math.abs(position) > 2.4 || Math.abs(angle) > Math.toRadians(12)) {
            return StepResult.ended(1);
        }
        // The pole still stands, so the game could go on.
        return time == LONGEST ? StepResult.cutOff(1) : StepResult.running(1);
    }

    private void look(double[] observation) {
        observation[0] = position;
        observation[1] = speed;
        observation[2] = angle;
        observation[3] = turning;
    }
}
