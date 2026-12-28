package lu.unreal.omnius.ppo;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.network.Adam;
import lu.unreal.omnius.network.Network;
import lu.unreal.omnius.network.NetworkPass;

/**
 * Learns to act with PPO (Proximal Policy Optimization). Your program runs the games, called worlds here, side by side:
 *
 * <ol>
 * <li>{@link #act} decides what each player does.
 * <li>Your program does it, and tells with {@link #reward} what it brought.
 * <li>Once {@link #readyToLearn} says so, {@link #learn} makes what paid off more likely.
 * </ol>
 *
 * <p>If your game fits behind an {@link Environment}, an {@link EnvironmentTrainer} does all this.
 *
 * <p>There are two networks: the {@link #policy}, which decides, and one that estimates how well things will go, which
 * only helps to learn. The same settings, seed and calls always give the same results, with any number of threads.
 *
 * <p>Not thread-safe, but it uses several threads itself if {@link PpoSettings#parallel} is on.
 */
public final class Ppo {
    private static final String FORMAT = "omnius-ppo";
    private static final int VERSION = 1;
    /**
     * How many steps a thread computes at a time. Their sums are added in order, so this number is part of what decides
     * the results, and the number of threads is not.
     */
    private static final int PART = 64;

    private final PpoSettings settings;
    private final SeededRandom random;
    private final Network policy;
    private final double[] logDeviations;
    /** Those of the network, then one for the deviations. */
    private final double[][] policyParameters;
    private final Network value;
    private final double[][] valueParameters;
    private final Adam policyAdam;
    private final Adam valueAdam;
    /** Both are {@code null} if nothing is normalised. */
    private final RunningStatistics observationStatistics;
    private final RunningStatistics returnStatistics;
    /** For each world, the discounted rewards of its game so far. */
    private final double[] runningReturns;
    private final CollectedSteps steps;
    private int round;
    private long totalSteps;
    /** How many steps every world has taken in this round. */
    private int taken;
    private boolean waitingForRewards;
    /** Learning stopped halfway, so the networks are of no use any more. */
    private boolean failed;

    // Used again and again, without any meaning in between.
    private final List<GradientWorker> workers = new ArrayList<>();
    private final Part[] parts;
    private final ActionDistribution distribution;
    private final double[][] seen;
    private final double[][] outputs;
    private final double[] estimates;
    private final List<Action> actions;

    /** The passes that one thread uses for some of the worlds. */
    private record Part(NetworkPass policy, NetworkPass value) {
    }

    private Ppo(PpoSettings settings, SeededRandom random, Policy start, Network value, Adam policyAdam,
            Adam valueAdam, RunningStatistics returnStatistics) {
        this.settings = settings;
        this.random = random;
        policy = start.sharedNetwork();
        logDeviations = start.logDeviations();
        observationStatistics = start.statistics();
        this.value = value;
        this.returnStatistics = returnStatistics;
        policyParameters = withDeviations(policy, logDeviations);
        valueParameters = value.parameters();
        this.policyAdam = policyAdam;
        this.valueAdam = valueAdam;
        int worlds = settings.worlds();
        runningReturns = new double[worlds];
        steps = new CollectedSteps(settings);
        parts = new Part[(worlds + PART - 1) / PART];
        Arrays.setAll(parts, i -> new Part(new NetworkPass(policy), new NetworkPass(value)));
        distribution = new ActionDistribution(settings.actions(), logDeviations);
        seen = new double[worlds][settings.inputs()];
        outputs = new double[worlds][settings.actions().outputs()];
        estimates = new double[worlds];
        actions = Collections.unmodifiableList(
                IntStream.range(0, worlds).mapToObj(i -> new Action(settings.actions())).toList());
    }

    private static double[][] withDeviations(Network policy, double[] logDeviations) {
        double[][] parameters = policy.parameters();
        double[][] all = Arrays.copyOf(parameters, parameters.length + 1);
        all[parameters.length] = logDeviations;
        return all;
    }

    /**
     * Starts with random networks. At first, all options are about equally likely.
     *
     * @param settings what to learn, and how
     * @param seed decides all random numbers
     * @return a new learner
     * @throws IllegalArgumentException if the settings are {@code null}
     */
    public static Ppo create(PpoSettings settings, long seed) {
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        var random = new SeededRandom(seed);
        double[] logDeviations = new double[settings.actions().continuousValues()];
        Arrays.fill(logDeviations, StrictMath.log(settings.initialDeviation()));
        var start = new Policy(settings.actions(), Network.create(settings.policyShape(), 0.01, random), logDeviations,
                settings.normalizeObservations() ? new RunningStatistics(settings.inputs()) : null);
        return start(settings, random, start);
    }

