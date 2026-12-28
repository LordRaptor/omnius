package lu.unreal.omnius.ppo;

import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.network.HiddenActivation;
import lu.unreal.omnius.network.NetworkShape;

/**
 * What a {@link Ppo} learns to do, and how. Settings never change. Create them with {@link #builder}.
 */
public final class PpoSettings {
    private final int inputs;
    private final ActionSpace actions;
    private final int worlds;
    private final List<Integer> policyLayers;
    private final List<Integer> valueLayers;
    private final HiddenActivation activation;
    private final double initialDeviation;
    private final int stepsPerRound;
    private final int epochs;
    private final int minibatches;
    private final Schedule learningRate;
    private final Schedule valueLearningRate;
    private final double adamEpsilon;
    private final double discount;
    private final double advantageDecay;
    private final boolean normalizeAdvantages;
    private final Schedule clipRange;
    private final double valueClipRange;
    private final Schedule entropyBonus;
    private final double maximumGradientNorm;
    private final double targetKl;
    private final boolean normalizeObservations;
    private final boolean normalizeRewards;
    private final boolean parallel;

    private PpoSettings(Builder builder) {
        inputs = builder.inputs;
        actions = builder.actions;
        worlds = builder.worlds;
        policyLayers = List.copyOf(builder.policyLayers);
        valueLayers = List.copyOf(builder.valueLayers);
        activation = builder.activation;
        initialDeviation = builder.initialDeviation;
        stepsPerRound = builder.stepsPerRound;
        epochs = builder.epochs;
        minibatches = builder.minibatches;
        learningRate = builder.learningRate;
        valueLearningRate = builder.valueLearningRate == null ? builder.learningRate : builder.valueLearningRate;
        adamEpsilon = builder.adamEpsilon;
        discount = builder.discount;
        advantageDecay = builder.advantageDecay;
        normalizeAdvantages = builder.normalizeAdvantages;
        clipRange = builder.clipRange;
        valueClipRange = builder.valueClipRange;
        entropyBonus = builder.entropyBonus;
        maximumGradientNorm = builder.maximumGradientNorm;
        targetKl = builder.targetKl;
        normalizeObservations = builder.normalizeObservations;
        normalizeRewards = builder.normalizeRewards;
        parallel = builder.parallel;
    }

    /**
     * Starts settings with their default values.
     *
     * @param inputs how many numbers an observation has, at least 1. Networks learn best if they are about -1 to 1
     * @param actions what is decided in every step
     * @param worlds how many games are played side by side, at least 1; each has one player that learns. More of them
     *        give more varied steps to learn from
     * @return a new builder; {@link Builder#build()} checks the values
     */
    public static Builder builder(int inputs, ActionSpace actions, int worlds) {
        return new Builder(inputs, actions, worlds);
    }

    /** Reads what {@link #write} wrote. */
    static PpoSettings read(SavedObject saved) {
        return builder(saved.integer("inputs"), readActions(saved), saved.integer("worlds"))
                .policyLayers(Arrays.stream(saved.integers("policyLayers")).boxed().toList())
                .valueLayers(Arrays.stream(saved.integers("valueLayers")).boxed().toList())
                .activation(saved.constant("activation", HiddenActivation.class))
                .initialDeviation(saved.number("initialDeviation"))
                .stepsPerRound(saved.integer("stepsPerRound"))
                .epochs(saved.integer("epochs"))
                .minibatches(saved.integer("minibatches"))
                .learningRate(Schedule.read(saved.object("learningRate")))
                .valueLearningRate(Schedule.read(saved.object("valueLearningRate")))
                .adamEpsilon(saved.number("adamEpsilon"))
                .discount(saved.number("discount"))
                .advantageDecay(saved.number("advantageDecay"))
                .normalizeAdvantages(saved.flag("normalizeAdvantages"))
                .clipRange(Schedule.read(saved.object("clipRange")))
                .valueClipRange(saved.number("valueClipRange"))
                .entropyBonus(Schedule.read(saved.object("entropyBonus")))
                .maximumGradientNorm(saved.number("maximumGradientNorm"))
                .targetKl(saved.number("targetKl"))
                .normalizeObservations(saved.flag("normalizeObservations"))
                .normalizeRewards(saved.flag("normalizeRewards"))
                .parallel(saved.flag("parallel"))
                .build();
    }

