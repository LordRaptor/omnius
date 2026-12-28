package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.network.Network;
import lu.unreal.omnius.network.NetworkPass;
import org.junit.jupiter.api.Test;

/**
 * Compares {@link Ppo} with a second one, which is as plain as possible: it keeps everything in lists, computes all from
 * scratch and follows the formulas word by word. It shares only the network and the random numbers with the real one.
 */
class ReferenceTest {
    private static final int WORLDS = 3;
    private static final int STEPS = 8;
    private static final int ROUNDS = 4;
    private static final int EPOCHS = 2;
    private static final int MINIBATCHES = 3;
    private static final double DISCOUNT = 0.8;
    private static final double DECAY = 0.7;
    private static final double LONGEST_GRADIENT = 0.4;

    private static PpoSettings settings() {
        return PpoSettings.builder(2, ActionSpace.mixed(new int[] {3}, 1), WORLDS).stepsPerRound(STEPS)
                .epochs(EPOCHS).minibatches(MINIBATCHES).discount(DISCOUNT).advantageDecay(DECAY)
                .policyLayers(List.of(4)).valueLayers(List.of(5)).initialDeviation(0.7)
                .learningRate(Schedule.linear(0.05, 0.01, 3)).valueLearningRate(Schedule.linear(0.03, 0.02, 2))
                .clipRange(Schedule.linear(0.3, 0.05, 3)).entropyBonus(Schedule.linear(0.2, 0.1, 2))
                .maximumGradientNorm(LONGEST_GRADIENT).normalizeObservations(true).normalizeRewards(true).build();
    }

    /** One step of one world. */
    private static final class Memory {
        double[] input;
        int choice;
        double value;
        double logProbability;
        double estimate;
        double reward;
        StepEnd end;
        double cutOffEstimate;
        double advantage;
        double target;
    }

    private static final class Reference {
        final SeededRandom random = new SeededRandom(9);
        final Network policy = Network.create(settings().policyShape(), 0.01, random);
        final double[] logDeviation = {Math.log(0.7)};
        final Network value = Network.create(settings().valueShape(), 1, random);
        final double[][] policyParameters = join(policy.parameters(), logDeviation);
        final double[][][] policyMoments = {zeros(policyParameters), zeros(policyParameters)};
        final double[][][] valueMoments = {zeros(value.parameters()), zeros(value.parameters())};
        int updates;
        final List<double[]> allObservations = new ArrayList<>();
        final List<Double> allReturns = new ArrayList<>();
        final double[] running = new double[WORLDS];
        /** By world. */
        final List<List<Memory>> memories = new ArrayList<>();

        void act(double[][] observations) {
            allObservations.addAll(Arrays.asList(observations));
            for (int world = 0; world < WORLDS; world++) {
                var memory = new Memory();
                memory.input = normalized(observations[world]);
                memory.estimate = new NetworkPass(value).forward(memory.input)[0];
                double[] outputs = new NetworkPass(policy).forward(memory.input);
                double draw = random.nextDouble();
                double sum = 0;
                for (memory.choice = -1; draw >= sum && memory.choice < 2;) {
                    sum += probability(outputs, ++memory.choice);
                }
                memory.value = outputs[3] + Math.exp(logDeviation[0]) * random.nextGaussian();
                memory.logProbability = logProbability(outputs, memory);
                memories.get(world).add(memory);
            }
        }

        double[] normalized(double[] observation) {
            double[] result = new double[2];
            for (int i = 0; i < 2; i++) {
                int input = i;
                double[] seen = allObservations.stream().mapToDouble(row -> row[input]).toArray();
                double average = Arrays.stream(seen).average().orElse(0);
                result[i] = Math.clamp((observation[i] - average) / deviation(seen), -10, 10);
            }
            return result;
        }

        /** The variance starts as one ten-thousandth of a value with a variance of 1. */
        static double deviation(double[] seen) {
            double average = Arrays.stream(seen).average().orElse(0);
            double squares = Arrays.stream(seen).map(x -> (x - average) * (x - average)).sum();
            return Math.sqrt((squares + 1e-4) / (seen.length + 1e-4));
        }