    /**
     * Starts with a policy that has learned something before, for example to go on in a harder version of a game. The
     * network that estimates how well things will go starts anew, so the policy may get a little worse at first.
     *
     * @param settings what to learn, and how; the inputs, the actions, the policy network and whether observations are
     *        normalised must be those of the policy. {@link PpoSettings#initialDeviation} has no effect, as the policy
     *        has deviations of its own
     * @param seed decides all random numbers
     * @param start the policy to start with, which itself doesn't change
     * @return a new learner
     * @throws IllegalArgumentException if an argument is {@code null} or the policy doesn't fit the settings
     */
    public static Ppo create(PpoSettings settings, long seed, Policy start) {
        if (settings == null || start == null) {
            throw new IllegalArgumentException("settings and start must not be null");
        }
        String problem = mismatch(settings, start);
        if (problem != null) {
            throw new IllegalArgumentException(problem);
        }
        return start(settings, new SeededRandom(seed), copy(start.sharedNetwork(), start.logDeviations(),
                start.statistics(), start.actions()));
    }

    private static Ppo start(PpoSettings settings, SeededRandom random, Policy start) {
        Network value = Network.create(settings.valueShape(), 1, random);
        return new Ppo(settings, random, start, value,
                Adam.create(withDeviations(start.sharedNetwork(), start.logDeviations()), settings.adamEpsilon()),
                Adam.create(value.parameters(), settings.adamEpsilon()),
                settings.normalizeRewards() ? new RunningStatistics(1) : null);
    }

    private static Policy copy(Network network, double[] logDeviations, RunningStatistics statistics,
            ActionSpace actions) {
        return new Policy(actions, network.copy(), logDeviations.clone(),
                statistics == null ? null : statistics.copy());
    }

    /** {@return what keeps a policy from being used with the settings, or {@code null} if it can be} */
    private static String mismatch(PpoSettings settings, Policy policy) {
        if (!policy.actions().equals(settings.actions())) {
            return "the policy has other actions than the settings: " + policy.actions() + ", not "
                    + settings.actions();
        }
        if (!policy.sharedNetwork().shape().equals(settings.policyShape())) {
            return "the policy has another network than the settings: " + policy.sharedNetwork().shape() + ", not "
                    + settings.policyShape();
        }
        if (policy.normalizesObservations() != settings.normalizeObservations()) {
            return "the policy " + (policy.normalizesObservations() ? "normalises" : "doesn't normalise")
                    + " observations, unlike the settings";
        }
        return null;
    }

    /** {@return the settings} */
    public PpoSettings settings() {
        return settings;
    }

    /** {@return the number of the current round, starting with 0; it goes up with each {@link #learn}} */
    public int round() {
        return round;
    }

    /** {@return how many steps all worlds have taken together since the start} */
    public long totalSteps() {
        return totalSteps;
    }

    /** {@return how many more steps every world takes before {@link #learn}} */
    public int stepsUntilLearning() {
        return settings.stepsPerRound() - taken;
    }

    /** {@return whether the round is complete, so that {@link #learn} has to come next} */
    public boolean readyToLearn() {
        return taken == settings.stepsPerRound() && !waitingForRewards;
    }

    /**
     * Decides what each player does. All options are possible.
     *
     * @param observations for each world, what its player sees; they are copied
     * @return for each world, the action; always the same objects, which the next call overwrites
     * @throws IllegalArgumentException if an observation is missing, has the wrong size or a number beyond 1e100
     * @throws IllegalStateException if {@link #reward} or {@link #learn} has to come first
     */
    public List<Action> act(double[][] observations) {
        return act(observations, null);
    }

