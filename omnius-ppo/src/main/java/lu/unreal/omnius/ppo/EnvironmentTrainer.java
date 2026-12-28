package lu.unreal.omnius.ppo;

import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import lu.unreal.omnius.neat.SeededRandom;

/**
 * Lets a {@link Ppo} play an {@link Environment} and learn from it, round by round. The worlds run in parallel if
 * {@link PpoSettings#parallel} is on; the results are the same either way.
 *
 * <p>Not thread-safe.
 */
public final class EnvironmentTrainer {
    private final Ppo ppo;
    private final long seed;
    private final Environment[] environments;
    private final double[][] observations;
    private final double[][] lastObservations;
    private final boolean[][] possible;
    private final double[] rewards;
    private final StepEnd[] ends;
    private final double[] sums;
    private final int[] lengths;
    private final long[] started;
    private boolean running;

    private EnvironmentTrainer(Ppo ppo, long seed, Environment[] environments) {
        this.ppo = ppo;
        this.seed = seed;
        this.environments = environments;
        int worlds = environments.length;
        observations = new double[worlds][ppo.settings().inputs()];
        lastObservations = new double[worlds][ppo.settings().inputs()];
        possible = new boolean[worlds][ppo.settings().actions().totalOptions()];
        rewards = new double[worlds];
        ends = new StepEnd[worlds];
        sums = new double[worlds];
        lengths = new int[worlds];
        started = new long[worlds];
    }

    /**
     * Creates a trainer, which starts new games in all worlds. If the learner has taken steps since its last round, they are
     * {@linkplain Ppo#discard forgotten}, because their games are gone.
     *
     * @param ppo learns; don't let it act or learn elsewhere as well
     * @param environment creates the environment of a world; called once for each
     * @param seed decides what is random in the games. If you load a learner to go on, take another one than before, or
     *        it plays the same games again
     * @return the trainer
     * @throws IllegalArgumentException if an argument or an environment is {@code null}, or two worlds got the same one
     */
    public static EnvironmentTrainer create(Ppo ppo, Supplier<? extends Environment> environment, long seed) {
        if (ppo == null || environment == null) {
            throw new IllegalArgumentException("ppo and environment must not be null");
        }
        Environment[] environments = new Environment[ppo.settings().worlds()];
        for (int i = 0; i < environments.length; i++) {
            environments[i] = environment.get();
            if (environments[i] == null) {
                throw new IllegalArgumentException("the supplier must not return null");
            }
            for (int other = 0; other < i; other++) {
                if (environments[other] == environments[i]) {
                    throw new IllegalArgumentException("the supplier must return a new environment for each world");
                }
            }
        }
        return new EnvironmentTrainer(ppo, seed, environments);
    }

    /** {@return the learner, for example to get its policy or to save it between two rounds} */
    public Ppo ppo() {
        return ppo;
    }

    /**
     * Plays until the round is complete, and learns from it. Games that are still running go on in the next round. If an
     * environment throws, this method finishes the step in the other worlds and then throws the same. The round is
     * forgotten, and the next call starts new games.
     *
     * @return what happened
     * @throws IllegalStateException if the numbers got too large to go on; see {@link Ppo#learn}
     */
    public RoundReport learnRound() {
        if (!running) {
            ppo.discard();
            forEachWorld(this::startGame);
            running = true;
        }
        boolean complete = false;
        try {
            int games = 0;
            double reward = 0;
            long length = 0;
            while (!ppo.readyToLearn()) {
                step();
                for (int world = 0; world < environments.length; world++) {
                    if (ends[world] != StepEnd.RUNNING) {
                        games++;
                        reward += sums[world];
                        length += lengths[world];
                    }
                }
                forEachWorld(world -> {
                    if (ends[world] != StepEnd.RUNNING) {
                        startGame(world);
                    }
                });
            }
            LearningReport learning = ppo.learn(observations);
            complete = true;
            return new RoundReport(learning, games, games == 0 ? Double.NaN : reward / games,
                    games == 0 ? Double.NaN : (double) length / games);
        } finally {
            running = complete;
        }
    }

    private void step() {
        forEachWorld(world -> {
            Arrays.fill(possible[world], true);
            environments[world].restrict(possible[world]);
        });
        boolean restricted = false;
        for (boolean[] mask : possible) {
            for (boolean option : mask) {
                restricted |= !option;
            }
        }
        var actions = ppo.act(observations, restricted ? possible : null);
        forEachWorld(world -> {
            StepResult result = environments[world].step(actions.get(world), observations[world]);
            rewards[world] = result.reward();
            ends[world] = result.end();
            sums[world] += result.reward();
            lengths[world]++;
            if (result.end() == StepEnd.CUT_OFF) {
                System.arraycopy(observations[world], 0, lastObservations[world], 0, observations[world].length);
            }
        });
        ppo.reward(rewards, ends, lastObservations);
    }

    private void startGame(int world) {
        sums[world] = 0;
        lengths[world] = 0;
        environments[world].reset(SeededRandom.derived(seed, world, started[world]++), observations[world]);
    }

    private void forEachWorld(IntConsumer task) {
        IntStream worlds = IntStream.range(0, environments.length);
        Throwable[] failures = new Throwable[environments.length];
        // A parallel stream may throw while other worlds are still running, so nothing is thrown before all are done.
        (ppo.settings().parallel() ? worlds.parallel() : worlds).forEach(world -> {
            try {
                task.accept(world);
            } catch (RuntimeException | Error e) {
                failures[world] = e;
            }
        });
        for (Throwable failure : failures) {
            if (failure instanceof Error error) {
                throw error;
            }
            if (failure != null) {
                throw (RuntimeException) failure;
            }
        }
    }
}