        static double probability(double[] outputs, int option) {
            return Math.exp(outputs[option]) / (Math.exp(outputs[0]) + Math.exp(outputs[1]) + Math.exp(outputs[2]));
        }

        double logProbability(double[] outputs, Memory memory) {
            double deviation = Math.exp(logDeviation[0]);
            double distance = (memory.value - outputs[3]) / deviation;
            return Math.log(probability(outputs, memory.choice))
                    + Math.log(Math.exp(-distance * distance / 2) / (deviation * Math.sqrt(2 * Math.PI)));
        }

        void reward(double[] rewards, StepEnd[] ends, double[][] last) {
            for (int world = 0; world < WORLDS; world++) {
                running[world] = DISCOUNT * running[world] + rewards[world];
                allReturns.add(running[world]);
            }
            double deviation = deviation(allReturns.stream().mapToDouble(x -> x).toArray());
            for (int world = 0; world < WORLDS; world++) {
                Memory memory = memories.get(world).getLast();
                memory.reward = Math.clamp(rewards[world] / deviation, -10, 10);
                memory.end = ends[world];
                if (ends[world] == StepEnd.CUT_OFF) {
                    memory.cutOffEstimate = new NetworkPass(value).forward(normalized(last[world]))[0];
                }
                if (ends[world] != StepEnd.RUNNING) {
                    running[world] = 0;
                }
            }
        }

        void learn(double[][] observations, int round) {
            Memory[] steps = new Memory[WORLDS * STEPS];
            for (int world = 0; world < WORLDS; world++) {
                List<Memory> game = memories.get(world);
                double[] after = new double[STEPS];
                for (int t = 0; t < STEPS; t++) {
                    after[t] = switch (game.get(t).end) {
                        case ENDED -> 0;
                        case CUT_OFF -> game.get(t).cutOffEstimate;
                        case RUNNING -> t + 1 < STEPS ? game.get(t + 1).estimate
                                : new NetworkPass(value).forward(normalized(observations[world]))[0];
                    };
                }
                for (int t = 0; t < STEPS; t++) {
                    // The sum of all later surprises of the same game.
                    double factor = 1;
                    for (int k = t; k < STEPS; k++) {
                        Memory memory = game.get(k);
                        game.get(t).advantage += factor * (memory.reward + DISCOUNT * after[k] - memory.estimate);
                        factor *= DISCOUNT * DECAY;
                        if (memory.end != StepEnd.RUNNING) {
                            break;
                        }
                    }
                    game.get(t).target = game.get(t).advantage + game.get(t).estimate;
                    steps[t * WORLDS + world] = game.get(t);
                }
            }
            for (int epoch = 0; epoch < EPOCHS; epoch++) {
                for (int i = steps.length - 1; i > 0; i--) {
                    int other = random.nextInt(i + 1);
                    Memory swapped = steps[i];
                    steps[i] = steps[other];
                    steps[other] = swapped;
                }
                int size = steps.length / MINIBATCHES;
                for (int i = 0; i < MINIBATCHES; i++) {
                    learn(Arrays.copyOfRange(steps, i * size, (i + 1) * size), round);
                }
            }
            memories.forEach(List::clear);
        }