    /**
     * Decides what each player does, if not everything is possible at every time. Options that are not possible are never
     * chosen, and the policy learns nothing about them from this step.
     *
     * @param observations for each world, what its player sees; they are copied
     * @param possible for each world, which options its player can choose: those of all choices one after the other,
     *        with at least one for each choice. A row can be {@code null} if everything is possible, and so can the whole
     *        array. They are copied
     * @return for each world, the action; always the same objects, which the next call overwrites
     * @throws IllegalArgumentException if an observation or mask is missing, has the wrong size or isn't valid
     * @throws IllegalStateException if {@link #reward} or {@link #learn} has to come first
     */
    public List<Action> act(double[][] observations, boolean[][] possible) {
        checkUsable();
        if (waitingForRewards) {
            throw new IllegalStateException("reward must be called before the next act");
        }
        if (readyToLearn()) {
            throw new IllegalStateException("learn must be called before the next act");
        }
        int worlds = settings.worlds();
        Checks.rows(observations, worlds, "observations");
        for (double[] observation : observations) {
            Checks.observation(observation, settings.inputs());
        }
        if (possible != null) {
            Checks.rows(possible, worlds, "possible");
            for (boolean[] mask : possible) {
                Checks.mask(mask, settings.actions());
            }
        }

        if (observationStatistics != null) {
            for (double[] observation : observations) {
                observationStatistics.add(observation);
            }
        }
        int first = taken * worlds;
        forEachWorld((part, world) -> {
            double[] stored = steps.observations[first + world];
            look(observations[world], stored);
            System.arraycopy(part.policy().forward(stored), 0, outputs[world], 0, outputs[world].length);
            steps.estimates[first + world] = part.value().forward(stored)[0];
        });
        // One after the other, because the random numbers must come in the same order.
        for (int world = 0; world < worlds; world++) {
            int step = first + world;
            boolean[] mask = possible == null || possible[world] == null ? null : possible[world].clone();
            steps.possible[step] = mask;
            Action action = actions.get(world);
            distribution.set(outputs[world], mask);
            distribution.sample(random, action);
            System.arraycopy(action.choices, 0, steps.choices[step], 0, action.choices.length);
            System.arraycopy(action.values, 0, steps.values[step], 0, action.values.length);
            steps.logProbabilities[step] = distribution.logProbability(action.choices, action.values);
        }
        waitingForRewards = true;
        return actions;
    }

    private interface WorldTask {
        void run(Part part, int world);
    }

    private void forEachWorld(WorldTask task) {
        forEachPart(parts.length, i -> {
            int end = Math.min((i + 1) * PART, settings.worlds());
            for (int world = i * PART; world < end; world++) {
                task.run(parts[i], world);
            }
        });
    }

    private void forEachPart(int count, IntConsumer task) {
        IntStream all = IntStream.range(0, count);
        (settings.parallel() && count > 1 ? all.parallel() : all).forEach(task);
    }

    /** Writes an observation as the networks see it to the result. */
    private void look(double[] observation, double[] result) {
        if (observationStatistics == null) {
            System.arraycopy(observation, 0, result, 0, result.length);
        } else {
            observationStatistics.normalize(observation, result);
        }
    }

    /**
     * Tells what the last actions brought, if no game was cut off.
     *
     * @param rewards for each world, how good the step was; add them up if a step lasts several ticks of your game
     * @param ends for each world, whether its game goes on
     * @throws IllegalArgumentException if something is missing or beyond 1e100, or a game was cut off
     * @throws IllegalStateException if {@link #act} has to come first
     */
    public void reward(double[] rewards, StepEnd[] ends) {
        reward(rewards, ends, null);
    }

    /**
     * Tells what the last actions brought. If a game doesn't go on, start another one in its world; the next
     * {@link #act} gets the first observation of that.
     *
     * @param rewards for each world, how good the step was; add them up if a step lasts several ticks of your game
     * @param ends for each world, whether its game goes on
     * @param lastObservations for each world whose game was {@linkplain StepEnd#CUT_OFF cut off}, what its player saw
     *        after the step. The other rows are not read and can be {@code null}, and so can the whole array if no game was
     *        cut off
     * @throws IllegalArgumentException if something is missing, has the wrong size or is beyond 1e100
     * @throws IllegalStateException if {@link #act} has to come first
     */
    public void reward(double[] rewards, StepEnd[] ends, double[][] lastObservations) {
        checkUsable();
        if (!waitingForRewards) {
            throw new IllegalStateException("act must be called before reward");
        }
        int worlds = settings.worlds();
        if (rewards == null || rewards.length != worlds) {
            throw new IllegalArgumentException("rewards must have one number for each of the " + worlds + " worlds: "
                    + (rewards == null ? "null" : "it has " + rewards.length));
        }
        Checks.rows(ends, worlds, "ends");
        for (int world = 0; world < worlds; world++) {
            Checks.number(rewards[world], "rewards", world);
            if (ends[world] == null) {
                throw new IllegalArgumentException("ends[" + world + "] must not be null");
            }
            if (ends[world] == StepEnd.CUT_OFF) {
                Checks.rows(lastObservations, worlds, "lastObservations");
                Checks.observation(lastObservations[world], settings.inputs());
            }
        }

        int first = taken * worlds;
        estimate(lastObservations, ends, StepEnd.CUT_OFF);
        if (returnStatistics != null) {
            for (int world = 0; world < worlds; world++) {
                runningReturns[world] = settings.discount() * runningReturns[world] + rewards[world];
                returnStatistics.add(runningReturns[world]);
            }
        }
        for (int world = 0; world < worlds; world++) {
            int step = first + world;
            steps.rewards[step] = returnStatistics == null ? rewards[world] : returnStatistics.scale(rewards[world]);
            steps.ends[step] = ends[world];
            steps.cutOffEstimates[step] = ends[world] == StepEnd.CUT_OFF ? estimates[world] : 0;
            if (ends[world] != StepEnd.RUNNING) {
                runningReturns[world] = 0;
            }
        }
        taken++;
        totalSteps += worlds;
        waitingForRewards = false;
    }

