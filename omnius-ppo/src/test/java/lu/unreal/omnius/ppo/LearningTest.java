package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/** Learns small tasks, each of which fails if a certain part of the algorithm is wrong. Every one with several seeds. */
class LearningTest {
    private static final int SEEDS = 5;

    private static PpoSettings.Builder settings(int inputs, ActionSpace actions) {
        return PpoSettings.builder(inputs, actions, 16).stepsPerRound(32).policyLayers(List.of(16))
                .valueLayers(List.of(16)).learningRate(Schedule.constant(0.005)).discount(0.9)
                .normalizeRewards(false);
    }

    private static PolicyPlayer train(PpoSettings settings, Supplier<Environment> game, long seed, int rounds) {
        EnvironmentTrainer trainer = EnvironmentTrainer.create(Ppo.create(settings, seed), game, seed);
        for (int i = 0; i < rounds; i++) {
            trainer.learnRound();
        }
        return trainer.ppo().policy().newPlayer();
    }

    /** Each game is one step. The right answers depend on what is seen, and are independent of each other. */
    private static final class Bandit implements Environment {
        private boolean first;
        private boolean second;

        @Override
        public void reset(RandomGenerator random, double[] observation) {
            first = random.nextBoolean();
            second = random.nextBoolean();
            observation[0] = first ? 1 : -1;
            observation[1] = second ? 1 : -1;
        }

        @Override
        public StepResult step(Action action, double[] observation) {
            // The second answer is right if both inputs are the same, which needs the hidden layer.
            return StepResult.ended((action.choice(0) == (first ? 2 : 0) ? 1 : 0)
                    + (action.choice(1) == (first == second ? 1 : 0) ? 1 : 0));
        }
    }

    @Test
    void bandit() {
        for (int seed = 0; seed < SEEDS; seed++) {
            PolicyPlayer player = train(settings(2, ActionSpace.choices(3, 2)).build(), Bandit::new, seed, 60);
            for (int a = -1; a <= 1; a += 2) {
                for (int b = -1; b <= 1; b += 2) {
                    player.best(new double[] {a, b});
                    assertTrue(player.probability(0, a > 0 ? 2 : 0) > 0.9, "seed " + seed);
                    assertTrue(player.probability(1, a == b ? 1 : 0) > 0.9, "seed " + seed);
                }
            }
        }
    }

    /** Only the first of eight actions counts, but its reward comes with the last. */
    private static final class Delay implements Environment {
        private static final int LENGTH = 8;
        private int time;
        private boolean right;

        @Override
        public void reset(RandomGenerator random, double[] observation) {
            time = 0;
            observation[0] = 0;
        }

        @Override
        public StepResult step(Action action, double[] observation) {
            if (time == 0) {
                right = action.choice(0) == 1;
            }
            time++;
            observation[0] = (double) time / LENGTH;
            return time < LENGTH ? StepResult.running(0) : StepResult.ended(right ? 1 : 0);
        }
    }

    /** The same task with tiny and huge rewards, which are normalised by default. */
    @Test
    void sizeOfRewardsDoesNotMatter() {
        for (double size : new double[] {1e-4, 1e4}) {
            Supplier<Environment> game = () -> new Environment() {
                private final Delay delay = new Delay();

                @Override
                public void reset(RandomGenerator random, double[] observation) {
                    delay.reset(random, observation);
                }

                @Override
                public StepResult step(Action action, double[] observation) {
                    StepResult result = delay.step(action, observation);
                    return new StepResult(size * result.reward(), result.end());
                }
            };
            for (int seed = 0; seed < SEEDS; seed++) {
                PolicyPlayer player = train(settings(1, ActionSpace.choices(2)).normalizeRewards(true).build(), game,
                        seed, 60);
                player.best(new double[] {0});
                assertTrue(player.probability(0, 1) > 0.9, size + ", seed " + seed + ": " + player.probability(0, 1));
            }
        }
    }

    @Test
    void delayedReward() {
        for (int seed = 0; seed < SEEDS; seed++) {
            PolicyPlayer player = train(settings(1, ActionSpace.choices(2)).build(), Delay::new, seed, 60);
            player.best(new double[] {0});
            assertTrue(player.probability(0, 1) > 0.9, "seed " + seed + ": " + player.probability(0, 1));
        }
    }

    /**
     * At the start, leaving gives 6 and ends the game. Staying gives 1 per step from then on, but a game never lasts longer
     * than 5 steps. If staying could go on for ever, it is worth 10, so better; if those 5 steps are all there is, it is
     * worth about 4.
     */
    private record Stay(StepEnd limit, int[] time) implements Environment {
        Stay(StepEnd limit) {
            this(limit, new int[1]);
        }

        @Override
        public void reset(RandomGenerator random, double[] observation) {
            time[0] = 0;
            observation[0] = 1;
        }

        @Override
        public StepResult step(Action action, double[] observation) {
            if (time[0] == 0 && action.choice(0) == 1) {
                return StepResult.ended(6);
            }
            observation[0] = -1;
            time[0]++;
            return new StepResult(1, time[0] == 5 ? limit : StepEnd.RUNNING);
        }
    }

