package lu.unreal.omnius.ppo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.network.HiddenActivation;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class PpoTest {
    private static final int WORLDS = 150;
    private static final int STEPS = 6;
    private static final ActionSpace SPACE = ActionSpace.mixed(new int[] {3, 2}, 1);

    /** Settings that use everything there is. */
    private static PpoSettings.Builder settings() {
        return PpoSettings.builder(4, SPACE, WORLDS).stepsPerRound(STEPS).policyLayers(List.of(8, 5))
                .valueLayers(List.of(7)).epochs(2).minibatches(3).normalizeObservations(true).normalizeRewards(true)
                .valueClipRange(5).targetKl(0.5).learningRate(Schedule.linear(0.003, 0.001, 4));
    }

    /** Games whose observations, rewards and ends depend on the actions and on luck. */
    private static final class Games {
        final SeededRandom random = new SeededRandom(8);
        double[][] observations = observations();
        final double[] rewards = new double[WORLDS];
        final StepEnd[] ends = new StepEnd[WORLDS];

        double[][] observations() {
            double[][] rows = new double[WORLDS][];
            Arrays.setAll(rows, i -> random.doubles(4, -3, 5).toArray());
            return rows;
        }

        boolean[][] masks() {
            boolean[][] rows = new boolean[WORLDS][];
            for (int i = 0; i < WORLDS; i += 2) {
                rows[i] = new boolean[] {true, random.nextBoolean(), true, true, random.nextBoolean()};
            }
            return rows;
        }

        void step(Ppo ppo) {
            boolean[][] masks = masks();
            List<Action> actions = ppo.act(observations, masks);
            for (int i = 0; i < WORLDS; i++) {
                if (masks[i] != null) {
                    assertTrue(masks[i][actions.get(i).choice(0)] && masks[i][3 + actions.get(i).choice(1)]);
                }
                rewards[i] = actions.get(i).choice(0) + actions.get(i).value(0) * observations[i][0];
                double luck = random.nextDouble();
                ends[i] = luck < 0.1 ? StepEnd.ENDED : luck < 0.2 ? StepEnd.CUT_OFF : StepEnd.RUNNING;
            }
            double[][] last = observations();
            ppo.reward(rewards, ends, last);
            double[][] next = observations();
            for (int i = 0; i < WORLDS; i++) {
                observations[i] = ends[i] == StepEnd.RUNNING ? last[i] : next[i];
            }
        }
    }

    private static Ppo play(Ppo ppo, Games games, int steps) {
        for (int i = 0; i < steps; i++) {
            games.step(ppo);
            if (ppo.readyToLearn()) {
                ppo.learn(games.observations);
            }
        }
        return ppo;
    }

    @Test
    void sameWithAndWithoutThreads() {
        // Everything but the setting itself must be the same.
        String parallel = play(Ppo.create(settings().build(), 1), new Games(), 20).toJson();
        String single = play(Ppo.create(settings().parallel(false).build(), 1), new Games(), 20).toJson();
        assertEquals(parallel.replace("\"parallel\":true", "\"parallel\":false"), single);
        assertNotEquals(single, play(Ppo.create(settings().parallel(false).build(), 2), new Games(), 20).toJson());
    }

    @Test
    void goesOnExactlyAfterLoading() {
        var games = new Games();
        var sameGames = new Games();
        Ppo ppo = Ppo.create(settings().build(), 1);
        Ppo reloaded = Ppo.fromJson(ppo.toJson());
        for (int i = 0; i < 3 * STEPS + 2; i++) {
            games.step(ppo);
            sameGames.step(reloaded);
            // Also when the round is complete, but not learned from yet.
            reloaded = Ppo.fromJson(reloaded.toJson());
            if (ppo.readyToLearn()) {
                assertEquals(ppo.learn(games.observations), reloaded.learn(sameGames.observations));
                reloaded = Ppo.fromJson(reloaded.toJson());
            }
            assertEquals(ppo.toJson(), reloaded.toJson());
        }
        assertEquals(3, reloaded.round());
        assertEquals((3 * STEPS + 2) * WORLDS, reloaded.totalSteps());
        assertEquals(STEPS - 2, reloaded.stepsUntilLearning());
    }

    /** Whoever can't save games cuts all of them off before learning, and starts new ones. */
    @Test
    void newGamesDoNotChangeWhatIsLearnedFromTheOldOnes() {
        String[] results = new String[3];
        LearningReport[] reports = new LearningReport[3];
        for (int variant = 0; variant < 3; variant++) {
            var games = new Games();
            Ppo ppo = play(Ppo.create(settings().build(), 1), games, STEPS - 1);
            ppo.act(games.observations);
            StepEnd[] ends = new StepEnd[WORLDS];
            Arrays.fill(ends, StepEnd.CUT_OFF);
            ppo.reward(games.rewards, ends, games.observations());
            assertTrue(ppo.readyToLearn());
            double[][] next = variant == 0 ? new double[WORLDS][] : new double[WORLDS][4];
            if (variant == 2) {
                for (double[] row : next) {
                    Arrays.fill(row, 1000);
                }
            }
            reports[variant] = ppo.learn(next);
            results[variant] = ppo.toJson();
        }
        assertEquals(results[0], results[1]);
        assertEquals(results[0], results[2]);
        assertEquals(reports[0], reports[1]);
        assertEquals(reports[0], reports[2]);
    }

    @Test
    void whatGamesGoOnFromMatters() {
        String[] results = new String[2];
        for (int variant = 0; variant < 2; variant++) {
            var games = new Games();
            Ppo ppo = play(Ppo.create(settings().build(), 1), games, STEPS - 1);
            ppo.act(games.observations);
            StepEnd[] ends = new StepEnd[WORLDS];
            Arrays.fill(ends, StepEnd.RUNNING);
            ppo.reward(games.rewards, ends);
            double[][] next = games.observations();
            next[3][0] += variant;
            ppo.learn(next);
            results[variant] = ppo.toJson();
        }
        assertNotEquals(results[0], results[1]);
    }

    @Test
    void wrongInputChangesNothing() {
        var games = new Games();
        Ppo ppo = play(Ppo.create(settings().build(), 1), games, 2);
        String before = ppo.toJson();
        double[][] good = games.observations();
        double[][] bad = games.observations();
        bad[WORLDS - 1][3] = Double.NaN;
        boolean[][] masks = new boolean[WORLDS][];
        masks[5] = new boolean[] {true, true, true, false, false};
        assertThrows(IllegalArgumentException.class, () -> ppo.act(bad));
        double[][] huge = games.observations();
        huge[0][0] = Double.MAX_VALUE;
        assertThrows(IllegalArgumentException.class, () -> ppo.act(huge));
        assertThrows(IllegalArgumentException.class, () -> ppo.act(null));
        assertThrows(IllegalArgumentException.class, () -> ppo.act(new double[2][4]));
        assertThrows(IllegalArgumentException.class, () -> ppo.act(good, masks));
        assertThrows(IllegalStateException.class, () -> ppo.reward(new double[WORLDS], new StepEnd[WORLDS]));
        assertThrows(IllegalStateException.class, () -> ppo.learn(good));
        assertEquals(before, ppo.toJson());

        ppo.act(good);
        StepEnd[] ends = new StepEnd[WORLDS];
        Arrays.fill(ends, StepEnd.RUNNING);
        double[] rewards = new double[WORLDS];
        double[] endless = rewards.clone();
        endless[7] = 1e200;
        StepEnd[] cutOff = ends.clone();
        cutOff[2] = StepEnd.CUT_OFF;
        assertThrows(IllegalStateException.class, () -> ppo.act(good));
        assertThrows(IllegalStateException.class, ppo::toJson);
        assertThrows(IllegalArgumentException.class, () -> ppo.reward(endless, ends));
        assertThrows(IllegalArgumentException.class, () -> ppo.reward(rewards, new StepEnd[WORLDS]));
        assertThrows(IllegalArgumentException.class, () -> ppo.reward(rewards, cutOff));
        assertThrows(IllegalArgumentException.class, () -> ppo.reward(rewards, cutOff, new double[WORLDS][]));
        ppo.reward(rewards, ends);

        var sameGames = new Games();
        Ppo same = play(Ppo.create(settings().build(), 1), sameGames, 2);
        same.act(good);
        same.reward(rewards, ends);
        assertEquals(same.toJson(), ppo.toJson());
        play(ppo, games, STEPS - 4);
        games.step(ppo);
        assertTrue(ppo.readyToLearn());
        assertThrows(IllegalStateException.class, () -> ppo.act(good));
    }

    @Test
    void refusesEverythingAfterAFailure() {
        var games = new Games();
        Ppo ppo = play(Ppo.create(settings().normalizeRewards(false).valueClipRange(0).build(), 1), games, STEPS - 1);
        ppo.act(games.observations);
        double[] rewards = games.rewards.clone();
        rewards[0] = 1e100;
        StepEnd[] ends = new StepEnd[WORLDS];
        Arrays.fill(ends, StepEnd.ENDED);
        ppo.reward(rewards, ends);
        // The square of the gradient is more than a double can hold after this.
        PpoSettings wild = settings().normalizeRewards(false).valueClipRange(0)
                .valueLearningRate(Schedule.constant(1e200)).build();
        Ppo failing = Ppo.fromJson(ppo.toJson(), wild);
        assertThrows(IllegalStateException.class, () -> failing.learn(games.observations));
        assertThrows(IllegalStateException.class, failing::toJson);
        assertThrows(IllegalStateException.class, failing::policy);
        assertThrows(IllegalStateException.class, failing::discard);
        assertThrows(IllegalStateException.class, () -> failing.act(games.observations));
    }

    @Test
    void nobodyChangesAPolicy() {
        Policy policy = Ppo.create(settings().build(), 1).policy();
        String before = policy.toJson();
        policy.newPlayer().pass().network().parameters()[0][0] = 7;
        policy.network().parameters()[0][0] = 7;
        assertEquals(before, policy.toJson());
    }

    /** The usual formula, by which learning must not depend on the size of rewards or inputs. */
    @Test
    void normalisesSmallNumbers() {
        var random = new SeededRandom(1);
        var statistics = new RunningStatistics(1);
        for (int i = 0; i < 5000; i++) {
            statistics.add(new double[] {3 + 1e-3 * random.nextGaussian()});
        }
        double[] result = new double[1];
        statistics.normalize(new double[] {3.001}, result);
        assertEquals(1, result[0], 0.05);
        statistics.normalize(new double[] {4}, result);
        assertEquals(10, result[0]);
    }

    @Test
    void discardForgetsTheRound() {
        var games = new Games();
        Ppo ppo = play(Ppo.create(settings().build(), 1), games, STEPS + 3);
        ppo.act(games.observations);
        ppo.discard();
        assertTrue(ppo.toJson().contains("\"runningReturns\":[0.0,0.0,"));
        assertEquals(STEPS, ppo.stepsUntilLearning());
        assertEquals(1, ppo.round());
        play(ppo, games, STEPS);
        assertEquals(2, ppo.round());
    }

    @Test
    void learnsOnlyWhatItMay() {
        // Above the target after the first change, so nothing more follows; the value network goes on.
        var games = new Games();
        Ppo ppo = play(Ppo.create(settings().targetKl(1e-12).build(), 1), games, STEPS - 1);
        games.step(ppo);
        LearningReport report = ppo.learn(games.observations);
        assertEquals(1, report.policyUpdates());
        assertTrue(ppo.toJson().contains("\"steps\":\"6\""), "the value network must take all 6 steps");

        // A learning rate of 0 for the policy changes only the value network.
        PpoSettings still = settings().learningRate(Schedule.constant(0)).valueLearningRate(Schedule.constant(0.01))
                .normalizeObservations(false).build();
        Ppo second = Ppo.create(still, 1);
        String before = second.policy().toJson();
        play(second, new Games(), STEPS);
        assertEquals(before, second.policy().toJson());
    }

    @Test
    void changesSettingsWhenLoading() {
        Ppo ppo = play(Ppo.create(settings().build(), 1), new Games(), STEPS + 1);
        PpoSettings changed = settings().parallel(false).epochs(7).learningRate(Schedule.constant(0.1))
                .adamEpsilon(1e-3).build();
        Ppo loaded = Ppo.fromJson(ppo.toJson(), changed);
        assertSame(changed, loaded.settings());
        assertEquals(1, loaded.round());
        assertTrue(loaded.toJson().contains("\"epsilon\":0.001"));
        for (PpoSettings wrong : List.of(settings().stepsPerRound(7).build(), settings().policyLayers(List.of(8)).build(),
                settings().valueLayers(List.of(8)).build(), settings().activation(HiddenActivation.RELU).build(),
                settings().normalizeRewards(false).build(), settings().normalizeObservations(false).build())) {
            assertThrows(IllegalArgumentException.class, () -> Ppo.fromJson(ppo.toJson(), wrong));
        }
    }

    @Test
    void startsWithAPolicy() {
        var games = new Games();
        Policy policy = play(Ppo.create(settings().build(), 1), games, STEPS).policy();
        String before = policy.toJson();
        Ppo next = Ppo.create(settings().epochs(1).build(), 5, policy);
        assertEquals(before, next.policy().toJson());
        play(next, games, STEPS);
        assertNotEquals(before, next.policy().toJson());
        assertEquals(before, policy.toJson());
        assertThrows(IllegalArgumentException.class,
                () -> Ppo.create(settings().normalizeObservations(false).build(), 5, policy));
        assertThrows(IllegalArgumentException.class,
                () -> Ppo.create(settings().policyLayers(List.of(3)).build(), 5, policy));
    }

    @Test
    void policyPlaysAsItLearned() {
        var games = new Games();
        Ppo ppo = play(Ppo.create(settings().build(), 1), games, STEPS);
        PolicyPlayer player = ppo.policy().newPlayer();
        PolicyPlayer loaded = Policy.fromJson(ppo.policy().toJson()).newPlayer();
        double[] observation = {1, -2, 0.5, 3};
        assertEquals(player.best(observation).value(0), loaded.best(observation).value(0));
        assertEquals(player.mean(0), player.best(observation).value(0));
        for (int option = 0; option < 3; option++) {
            assertEquals(player.probability(0, option), loaded.probability(0, option));
        }
        assertEquals(player.sample(observation, new SeededRandom(1)).value(0),
                loaded.sample(observation, new SeededRandom(1)).value(0));
        player.best(observation, new boolean[] {false, true, false, true, true});
        assertEquals(1, player.probability(0, 1));
        assertThrows(IllegalArgumentException.class, () -> player.best(new double[3]));
        assertThrows(IndexOutOfBoundsException.class, () -> player.probability(1, 2));
        // Between -10 and 10, so it was normalised.
        assertEquals(10, limitedInput(player));
    }

    private static double limitedInput(PolicyPlayer player) {
        player.best(new double[] {1e9, 0, 0, 0});
        return player.pass().value(0, 0);
    }

    @Test
    void playingCreatesNoObjects() {
        PolicyPlayer player = Ppo.create(settings().build(), 1).policy().newPlayer();
        var random = new SeededRandom(1);
        double[] observation = {1, -2, 0.5, 3};
        var threads = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long smallest = Long.MAX_VALUE;
        // The first times, the JVM may create something of its own.
        for (int i = 0; i < 20; i++) {
            long before = threads.getCurrentThreadAllocatedBytes();
            for (int k = 0; k < 1000; k++) {
                player.sample(observation, random);
                player.best(observation);
            }
            smallest = Math.min(smallest, threads.getCurrentThreadAllocatedBytes() - before);
        }
        assertTrue(smallest < 1000, "2,000 decisions allocated " + smallest + " bytes");
    }

    @Test
    void rejectsDamagedDocuments() {
        String json = play(Ppo.create(settings().build(), 1), new Games(), STEPS + 1).toJson();
        for (String[] change : new String[][] {{"\"taken\":1", "\"taken\":2"}, {"\"round\":1", "\"round\":-1"}, {"\"round\":1", "\"round\":2147483647"},
                {"\"count\":\"1050\"", "\"count\":\"9223372036854775807\""},
                {"\"steps\":\"6\"", "\"steps\":\"9223372036854775807\""},
                {"\"totalSteps\":\"1050\"", "\"totalSteps\":\"0\""},
                {"\"options\":[3,2],\"continuousValues\":1,\"worlds\"", "\"options\":[2,2],\"continuousValues\":1,\"worlds\""},
                {"\"possible\":[", "\"possible\":[1,"}, {"\"valueLayers\":[7]", "\"valueLayers\":[6]"},
                {"\"version\":1", "\"version\":2"}}) {
            assertTrue(json.contains(change[0]), change[0]);
            String damaged = json.replaceFirst(Pattern.quote(change[0]), change[1]);
            assertThrows(SaveFormatException.class, () -> Ppo.fromJson(damaged), change[1]);
        }
    }

    @Test
    void rejectsImpossibleSettings() {
        List<PpoSettings.Builder> wrong = List.of(settings().epochs(0), settings().minibatches(451),
                settings().discount(1.1), settings().advantageDecay(-0.1), settings().policyLayers(null),
                settings().policyLayers(List.of(0)), settings().clipRange(Schedule.constant(0)),
                settings().initialDeviation(0), settings().targetKl(Double.NaN), settings().stepsPerRound(2_000_000_000),
                PpoSettings.builder(0, SPACE, 1), PpoSettings.builder(1, null, 1), PpoSettings.builder(1, SPACE, 0));
        for (PpoSettings.Builder builder : wrong) {
            assertThrows(IllegalArgumentException.class, builder::build);
        }
        assertThrows(IllegalArgumentException.class, () -> ActionSpace.choices());
        assertThrows(IllegalArgumentException.class, () -> ActionSpace.choices(3, 1));
        assertThrows(IllegalArgumentException.class,
                () -> ActionSpace.choices(Integer.MAX_VALUE, Integer.MAX_VALUE, 5));
        assertThrows(IllegalArgumentException.class, () -> new Schedule(1, 2, 0));
        assertEquals(0.75, Schedule.linear(1, 0.5, 10).at(5));
        assertEquals(0.5, Schedule.linear(1, 0.5, 10).at(11));
        assertFalse(settings().valueLearningRate(null).build().valueLearningRate() == null);
    }
}