    /** Lets the value network estimate how it goes on in all worlds whose last step had this end. */
    private void estimate(double[][] observations, StepEnd[] ends, StepEnd end) {
        forEachWorld((part, world) -> {
            if (ends[world] == end) {
                look(observations[world], seen[world]);
                estimates[world] = part.value().forward(seen[world])[0];
            }
        });
    }

    /**
     * Learns from the steps of this round, and starts the next one.
     *
     * @param observations for each world, what its player sees now, just as for the next {@link #act}. Only the rows of
     *        worlds whose game is still {@linkplain StepEnd#RUNNING running} are read; the others can be {@code null}
     * @return what happened
     * @throws IllegalArgumentException if an observation is missing, has the wrong size or a number beyond 1e100
     * @throws IllegalStateException if the round isn't complete yet; or if the numbers got too large to go on, which
     *         comes from learning too fast. After that, this object throws whatever you call; go on from what you saved
     */
    public LearningReport learn(double[][] observations) {
        checkUsable();
        if (!readyToLearn()) {
            throw new IllegalStateException("the round is not complete: " + (waitingForRewards ? "reward is missing"
                    : stepsUntilLearning() + " more steps are missing"));
        }
        int worlds = settings.worlds();
        StepEnd[] lastEnds = Arrays.copyOfRange(steps.ends, steps.size() - worlds, steps.size());
        Checks.rows(observations, worlds, "observations");
        for (int world = 0; world < worlds; world++) {
            if (lastEnds[world] == StepEnd.RUNNING) {
                Checks.observation(observations[world], settings.inputs());
            }
        }

        failed = true;
        estimate(observations, lastEnds, StepEnd.RUNNING);
        steps.computeAdvantages(estimates, settings.discount(), settings.advantageDecay());
        var totals = new Totals();
        int[] order = IntStream.range(0, steps.size()).toArray();
        for (int epoch = 0; epoch < settings.epochs(); epoch++) {
            shuffle(order);
            totals.startEpoch();
            for (int i = 0; i < settings.minibatches(); i++) {
                int from = (int) ((long) order.length * i / settings.minibatches());
                int to = (int) ((long) order.length * (i + 1) / settings.minibatches());
                learnFrom(order, from, to, totals);
            }
        }
        LearningReport report = totals.report(round, totalSteps, steps.explainedVariance());
        round++;
        taken = 0;
        failed = false;
        return report;
    }

    private void checkUsable() {
        if (failed) {
            throw new IllegalStateException("learning failed before; go on from a saved learner or policy");
        }
    }

    private void shuffle(int[] order) {
        for (int i = order.length - 1; i > 0; i--) {
            int other = random.nextInt(i + 1);
            int swapped = order[i];
            order[i] = order[other];
            order[other] = swapped;
        }
    }

    private void learnFrom(int[] order, int from, int to, Totals totals) {
        GradientWorker.Batch batch = batch(order, from, to, !totals.policyStopped);
        int count = (to - from + PART - 1) / PART;
        while (workers.size() < count) {
            workers.add(new GradientWorker(settings.actions(), policy, logDeviations, value));
        }
        forEachPart(count, i -> workers.get(i).compute(steps, order, from + i * PART,
                Math.min(from + (i + 1) * PART, to), batch));
        GradientWorker sum = workers.get(0);
        for (int i = 1; i < count; i++) {
            sum.add(workers.get(i));
        }

        double valueNorm = clip(sum.valueGradient);
        valueAdam.step(valueParameters, sum.valueGradient, settings.valueLearningRate().at(round));
        totals.addValue(sum.valueLoss, valueNorm);
        if (batch.policyLearns()) {
            double policyNorm = clip(sum.policyGradient);
            totals.addPolicy(sum, policyNorm);
            if (settings.targetKl() > 0 && sum.kl > settings.targetKl()) {
                totals.policyStopped = true;
            } else {
                policyAdam.step(policyParameters, sum.policyGradient, settings.learningRate().at(round));
                totals.policyUpdates++;
            }
        }
    }