    void write(SaveWriter out) {
        out.integer("inputs", inputs);
        writeActions(out, actions);
        out.integer("worlds", worlds);
        out.integers("policyLayers", policyLayers.stream().mapToInt(size -> size).toArray());
        out.integers("valueLayers", valueLayers.stream().mapToInt(size -> size).toArray());
        out.constant("activation", activation);
        out.number("initialDeviation", initialDeviation);
        out.integer("stepsPerRound", stepsPerRound);
        out.integer("epochs", epochs);
        out.integer("minibatches", minibatches);
        out.object("learningRate", learningRate::write);
        out.object("valueLearningRate", valueLearningRate::write);
        out.number("adamEpsilon", adamEpsilon);
        out.number("discount", discount);
        out.number("advantageDecay", advantageDecay);
        out.flag("normalizeAdvantages", normalizeAdvantages);
        out.object("clipRange", clipRange::write);
        out.number("valueClipRange", valueClipRange);
        out.object("entropyBonus", entropyBonus::write);
        out.number("maximumGradientNorm", maximumGradientNorm);
        out.number("targetKl", targetKl);
        out.flag("normalizeObservations", normalizeObservations);
        out.flag("normalizeRewards", normalizeRewards);
        out.flag("parallel", parallel);
    }

    static ActionSpace readActions(SavedObject saved) {
        return ActionSpace.mixed(saved.integers("options"), saved.integer("continuousValues"));
    }

    static void writeActions(SaveWriter out, ActionSpace actions) {
        out.integers("options", actions.options().stream().mapToInt(count -> count).toArray());
        out.integer("continuousValues", actions.continuousValues());
    }

    /**
     * Rejects settings that can't take the place of these in a run that has begun.
     *
     * @throws IllegalArgumentException if something differs that must stay the same
     */
    void checkCanBecome(PpoSettings other) {
        same(inputs, other.inputs, "inputs");
        same(actions, other.actions, "actions");
        same(worlds, other.worlds, "worlds");
        same(policyLayers, other.policyLayers, "policyLayers");
        same(valueLayers, other.valueLayers, "valueLayers");
        same(activation, other.activation, "activation");
        same(stepsPerRound, other.stepsPerRound, "stepsPerRound");
        same(normalizeObservations, other.normalizeObservations, "normalizeObservations");
        same(normalizeRewards, other.normalizeRewards, "normalizeRewards");
    }

    private static void same(Object saved, Object changed, String name) {
        if (!saved.equals(changed)) {
            throw new IllegalArgumentException(name + " can't change during a run: it is " + saved + ", not " + changed);
        }
    }

    NetworkShape policyShape() {
        return new NetworkShape(inputs, policyLayers, actions.outputs(), activation);
    }

    NetworkShape valueShape() {
        return new NetworkShape(inputs, valueLayers, 1, activation);
    }

    /** {@return how many numbers an observation has} */
    public int inputs() {
        return inputs;
    }

    /** {@return what is decided in every step} */
    public ActionSpace actions() {
        return actions;
    }

    /** {@return how many games are played side by side} */
    public int worlds() {
        return worlds;
    }

    /** {@return the number of nodes in each hidden layer of the policy network} */
    public List<Integer> policyLayers() {
        return policyLayers;
    }

    /** {@return the number of nodes in each hidden layer of the value network} */
    public List<Integer> valueLayers() {
        return valueLayers;
    }

    /** {@return what the hidden nodes of both networks do} */
    public HiddenActivation activation() {
        return activation;
    }

    /** {@return the standard deviation that continuous values start with} */
    public double initialDeviation() {
        return initialDeviation;
    }

    /** {@return how many steps every world takes before a round of learning} */
    public int stepsPerRound() {
        return stepsPerRound;
    }

    /** {@return how many times each step is learned from} */
    public int epochs() {
        return epochs;
    }

    /** {@return in how many parts the steps of a round are learned from} */
    public int minibatches() {
        return minibatches;
    }

    /** {@return how fast the policy learns} */
    public Schedule learningRate() {
        return learningRate;
    }

    /** {@return how fast the value network learns} */
    public Schedule valueLearningRate() {
        return valueLearningRate;
    }

    /** {@return the epsilon of the Adam optimisers} */
    public double adamEpsilon() {
        return adamEpsilon;
    }

    /** {@return how much a reward counts one step later} */
    public double discount() {
        return discount;
    }

    /** {@return how far the advantage of an action looks ahead; the lambda of GAE} */
    public double advantageDecay() {
        return advantageDecay;
    }

    /** {@return whether advantages are normalised in each minibatch} */
    public boolean normalizeAdvantages() {
        return normalizeAdvantages;
    }

    /** {@return how far the probability of an action may move in a round} */
    public Schedule clipRange() {
        return clipRange;
    }

    /** {@return how far an estimate of the value network may move in a round, or 0 for no limit} */
    public double valueClipRange() {
        return valueClipRange;
    }

    /** {@return how much being undecided is worth} */
    public Schedule entropyBonus() {
        return entropyBonus;
    }

    /** {@return the length to which longer gradients are cut, or 0 for no limit} */
    public double maximumGradientNorm() {
        return maximumGradientNorm;
    }