    @Test
    void tellsCutOffFromEnded() {
        PpoSettings settings = settings(1, ActionSpace.choices(2)).valueLearningRate(Schedule.constant(0.02)).build();
        for (int seed = 0; seed < SEEDS; seed++) {
            PolicyPlayer player = train(settings, () -> new Stay(StepEnd.CUT_OFF), seed, 100);
            player.best(new double[] {1});
            assertTrue(player.probability(0, 0) > 0.9, "cut off, seed " + seed + ": " + player.probability(0, 0));
            player = train(settings, () -> new Stay(StepEnd.ENDED), seed, 100);
            player.best(new double[] {1});
            assertTrue(player.probability(0, 1) > 0.9, "ended, seed " + seed + ": " + player.probability(0, 1));
        }
    }

    /** The best value is half of what is seen, and the reward falls with the square of the distance from it. */
    private static final class Aim implements Environment {
        private double target;

        @Override
        public void reset(RandomGenerator random, double[] observation) {
            // Far from the usual range, so that normalising matters.
            target = random.nextDouble(-1, 1);
            observation[0] = 500 + 200 * target;
        }

        @Override
        public StepResult step(Action action, double[] observation) {
            double distance = action.value(0) - 0.5 * target;
            return StepResult.ended(-100 * distance * distance);
        }
    }

    @Test
    void continuousValue() {
        PpoSettings settings = settings(1, ActionSpace.continuous(1)).entropyBonus(Schedule.constant(0))
                .normalizeObservations(true).normalizeRewards(true).build();
        for (int seed = 0; seed < SEEDS; seed++) {
            PolicyPlayer player = train(settings, Aim::new, seed, 150);
            for (double target = -0.8; target <= 0.8; target += 0.4) {
                assertEquals(0.5 * target, player.best(new double[] {500 + 200 * target}).value(0), 0.12,
                        "seed " + seed);
            }
            assertTrue(player.deviation(0) < 0.5, "seed " + seed + ": " + player.deviation(0));
        }
    }

    /** Which option is good is only visible from which one is possible: the highest. */
    private static final class Restricted implements Environment {
        private int highest;

        @Override
        public void reset(RandomGenerator random, double[] observation) {
            highest = random.nextInt(4);
            observation[0] = 1;
        }

        @Override
        public void restrict(boolean[] possible) {
            for (int i = highest + 1; i < possible.length; i++) {
                possible[i] = false;
            }
        }

        @Override
        public StepResult step(Action action, double[] observation) {
            if (action.choice(0) > highest) {
                throw new IllegalStateException("not possible");
            }
            return StepResult.ended(action.choice(0));
        }
    }

    @Test
    void impossibleOptions() {
        for (int seed = 0; seed < SEEDS; seed++) {
            PolicyPlayer player = train(settings(1, ActionSpace.choices(4)).build(), Restricted::new, seed, 80);
            for (int highest = 1; highest < 4; highest++) {
                boolean[] possible = new boolean[4];
                for (int i = 0; i <= highest; i++) {
                    possible[i] = true;
                }
                assertEquals(highest, player.best(new double[] {1}, possible).choice(0), "seed " + seed);
            }
        }
    }

    /** All worlds must have stopped before the exception arrives, or the next games would start within the old ones. */
    @Test
    void noGameStillRunsAfterAFailure() {
        var active = new AtomicInteger();
        var steps = new AtomicInteger();
        Supplier<Environment> game = () -> new Environment() {
            @Override
            public void reset(RandomGenerator random, double[] observation) {
            }

            @Override
            public StepResult step(Action action, double[] observation) {
                if (steps.incrementAndGet() == 1) {
                    throw new IllegalStateException("broken");
                }
                active.incrementAndGet();
                LockSupport.parkNanos(20_000_000);
                active.decrementAndGet();
                return StepResult.running(0);
            }
        };
        EnvironmentTrainer trainer = EnvironmentTrainer.create(
                Ppo.create(settings(1, ActionSpace.choices(2)).build(), 1), game, 1);
        assertThrows(IllegalStateException.class, trainer::learnRound);
        assertEquals(0, active.get());
        assertEquals(16, steps.get());
    }

    @Test
    void trainerNeedsAGameForEachWorld() {
        var one = new Bandit();
        Ppo ppo = Ppo.create(settings(2, ActionSpace.choices(3, 2)).build(), 1);
        assertThrows(IllegalArgumentException.class, () -> EnvironmentTrainer.create(ppo, () -> one, 1));
    }

    @Test
    void trainerSurvivesAFailingGame() {
        int[] calls = new int[1];
        Supplier<Environment> game = () -> new Environment() {
            @Override
            public void reset(RandomGenerator random, double[] observation) {
            }

            @Override
            public StepResult step(Action action, double[] observation) {
                if (++calls[0] == 700) {
                    throw new IllegalStateException("broken");
                }
                return calls[0] % 5 == 0 ? StepResult.ended(2) : StepResult.running(0);
            }
        };
        EnvironmentTrainer trainer = EnvironmentTrainer.create(
                Ppo.create(settings(1, ActionSpace.choices(2)).parallel(false).build(), 1), game, 1);
        RoundReport report = trainer.learnRound();
        assertEquals(512 / 5, report.games());
        assertEquals(2, report.averageReward());
        assertThrows(IllegalStateException.class, trainer::learnRound);
        assertEquals(1, trainer.learnRound().learning().round());
    }
}