    private GradientWorker.Batch batch(int[] order, int from, int to, boolean policyLearns) {
        int size = to - from;
        double average = 0;
        double deviation = 1;
        if (settings.normalizeAdvantages()) {
            for (int i = from; i < to; i++) {
                average += steps.advantages[order[i]] / size;
            }
            double sum = 0;
            for (int i = from; i < to; i++) {
                double distance = steps.advantages[order[i]] - average;
                sum += distance * distance;
            }
            deviation = Math.sqrt(sum / (size - 1)) + 1e-8;
        }
        return new GradientWorker.Batch(size, average, deviation, policyLearns, settings.clipRange().at(round),
                settings.valueClipRange(), settings.entropyBonus().at(round));
    }

    /** Shortens a gradient that is too long, and returns how long it was. */
    private double clip(double[][] gradient) {
        double sum = 0;
        for (double[] row : gradient) {
            for (double number : row) {
                sum += number * number;
            }
        }
        double norm = Math.sqrt(sum);
        if (!Double.isFinite(norm)) {
            throw new IllegalStateException("learning failed in round " + round + ", because the numbers got too large. "
                    + "Try a lower learning rate, smaller rewards or normalised observations");
        }
        double limit = settings.maximumGradientNorm();
        if (limit > 0 && norm > limit) {
            for (double[] row : gradient) {
                for (int i = 0; i < row.length; i++) {
                    row[i] *= limit / norm;
                }
            }
        }
        return norm;
    }

    /** Collects what the report says. */
    private static final class Totals {
        boolean policyStopped;
        int policyUpdates;
        private int policyBatches;
        private int valueBatches;
        private double policyLoss;
        private double valueLoss;
        private double entropy;
        private double clipped;
        private double policyNorm;
        private double valueNorm;
        /** Only of the last epoch in which the policy learned. */
        private double kl;
        private int klBatches;

        void startEpoch() {
            if (!policyStopped) {
                kl = 0;
                klBatches = 0;
            }
        }

        void addPolicy(GradientWorker sum, double norm) {
            policyBatches++;
            policyLoss += sum.policyLoss;
            entropy += sum.entropy;
            clipped += sum.clipped;
            policyNorm += norm;
            klBatches++;
            kl += sum.kl;
        }

        void addValue(double loss, double norm) {
            valueBatches++;
            valueLoss += loss;
            valueNorm += norm;
        }

        LearningReport report(int round, long totalSteps, double explainedVariance) {
            return new LearningReport(round, totalSteps, policyLoss / policyBatches, valueLoss / valueBatches,
                    entropy / policyBatches, kl / klBatches, clipped / policyBatches, explainedVariance,
                    policyNorm / policyBatches, valueNorm / valueBatches, policyUpdates);
        }
    }

    /**
     * Forgets the steps since the last {@link #learn}, and starts the round again. Do this if the games can't go on where
     * they stopped, for example after loading a run without its games; otherwise the first step of a new game would count as
     * what followed from the last one of the old game. {@link #totalSteps} still counts the steps.
     */
    public void discard() {
        checkUsable();
        taken = 0;
        waitingForRewards = false;
        Arrays.fill(runningReturns, 0);
    }

    /** {@return what has been learned so far, as a copy that doesn't change any more} */
    public Policy policy() {
        checkUsable();
        return copy(policy, logDeviations, observationStatistics, settings.actions());
    }