    /** {@return how far the policy may move in a round before it stops learning, or 0 for no limit} */
    public double targetKl() {
        return targetKl;
    }

    /** {@return whether observations are normalised} */
    public boolean normalizeObservations() {
        return normalizeObservations;
    }

    /** {@return whether rewards are normalised} */
    public boolean normalizeRewards() {
        return normalizeRewards;
    }

    /** {@return whether several threads compute} */
    public boolean parallel() {
        return parallel;
    }

    /** Collects the values of new {@link PpoSettings}. */
    public static final class Builder {
        private static final int MOST_STEPS = 100_000_000;

        private final int inputs;
        private final ActionSpace actions;
        private final int worlds;
        // The default values.
        private List<Integer> policyLayers = List.of(64, 64);
        private List<Integer> valueLayers = List.of(64, 64);
        private HiddenActivation activation = HiddenActivation.TANH;
        private double initialDeviation = 1;
        private int stepsPerRound = 128;
        private int epochs = 4;
        private int minibatches = 4;
        private Schedule learningRate = Schedule.constant(3e-4);
        private Schedule valueLearningRate;
        private double adamEpsilon = 1e-5;
        private double discount = 0.99;
        private double advantageDecay = 0.95;
        private boolean normalizeAdvantages = true;
        private Schedule clipRange = Schedule.constant(0.2);
        private double valueClipRange = 0;
        private Schedule entropyBonus = Schedule.constant(0.01);
        private double maximumGradientNorm = 0.5;
        private double targetKl = 0;
        private boolean normalizeObservations = false;
        private boolean normalizeRewards = true;
        private boolean parallel = true;

        private Builder(int inputs, ActionSpace actions, int worlds) {
            this.inputs = inputs;
            this.actions = actions;
            this.worlds = worlds;
        }