        void learn(Memory[] batch, int round) {
            double average = Arrays.stream(batch).mapToDouble(memory -> memory.advantage).average().orElseThrow();
            double deviation = Math.sqrt(Arrays.stream(batch)
                    .mapToDouble(memory -> Math.pow(memory.advantage - average, 2)).sum() / (batch.length - 1));
            double clip = new double[] {0.3, 0.3 - 0.25 / 3, 0.3 - 0.5 / 3, 0.05}[round];
            double bonus = new double[] {0.2, 0.15, 0.1, 0.1}[round];
            double[][] policyGradient = zeros(policyParameters);
            double[][] valueGradient = zeros(value.parameters());
            for (Memory memory : batch) {
                var pass = new NetworkPass(policy);
                double[] outputs = pass.forward(memory.input).clone();
                double advantage = (memory.advantage - average) / (deviation + 1e-8);
                // The loss is a simple function of five numbers, so its slopes can be measured.
                double[] slopes = new double[4];
                for (int i = 0; i < 4; i++) {
                    double before = outputs[i];
                    outputs[i] = before + 1e-5;
                    double more = policyLoss(outputs, memory, advantage, clip, bonus);
                    outputs[i] = before - 1e-5;
                    slopes[i] = (more - policyLoss(outputs, memory, advantage, clip, bonus)) / 2e-5 / batch.length;
                    outputs[i] = before;
                }
                double before = logDeviation[0];
                logDeviation[0] = before + 1e-5;
                double more = policyLoss(outputs, memory, advantage, clip, bonus);
                logDeviation[0] = before - 1e-5;
                double less = policyLoss(outputs, memory, advantage, clip, bonus);
                logDeviation[0] = before;
                policyGradient[policyGradient.length - 1][0] += (more - less) / 2e-5 / batch.length;
                pass.backward(slopes, policyGradient);

                var valuePass = new NetworkPass(value);
                double estimate = valuePass.forward(memory.input)[0];
                valuePass.backward(new double[] {(estimate - memory.target) / batch.length}, valueGradient);
            }
            updates++;
            adam(policyParameters, policyGradient, policyMoments,
                    new double[] {0.05, 0.05 - 0.04 / 3, 0.05 - 0.08 / 3, 0.01}[round]);
            adam(value.parameters(), valueGradient, valueMoments, new double[] {0.03, 0.025, 0.02, 0.02}[round]);
        }

        double policyLoss(double[] outputs, Memory memory, double advantage, double clip, double bonus) {
            double ratio = Math.exp(logProbability(outputs, memory) - memory.logProbability);
            double entropy = 0.5 * Math.log(2 * Math.PI * Math.E * Math.exp(2 * logDeviation[0]));
            for (int option = 0; option < 3; option++) {
                entropy -= probability(outputs, option) * Math.log(probability(outputs, option));
            }
            return -Math.min(ratio * advantage, Math.clamp(ratio, 1 - clip, 1 + clip) * advantage) - bonus * entropy;
        }

        void adam(double[][] parameters, double[][] gradient, double[][][] moments, double rate) {
            double norm = Math.sqrt(Arrays.stream(gradient).flatMapToDouble(Arrays::stream).map(x -> x * x).sum());
            double factor = Math.min(1, LONGEST_GRADIENT / norm);
            for (int row = 0; row < parameters.length; row++) {
                for (int i = 0; i < parameters[row].length; i++) {
                    double slope = factor * gradient[row][i];
                    moments[0][row][i] = 0.9 * moments[0][row][i] + 0.1 * slope;
                    moments[1][row][i] = 0.999 * moments[1][row][i] + 0.001 * slope * slope;
                    double average = moments[0][row][i] / (1 - Math.pow(0.9, updates));
                    double square = moments[1][row][i] / (1 - Math.pow(0.999, updates));
                    parameters[row][i] -= rate * average / (Math.sqrt(square) + 1e-5);
                }
            }
        }

        private static double[][] join(double[][] rows, double[] last) {
            double[][] all = Arrays.copyOf(rows, rows.length + 1);
            all[rows.length] = last;
            return all;
        }

        private static double[][] zeros(double[][] rows) {
            return Arrays.stream(rows).map(row -> new double[row.length]).toArray(double[][]::new);
        }
    }