    /**
     * Saves everything needed to go on exactly as if nothing had happened, with the steps of the round so far. Your games
     * are not part of it. If you can't save them, the best moment is right after {@link #learn}, with new games in all worlds
     * whether you go on or load: cut them all off in the last step of the round.
     *
     * @return a JSON document
     * @throws IllegalStateException if {@link #reward} has to come first
     */
    public String toJson() {
        checkUsable();
        if (waitingForRewards) {
            throw new IllegalStateException("reward must be called before saving");
        }
        return SaveWriter.document(FORMAT, VERSION, out -> {
            out.object("settings", settings::write);
            out.integer("round", round);
            out.longText("totalSteps", totalSteps);
            out.longTexts("random", random.state());
            out.document("policy", policy().toJson());
            out.document("policyAdam", policyAdam.toJson());
            out.document("value", value.toJson());
            out.document("valueAdam", valueAdam.toJson());
            if (returnStatistics != null) {
                out.object("returns", returnStatistics::write);
                out.numbers("runningReturns", runningReturns);
            }
            out.integer("taken", taken);
            if (taken > 0) {
                out.object("steps", to -> steps.write(to, taken));
            }
        });
    }

    /**
     * Loads what {@link #toJson} saved.
     *
     * @param json the document
     * @return the learner
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws lu.unreal.omnius.save.SaveFormatException if the document is invalid
     */
    public static Ppo fromJson(String json) {
        return SavedObject.read(json, FORMAT, VERSION, saved -> read(saved, PpoSettings.read(saved.object("settings"))));
    }

    /**
     * Loads what {@link #toJson} saved, and goes on with other settings.
     *
     * @param json the document
     * @param changed the new settings. The inputs, actions, worlds, networks, steps per round and which numbers are
     *        normalised must stay the same. {@link PpoSettings#initialDeviation} has no effect any more, and a
     *        {@link Schedule} still counts its rounds from the start of the run
     * @return the learner
     * @throws IllegalArgumentException if an argument is {@code null}, or the settings change something that must stay the
     *         same
     * @throws lu.unreal.omnius.save.SaveFormatException if the document is invalid
     */
    public static Ppo fromJson(String json, PpoSettings changed) {
        if (changed == null) {
            throw new IllegalArgumentException("changed must not be null");
        }
        PpoSettings before = SavedObject.read(json, FORMAT, VERSION,
                saved -> PpoSettings.read(saved.object("settings")));
        before.checkCanBecome(changed);
        return SavedObject.read(json, FORMAT, VERSION, saved -> read(saved, changed));
    }

    private static Ppo read(SavedObject saved, PpoSettings settings) {
        Policy policy = saved.document("policy", Policy::fromJson);
        String problem = mismatch(settings, policy);
        if (problem != null) {
            throw saved.invalid(problem);
        }
        Network value = saved.document("value", Network::fromJson);
        if (!value.shape().equals(settings.valueShape())) {
            throw saved.invalid("value has another network than the settings: " + value.shape());
        }
        Adam policyAdam = saved.document("policyAdam", Adam::fromJson);
        Adam valueAdam = saved.document("valueAdam", Adam::fromJson);
        if (!policyAdam.fits(withDeviations(policy.sharedNetwork(), policy.logDeviations()))
                || !valueAdam.fits(value.parameters())) {
            throw saved.invalid("policyAdam and valueAdam must have the sizes of their networks");
        }
        var ppo = new Ppo(settings, SeededRandom.fromState(saved.longTexts("random")), policy, value,
                policyAdam.withEpsilon(settings.adamEpsilon()), valueAdam.withEpsilon(settings.adamEpsilon()),
                settings.normalizeRewards() ? RunningStatistics.read(saved.object("returns"), 1) : null);
        ppo.round = saved.integer("round");
        ppo.totalSteps = saved.longText("totalSteps");
        ppo.taken = saved.integer("taken");
        if (ppo.round < 0 || ppo.totalSteps < 0 || ppo.taken < 0 || ppo.taken > settings.stepsPerRound()) {
            throw saved.invalid("round, totalSteps and taken must be at least 0, and taken at most "
                    + settings.stepsPerRound());
        }
        long fewest = ((long) ppo.round * settings.stepsPerRound() + ppo.taken) * settings.worlds();
        if (ppo.totalSteps < fewest || ppo.totalSteps > Long.MAX_VALUE / 2 || ppo.round == Integer.MAX_VALUE) {
            throw saved.invalid("totalSteps doesn't fit the " + ppo.round + " rounds: " + ppo.totalSteps);
        }
        if (settings.normalizeRewards()) {
            double[] returns = saved.numbers("runningReturns");
            if (returns.length != settings.worlds()) {
                throw saved.invalid("runningReturns must have " + settings.worlds() + " elements: " + returns.length);
            }
            System.arraycopy(returns, 0, ppo.runningReturns, 0, returns.length);
        }
        if (ppo.taken > 0) {
            ppo.steps.read(saved.object("steps"), ppo.taken);
        }
        return ppo;
    }
}