        /**
         * The number of nodes in each hidden layer of the policy network. The default is two layers of 64.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder policyLayers(List<Integer> value) {
            policyLayers = value;
            return this;
        }

        /**
         * The number of nodes in each hidden layer of the value network, which only helps to learn and isn't part of the policy. The
         * default is two layers of 64.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder valueLayers(List<Integer> value) {
            valueLayers = value;
            return this;
        }

        /**
         * What the hidden nodes of both networks do. The default is {@link HiddenActivation#TANH}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder activation(HiddenActivation value) {
            activation = value;
            return this;
        }

        /**
         * The standard deviation that continuous values start with: how far around its best guess the policy tries things. It
         * changes with learning. The default is 1.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder initialDeviation(double value) {
            initialDeviation = value;
            return this;
        }

        /**
         * How many steps every world takes before a round of learning. Games may go on over several rounds. With few worlds, take
         * more steps: usual are 2,000 to 20,000 of all worlds together. The default is 128.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder stepsPerRound(int value) {
            stepsPerRound = value;
            return this;
        }

        /**
         * How many times each step is learned from. The default is 4.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder epochs(int value) {
            epochs = value;
            return this;
        }

        /**
         * In how many parts the steps of a round are learned from, in each epoch; the networks change after every part. The
         * default is 4.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder minibatches(int value) {
            minibatches = value;
            return this;
        }

        /**
         * How fast the policy learns. Often it helps to let it fall to 0 over the whole training. The default is always 3e-4.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder learningRate(Schedule value) {
            learningRate = value;
            return this;
        }

        /**
         * How fast the value network learns. By default the same as {@link #learningRate}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder valueLearningRate(Schedule value) {
            valueLearningRate = value;
            return this;
        }

        /**
         * The epsilon of the Adam optimisers, which limits their steps where the gradient is tiny. The default is 1e-5.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder adamEpsilon(double value) {
            adamEpsilon = value;
            return this;
        }

        /**
         * How much a reward counts one step later, compared to now: at 0.99, one that is 100 steps away counts about a third. If
         * a decision lasts several ticks of your game, a step is a decision. The default is 0.99.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder discount(double value) {
            discount = value;
            return this;
        }

        /**
         * How far the advantage of an action looks at the rewards that really followed, instead of what the value network
         * estimates: 0 is one step, 1 the whole game. This is the lambda of GAE. The default is 0.95.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder advantageDecay(double value) {
            advantageDecay = value;
            return this;
        }

        /**
         * Whether advantages are shifted and scaled in each minibatch to an average of 0 and a deviation of 1. The default is
         * {@code true}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder normalizeAdvantages(boolean value) {
            normalizeAdvantages = value;
            return this;
        }

        /**
         * How far the probability of an action may move in a round before there is nothing more to gain: at 0.2, by about a fifth.
         * The default is always 0.2.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder clipRange(Schedule value) {
            clipRange = value;
            return this;
        }

        /**
         * How far an estimate of the value network may move in a round before there is nothing more to gain. It is
         * measured in rewards, normalised ones if those are on, and rarely helps. The default is 0, which turns it off.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder valueClipRange(double value) {
            valueClipRange = value;
            return this;
        }

        /**
         * How much being undecided is worth, so that the policy goes on trying things. For continuous values, 0 is usual. The
         * default is always 0.01.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder entropyBonus(Schedule value) {
            entropyBonus = value;
            return this;
        }

        /**
         * The length to which longer gradients are cut, for each of the two networks on its own. 0 turns this off. The default is
         * 0.5.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder maximumGradientNorm(double value) {
            maximumGradientNorm = value;
            return this;
        }

        /**
         * How far the policy may move in a round: once the approximate KL of a minibatch is above this, the policy learns nothing
         * more in the round, while the value network goes on. Usual are 0.01 to 0.05. The default is 0, which turns it off.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder targetKl(double value) {
            targetKl = value;
            return this;
        }

        /**
         * Whether each input is shifted and scaled to an average of 0 and a deviation of 1, measured over all observations so
         * far, and then limited to -10 to 10. Worth it if your inputs aren't all about -1 to 1. The numbers for it become part of
         * the policy. The default is {@code false}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder normalizeObservations(boolean value) {
            normalizeObservations = value;
            return this;
        }

        /**
         * Whether rewards are divided by the deviation of the discounted returns so far, and then limited to -10 to 10. Without
         * it, keep your rewards so small that they add up to at most about 10 within the time that {@link #discount} looks
         * ahead. Larger sums drive the hidden nodes of the value network to their limits, where it can't learn any more. The
         * default is {@code true}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder normalizeRewards(boolean value) {
            normalizeRewards = value;
            return this;
        }

        /**
         * Whether several threads compute, those of parallel streams. The results are the same either way, bit by bit. The
         * default is {@code true}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder parallel(boolean value) {
            parallel = value;
            return this;
        }

        /**
         * Creates the settings. Later changes to this builder don't affect them.
         *
         * @return the settings
         * @throws IllegalArgumentException if a value is not allowed
         */
        public PpoSettings build() {
            check(inputs >= 1, "inputs must be at least 1", inputs);
            check(actions != null, "actions must not be null", null);
            check(worlds >= 1, "worlds must be at least 1", worlds);
            checkLayers(policyLayers, "policyLayers");
            checkLayers(valueLayers, "valueLayers");
            check(activation != null, "activation must not be null", null);
            check(initialDeviation > 0 && initialDeviation < Double.POSITIVE_INFINITY,
                    "initialDeviation must be above 0", initialDeviation);
            check(stepsPerRound >= 1, "stepsPerRound must be at least 1", stepsPerRound);
            check((long) stepsPerRound * worlds <= MOST_STEPS, "a round must have at most " + MOST_STEPS
                    + " steps of all worlds together", (long) stepsPerRound * worlds);
            check(epochs >= 1, "epochs must be at least 1", epochs);
            check(minibatches >= 1, "minibatches must be at least 1", minibatches);
            // The deviation of a single advantage doesn't exist.
            check(stepsPerRound * worlds / 2 >= minibatches,
                    "a round must have at least 2 steps for each of the " + minibatches + " minibatches",
                    stepsPerRound * worlds);
            check(learningRate != null, "learningRate must not be null", null);
            check(adamEpsilon > 0 && adamEpsilon < Double.POSITIVE_INFINITY, "adamEpsilon must be above 0",
                    adamEpsilon);
            check(discount >= 0 && discount <= 1, "discount must be within 0 to 1", discount);
            check(advantageDecay >= 0 && advantageDecay <= 1, "advantageDecay must be within 0 to 1", advantageDecay);
            check(clipRange != null, "clipRange must not be null", null);
            check(clipRange.from() > 0 && clipRange.to() > 0, "clipRange must be above 0", clipRange);
            checkLimit(valueClipRange, "valueClipRange");
            check(entropyBonus != null, "entropyBonus must not be null", null);
            checkLimit(maximumGradientNorm, "maximumGradientNorm");
            checkLimit(targetKl, "targetKl");
            return new PpoSettings(this);
        }

        private static void checkLayers(List<Integer> layers, String name) {
            check(layers != null && layers.stream().allMatch(size -> size != null && size >= 1),
                    name + " must each have at least 1 node", layers);
        }

        private static void checkLimit(double value, String name) {
            check(value >= 0 && value < Double.POSITIVE_INFINITY, name + " must be at least 0", value);
        }

        private static void check(boolean valid, String rule, Object value) {
            if (!valid) {
                throw new IllegalArgumentException(rule + ": " + value);
            }
        }
    }
}