    @Test
    void learnsTheSameAsThePlainOne() {
        Ppo ppo = Ppo.create(settings(), 9);
        var reference = new Reference();
        IntStream.range(0, WORLDS).forEach(world -> reference.memories.add(new ArrayList<>()));
        var luck = new SeededRandom(2);
        double[][] observations = draw(luck);
        for (int round = 0; round < ROUNDS; round++) {
            for (int step = 0; step < STEPS; step++) {
                List<Action> actions = ppo.act(observations);
                reference.act(observations);
                double[] rewards = new double[WORLDS];
                StepEnd[] ends = new StepEnd[WORLDS];
                for (int world = 0; world < WORLDS; world++) {
                    Memory memory = reference.memories.get(world).getLast();
                    assertEquals(memory.choice, actions.get(world).choice(0));
                    assertEquals(memory.value, actions.get(world).value(0), 1e-5);
                    rewards[world] = 3 * memory.choice + memory.value * observations[world][0];
                    ends[world] = StepEnd.values()[Math.max(0, luck.nextInt(8) - 5)];
                }
                double[][] last = draw(luck);
                ppo.reward(rewards, ends, last);
                reference.reward(rewards, ends, last);
                double[][] fresh = draw(luck);
                for (int world = 0; world < WORLDS; world++) {
                    observations[world] = ends[world] == StepEnd.RUNNING ? last[world] : fresh[world];
                }
            }
            LearningReport report = ppo.learn(observations);
            assertTrue(report.clipShare() > 0 && report.policyGradientNorm() > 0);
            reference.learn(observations, round);
            compare(reference.policy, ppo.policy().network(), "policy, round " + round);
            assertArrayEquals(reference.logDeviation, ppo.policy().logDeviations(), 1e-5);
        }
        assertTrue(Math.abs(reference.logDeviation[0] - Math.log(0.7)) > 0.01, "the deviation must have changed");
    }

    private static double[][] draw(RandomGenerator luck) {
        double[][] rows = new double[WORLDS][];
        Arrays.setAll(rows, i -> new double[] {luck.nextDouble(-2, 3), 100 * luck.nextDouble()});
        return rows;
    }

    private static void compare(Network expected, Network actual, String name) {
        for (int row = 0; row < expected.parameters().length; row++) {
            assertArrayEquals(expected.parameters()[row], actual.parameters()[row], 1e-5, name + ", row " + row);
        }
    }

    /** The trainer must do nothing but what the documentation tells callers to do themselves. */
    @Test
    void trainerPlaysLikeALoopByHand() {
        final class Game implements Environment {
            private RandomGenerator random;

            @Override
            public void reset(RandomGenerator random, double[] observation) {
                this.random = random;
                observation[0] = random.nextDouble();
                observation[1] = 1;
            }

            @Override
            public StepResult step(Action action, double[] observation) {
                observation[0] += action.value(0);
                observation[1] = random.nextDouble();
                return new StepResult(action.choice(0) - observation[0],
                        StepEnd.values()[Math.max(0, random.nextInt(6) - 3)]);
            }
        }
        Ppo trained = Ppo.create(settings(), 1);
        EnvironmentTrainer trainer = EnvironmentTrainer.create(trained, Game::new, 77);
        Ppo ppo = Ppo.create(settings(), 1);
        double[][] observations = new double[WORLDS][2];
        long[] games = new long[WORLDS];
        List<Game> worlds = IntStream.range(0, WORLDS).mapToObj(i -> new Game()).toList();
        for (int world = 0; world < WORLDS; world++) {
            worlds.get(world).reset(SeededRandom.derived(77, world, games[world]++), observations[world]);
        }
        for (int round = 0; round < 3; round++) {
            LearningReport report = trainer.learnRound().learning();
            while (!ppo.readyToLearn()) {
                List<Action> actions = ppo.act(observations);
                double[] rewards = new double[WORLDS];
                StepEnd[] ends = new StepEnd[WORLDS];
                double[][] last = new double[WORLDS][];
                for (int world = 0; world < WORLDS; world++) {
                    StepResult result = worlds.get(world).step(actions.get(world), observations[world]);
                    rewards[world] = result.reward();
                    ends[world] = result.end();
                    last[world] = observations[world].clone();
                    if (result.end() != StepEnd.RUNNING) {
                        worlds.get(world).reset(SeededRandom.derived(77, world, games[world]++), observations[world]);
                    }
                }
                ppo.reward(rewards, ends, last);
            }
            assertEquals(ppo.learn(observations), report);
        }
        assertEquals(ppo.toJson(), trained.toJson());
    }
}
