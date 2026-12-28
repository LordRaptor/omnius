package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * Everything that shapes the genomes of one run: their inputs and outputs, how they mutate and how they are
 * compared. Settings never change. Create them with {@link #builder}.
 */
public final class Settings {
    private static final double DEFAULT_KEEP_LIMIT = 0.99;
    private static final double DEFAULT_WEIGHT_SHARE = 1;
    private static final double DEFAULT_NEW_WEIGHT_RANGE = 2;

    private final int inputs;
    private final int outputs;
    private final BrainKind brainKind;
    private final InitialConnections initialConnections;
    private final int randomInitialConnections;
    private final List<Activation> hiddenActivations;
    private final Activation outputActivation;
    private final double mutateWeightsProbability;
    private final double mutateWeightShare;
    private final double replaceWeightProbability;
    private final double addNodeProbability;
    private final double addConnectionProbability;
    private final double removeConnectionProbability;
    private final double changeActivationProbability;
    private final double changeKeepProbability;
    private final double keepLimit;
    private final double enableConnectionProbability;
    private final double weightNudge;
    private final double newWeightRange;
    private final double weightLimit;
    private final double keepDisabledProbability;
    private final double averageWeightsProbability;
    private final double excessCoefficient;
    private final double disjointCoefficient;
    private final double weightCoefficient;
    private final int smallGenomeSize;
    private final double compatibilityThreshold;

    private Settings(Builder builder) {
        inputs = builder.inputs;
        outputs = builder.outputs;
        brainKind = builder.brainKind;
        initialConnections = builder.initialConnections;
        randomInitialConnections = builder.randomInitialConnections;
        hiddenActivations = List.copyOf(builder.hiddenActivations);
        outputActivation = builder.outputActivation;
        mutateWeightsProbability = builder.mutateWeightsProbability;
        mutateWeightShare = builder.mutateWeightShare;
        replaceWeightProbability = builder.replaceWeightProbability;
        addNodeProbability = builder.addNodeProbability;
        addConnectionProbability = builder.addConnectionProbability;
        removeConnectionProbability = builder.removeConnectionProbability;
        changeActivationProbability = builder.changeActivationProbability;
        changeKeepProbability = builder.changeKeepProbability;
        keepLimit = builder.keepLimit;
        enableConnectionProbability = builder.enableConnectionProbability;
        weightNudge = builder.weightNudge;
        newWeightRange = builder.newWeightRange;
        weightLimit = builder.weightLimit;
        keepDisabledProbability = builder.keepDisabledProbability;
        averageWeightsProbability = builder.averageWeightsProbability;
        excessCoefficient = builder.excessCoefficient;
        disjointCoefficient = builder.disjointCoefficient;
        weightCoefficient = builder.weightCoefficient;
        smallGenomeSize = builder.smallGenomeSize;
        compatibilityThreshold = builder.compatibilityThreshold;
    }

    /**
     * Starts settings with their default values.
     *
     * @param inputs the number of inputs of every network, at least 1
     * @param outputs the number of outputs of every network, at least 1
     * @param kind how the networks run
     * @return a new builder; {@link Builder#build()} checks the values
     */
    public static Builder builder(int inputs, int outputs, BrainKind kind) {
        return new Builder(inputs, outputs, kind);
    }

    /** {@return a new builder that starts with the values of these settings} */
    public Builder toBuilder() {
        var builder = new Builder(inputs, outputs, brainKind);
        builder.initialConnections = initialConnections;
        builder.randomInitialConnections = randomInitialConnections;
        builder.hiddenActivations = hiddenActivations;
        builder.outputActivation = outputActivation;
        builder.mutateWeightsProbability = mutateWeightsProbability;
        builder.mutateWeightShare = mutateWeightShare;
        builder.replaceWeightProbability = replaceWeightProbability;
        builder.addNodeProbability = addNodeProbability;
        builder.addConnectionProbability = addConnectionProbability;
        builder.removeConnectionProbability = removeConnectionProbability;
        builder.changeActivationProbability = changeActivationProbability;
        builder.changeKeepProbability = changeKeepProbability;
        builder.keepLimit = keepLimit;
        builder.enableConnectionProbability = enableConnectionProbability;
        builder.weightNudge = weightNudge;
        builder.newWeightRange = newWeightRange;
        builder.weightLimit = weightLimit;
        builder.keepDisabledProbability = keepDisabledProbability;
        builder.averageWeightsProbability = averageWeightsProbability;
        builder.excessCoefficient = excessCoefficient;
        builder.disjointCoefficient = disjointCoefficient;
        builder.weightCoefficient = weightCoefficient;
        builder.smallGenomeSize = smallGenomeSize;
        builder.compatibilityThreshold = compatibilityThreshold;
        return builder;
    }

    /** Reads what {@link #write} wrote. */
    static Settings read(SavedObject saved) {
        SavedObject kind = saved.object("brainKind");
        return builder(saved.integer("inputs"), saved.integer("outputs"),
                new BrainKind(kind.flag("memory"), kind.integer("stepsPerTick")))
                .initialConnections(saved.constant("initialConnections", InitialConnections.class))
                // Version 1 knew no such setting.
                .randomInitialConnections(saved.version() >= 2
                        ? saved.integer("randomInitialConnections") : 0)
                .hiddenActivations(saved.constants("hiddenActivations", Activation.class))
                .outputActivation(saved.constant("outputActivation", Activation.class))
                .mutateWeightsProbability(saved.number("mutateWeightsProbability"))
                // Versions 1 to 3 knew no such settings.
                .mutateWeightShare(saved.version() >= 4 ? saved.number("mutateWeightShare") : DEFAULT_WEIGHT_SHARE)
                .newWeightRange(saved.version() >= 4 ? saved.number("newWeightRange") : DEFAULT_NEW_WEIGHT_RANGE)
                .replaceWeightProbability(saved.number("replaceWeightProbability"))
                .addNodeProbability(saved.number("addNodeProbability"))
                .addConnectionProbability(saved.number("addConnectionProbability"))
                .removeConnectionProbability(saved.number("removeConnectionProbability"))
                .changeActivationProbability(saved.number("changeActivationProbability"))
                // Versions 1 and 2 knew no such settings.
                .changeKeepProbability(saved.version() >= 3 ? saved.number("changeKeepProbability") : 0)
                .keepLimit(saved.version() >= 3 ? saved.number("keepLimit") : DEFAULT_KEEP_LIMIT)
                .enableConnectionProbability(saved.number("enableConnectionProbability"))
                .weightNudge(saved.number("weightNudge"))
                .weightLimit(saved.number("weightLimit"))
                .keepDisabledProbability(saved.number("keepDisabledProbability"))
                // Versions 1 to 4 knew no such setting.
                .averageWeightsProbability(saved.version() >= 5 ? saved.number("averageWeightsProbability") : 0)
                .excessCoefficient(saved.number("excessCoefficient"))
                .disjointCoefficient(saved.number("disjointCoefficient"))
                .weightCoefficient(saved.number("weightCoefficient"))
                .smallGenomeSize(saved.integer("smallGenomeSize"))
                .compatibilityThreshold(saved.number("compatibilityThreshold"))
                .build();
    }

    /** {@return the oldest version of the Neat format that has all the settings in use} */
    int formatVersion() {
        if (averageWeightsProbability != 0) {
            return 5;
        }
        if (mutateWeightShare != DEFAULT_WEIGHT_SHARE || newWeightRange != DEFAULT_NEW_WEIGHT_RANGE) {
            return 4;
        }
        if (changeKeepProbability != 0 || keepLimit != DEFAULT_KEEP_LIMIT) {
            return 3;
        }
        return randomInitialConnections == 0 ? 1 : 2;
    }

    /** Writes the settings as in the given version of the Neat format, at least {@link #formatVersion()}. */
    void write(SaveWriter out, int version) {
        out.integer("inputs", inputs);
        out.integer("outputs", outputs);
        out.object("brainKind", kind -> {
            kind.flag("memory", brainKind.memory());
            kind.integer("stepsPerTick", brainKind.stepsPerTick());
        });
        out.constant("initialConnections", initialConnections);
        if (version >= 2) {
            out.integer("randomInitialConnections", randomInitialConnections);
        }
        out.constants("hiddenActivations", hiddenActivations);
        out.constant("outputActivation", outputActivation);
        out.number("mutateWeightsProbability", mutateWeightsProbability);
        if (version >= 4) {
            out.number("mutateWeightShare", mutateWeightShare);
            out.number("newWeightRange", newWeightRange);
        }
        out.number("replaceWeightProbability", replaceWeightProbability);
        out.number("addNodeProbability", addNodeProbability);
        out.number("addConnectionProbability", addConnectionProbability);
        out.number("removeConnectionProbability", removeConnectionProbability);
        out.number("changeActivationProbability", changeActivationProbability);
        if (version >= 3) {
            out.number("changeKeepProbability", changeKeepProbability);
            out.number("keepLimit", keepLimit);
        }
        out.number("enableConnectionProbability", enableConnectionProbability);
        out.number("weightNudge", weightNudge);
        out.number("weightLimit", weightLimit);
        out.number("keepDisabledProbability", keepDisabledProbability);
        if (version >= 5) {
            out.number("averageWeightsProbability", averageWeightsProbability);
        }
        out.number("excessCoefficient", excessCoefficient);
        out.number("disjointCoefficient", disjointCoefficient);
        out.number("weightCoefficient", weightCoefficient);
        out.integer("smallGenomeSize", smallGenomeSize);
        out.number("compatibilityThreshold", compatibilityThreshold);
    }

    /** {@return the number of inputs} */
    public int inputs() {
        return inputs;
    }

    /** {@return the number of outputs} */
    public int outputs() {
        return outputs;
    }

    /** {@return how the networks run} */
    public BrainKind brainKind() {
        return brainKind;
    }

    /** {@return which connections a new genome starts with} */
    public InitialConnections initialConnections() {
        return initialConnections;
    }

    /** {@return how many random connections a new genome starts with} */
    public int randomInitialConnections() {
        return randomInitialConnections;
    }

    /** {@return the functions of new hidden nodes, at least one} */
    public List<Activation> hiddenActivations() {
        return hiddenActivations;
    }

    /** {@return the function of the output nodes} */
    public Activation outputActivation() {
        return outputActivation;
    }

    /** {@return the probability that a mutation changes the weights} */
    public double mutateWeightsProbability() {
        return mutateWeightsProbability;
    }

    /** {@return the probability, for each weight, of changing when a mutation changes the weights} */
    public double mutateWeightShare() {
        return mutateWeightShare;
    }

    /** {@return the probability, for each weight that changes, of a new value instead of a nudge} */
    public double replaceWeightProbability() {
        return replaceWeightProbability;
    }

    /** {@return the probability of a new hidden node} */
    public double addNodeProbability() {
        return addNodeProbability;
    }

    /** {@return the probability of a new connection} */
    public double addConnectionProbability() {
        return addConnectionProbability;
    }

    /** {@return the probability of removing a connection} */
    public double removeConnectionProbability() {
        return removeConnectionProbability;
    }

    /** {@return the probability of changing the function of a hidden node} */
    public double changeActivationProbability() {
        return changeActivationProbability;
    }

    /** {@return the probability of changing how slowly a node forgets} */
    public double changeKeepProbability() {
        return changeKeepProbability;
    }

    /** {@return the highest {@code keep} that a mutation gives, at least 0 and less than 1} */
    public double keepLimit() {
        return keepLimit;
    }

    /** {@return the probability of enabling a disabled connection} */
    public double enableConnectionProbability() {
        return enableConnectionProbability;
    }

    /** {@return the standard deviation of a nudge, not negative} */
    public double weightNudge() {
        return weightNudge;
    }

    /** {@return the largest distance of a new weight from 0, more than 0; the weight limit counts if it is smaller} */
    public double newWeightRange() {
        return newWeightRange;
    }

    /** {@return the largest distance of a weight from 0, more than 0} */
    public double weightLimit() {
        return weightLimit;
    }

    /** {@return the weight of excess genes in the distance} */
    public double excessCoefficient() {
        return excessCoefficient;
    }

    /** {@return the weight of disjoint genes in the distance} */
    public double disjointCoefficient() {
        return disjointCoefficient;
    }

    /** {@return the weight of weight differences in the distance} */
    public double weightCoefficient() {
        return weightCoefficient;
    }

    /** {@return the number of connections below which a genome counts as small} */
    public int smallGenomeSize() {
        return smallGenomeSize;
    }

    /** {@return the distance below which two genomes are compatible} */
    public double compatibilityThreshold() {
        return compatibilityThreshold;
    }

    /** {@return the probability that a gene disabled in a parent stays disabled in the child} */
    public double keepDisabledProbability() {
        return keepDisabledProbability;
    }

    /** {@return the probability that a child gets the mean of its parents' weights} */
    public double averageWeightsProbability() {
        return averageWeightsProbability;
    }

    /** Collects the values of new {@link Settings}. Every setting has a default. */
    public static final class Builder {
        private final int inputs;
        private final int outputs;
        private final BrainKind brainKind;

        // The default values.
        private InitialConnections initialConnections = InitialConnections.ALL;
        private int randomInitialConnections = 0;
        private List<Activation> hiddenActivations = List.of(Activation.STEEP_SIGMOID);
        private Activation outputActivation = Activation.STEEP_SIGMOID;
        private double mutateWeightsProbability = 0.8;
        private double mutateWeightShare = DEFAULT_WEIGHT_SHARE;
        private double replaceWeightProbability = 0.1;
        private double addNodeProbability = 0.03;
        private double addConnectionProbability = 0.05;
        private double removeConnectionProbability = 0;
        private double changeActivationProbability = 0;
        private double changeKeepProbability = 0;
        private double keepLimit = DEFAULT_KEEP_LIMIT;
        private double enableConnectionProbability = 0.01;
        private double weightNudge = 1.5;
        private double newWeightRange = DEFAULT_NEW_WEIGHT_RANGE;
        private double weightLimit = 5;
        private double keepDisabledProbability = 0.75;
        private double averageWeightsProbability = 0;
        private double excessCoefficient = 1;
        private double disjointCoefficient = 1;
        private double weightCoefficient = 0.4;
        private int smallGenomeSize = 20;
        private double compatibilityThreshold = 3.0;

        private Builder(int inputs, int outputs, BrainKind brainKind) {
            this.inputs = inputs;
            this.outputs = outputs;
            this.brainKind = brainKind;
        }

        /**
         * Which connections a new genome starts with. The default is {@code ALL}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder initialConnections(InitialConnections value) {
            initialConnections = value;
            return this;
        }

        /**
         * How many random connections a new genome starts with. Each genome gets its own, each between another pair of
         * an input or the bias and an output, with a random weight. This needs {@link InitialConnections#NONE}.
         * There can be at most as many as {@link InitialConnections#ALL} gives. The
         * default is 0.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder randomInitialConnections(int value) {
            randomInitialConnections = value;
            return this;
        }

        /**
         * The functions of new hidden nodes, of which each picks one at random; one listed twice is picked twice as
         * often. The default is {@code STEEP_SIGMOID} only.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder hiddenActivations(List<Activation> value) {
            hiddenActivations = value == null ? null : new ArrayList<>(value);
            return this;
        }

        /**
         * The function of the output nodes. The default is {@code STEEP_SIGMOID}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder outputActivation(Activation value) {
            outputActivation = value;
            return this;
        }

        /**
         * The probability that a mutation changes the weights, as many of them as {@link #mutateWeightShare} says. The
         * default is 0.8.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder mutateWeightsProbability(double value) {
            mutateWeightsProbability = value;
            return this;
        }

        /**
         * When the weights change, the share of them that does: the probability of each one to change, independently of the
         * others. The default is 1, so all do.
         *
         * <p>With less, a mutation moves a large network less far, so good ones can be improved in smaller steps. In a small
         * network, it can then happen that no weight changes at all.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder mutateWeightShare(double value) {
            mutateWeightShare = value;
            return this;
        }

        /**
         * When a weight changes, the probability that it gets a new random value; otherwise it is nudged.
         * The default is 0.1.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder replaceWeightProbability(double value) {
            replaceWeightProbability = value;
            return this;
        }

        /**
         * The probability that a mutation splits a connection with a new hidden node. The default is 0.03.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder addNodeProbability(double value) {
            addNodeProbability = value;
            return this;
        }

        /**
         * The probability that a mutation adds a connection. The default is 0.05.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder addConnectionProbability(double value) {
            addConnectionProbability = value;
            return this;
        }

        /**
         * The probability that a mutation removes a connection. The default is 0.
         *
         * <p>Without removals, genomes only grow. Set this in a simulation that makes large brains costly, as
         * brains can't become smaller otherwise.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder removeConnectionProbability(double value) {
            removeConnectionProbability = value;
            return this;
        }

        /**
         * The probability that a mutation gives a hidden node one of the {@link #hiddenActivations()}, possibly
         * the one it has. The default is 0.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder changeActivationProbability(double value) {
            changeActivationProbability = value;
            return this;
        }

        /**
         * The probability that a mutation changes the {@linkplain NodeGene#keep() keep} of a hidden or output node, which
         * says how slowly the node forgets. More than 0 needs a brain kind with memory. The default is 0.
         *
         * <p>New genomes and new nodes forget at once. Set this if your networks have to count or add up what they
         * notice at different moments. Of the values 0.03, 0.1 and 0.3, 0.3 worked best in such tasks.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder changeKeepProbability(double value) {
            changeKeepProbability = value;
            return this;
        }

        /**
         * The highest {@linkplain NodeGene#keep() keep} that a mutation gives a node, at least 0 and less than 1. A
         * genome may come with a higher one, which stays until a mutation changes it. The default is 0.99, with which a
         * value has halved after about 69 steps.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder keepLimit(double value) {
            keepLimit = value;
            return this;
        }

        /**
         * The probability that a mutation enables a disabled connection. The default is 0.01.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder enableConnectionProbability(double value) {
            enableConnectionProbability = value;
            return this;
        }

        /**
         * How far a nudge moves a weight: the standard deviation of the normally distributed change. The default is
         * 1.5.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder weightNudge(double value) {
            weightNudge = value;
            return this;
        }

        /**
         * The largest distance of a new weight from 0. New weights are spread evenly between minus and plus this, or the
         * {@linkplain #weightLimit weight limit} if that is smaller. This is about the weights of new genomes, of added
         * connections, and those that a mutation {@linkplain #replaceWeightProbability replaces}. The default is 2.
         *
         * <p>If you raise the weight limit, new weights only use the added room if you raise this, too.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder newWeightRange(double value) {
            newWeightRange = value;
            return this;
        }

        /**
         * The largest distance of a weight from 0. The default is 5.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder weightLimit(double value) {
            weightLimit = value;
            return this;
        }

        /**
         * How much the genes beyond the other genome's highest number add to the
         * {@linkplain Neat#distance distance}. The default is 1.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder excessCoefficient(double value) {
            excessCoefficient = value;
            return this;
        }

        /**
         * How much the other genes that only one genome has add to the {@linkplain Neat#distance distance}. The
         * default is 1.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder disjointCoefficient(double value) {
            disjointCoefficient = value;
            return this;
        }

        /**
         * How much the average weight difference of matching genes adds to the
         * {@linkplain Neat#distance distance}. The default is 0.4.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder weightCoefficient(double value) {
            weightCoefficient = value;
            return this;
        }

        /**
         * If both genomes have fewer connections than this, the {@linkplain Neat#distance distance} counts excess
         * and disjoint genes as they are instead of dividing by the size. The default is 20.
         *
         * <p>So distances suddenly get much smaller when genomes grow to this size, and many species can become one.
         * With 0, the distance always divides. That is better for genomes that start small and grow past this size,
         * and needs a smaller {@linkplain #compatibilityThreshold threshold}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder smallGenomeSize(int value) {
            smallGenomeSize = value;
            return this;
        }

        /**
         * Genomes whose {@linkplain Neat#distance distance} is below this are
         * {@linkplain Neat#compatible compatible}. The default is 3.0.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder compatibilityThreshold(double value) {
            compatibilityThreshold = value;
            return this;
        }

        /**
         * The probability that a child has a connection disabled if it is disabled in either parent; otherwise it is
         * enabled. The default is 0.75. This has nothing to do with the {@linkplain NodeGene#keep() keep} of nodes.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder keepDisabledProbability(double value) {
            keepDisabledProbability = value;
            return this;
        }

        /**
         * The probability that a child of two parents gets, for every connection that both have, the mean of the two
         * weights. Otherwise it gets each of these weights from either parent at random. The default is 0.
         *
         * <p>Means lie between the parents, so they make a population more alike. That can help with fine-tuning, but
         * costs variety. The other genes, and the {@linkplain NodeGene#keep() keep} of nodes, are inherited as usual.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder averageWeightsProbability(double value) {
            averageWeightsProbability = value;
            return this;
        }

        /**
         * Creates the settings. Later changes to this builder don't affect them.
         *
         * @return the settings
         * @throws IllegalArgumentException if a value is not allowed
         */
        public Settings build() {
            check(inputs >= 1, "inputs must be at least 1", inputs);
            check(outputs >= 1, "outputs must be at least 1", outputs);
            // The node ids of the inputs, the bias and the outputs must fit into an int.
            check((long) inputs + outputs < Integer.MAX_VALUE, "inputs plus outputs is too large",
                    (long) inputs + outputs);
            check(brainKind != null, "brain kind must not be null", null);
            check(initialConnections != null, "initialConnections must not be null", null);
            check(randomInitialConnections >= 0, "randomInitialConnections must be at least 0",
                    randomInitialConnections);
            check(randomInitialConnections == 0 || initialConnections == InitialConnections.NONE,
                    "randomInitialConnections needs initialConnections NONE, because ALL leaves none to add",
                    randomInitialConnections);
            long possible = (inputs + 1L) * outputs;
            check(randomInitialConnections <= possible, "randomInitialConnections must be at most " + possible
                    + ", the connections from the inputs and the bias to the outputs", randomInitialConnections);
            check(hiddenActivations != null && !hiddenActivations.isEmpty()
                    && hiddenActivations.stream().allMatch(activation -> activation != null),
                    "hiddenActivations must list at least one function and no null", hiddenActivations);
            check(outputActivation != null, "outputActivation must not be null", null);
            checkProbability(mutateWeightsProbability, "mutateWeightsProbability");
            checkProbability(mutateWeightShare, "mutateWeightShare");
            checkProbability(replaceWeightProbability, "replaceWeightProbability");
            checkProbability(addNodeProbability, "addNodeProbability");
            checkProbability(addConnectionProbability, "addConnectionProbability");
            checkProbability(removeConnectionProbability, "removeConnectionProbability");
            checkProbability(changeActivationProbability, "changeActivationProbability");
            checkProbability(changeKeepProbability, "changeKeepProbability");
            check(changeKeepProbability == 0 || brainKind.memory(),
                    "changeKeepProbability needs a brain kind with memory", changeKeepProbability);
            check(keepLimit >= 0 && keepLimit < 1, "keepLimit must be at least 0 and less than 1", keepLimit);
            checkProbability(enableConnectionProbability, "enableConnectionProbability");
            checkNotNegative(weightNudge, "weightNudge");
            check(newWeightRange > 0 && Double.isFinite(newWeightRange), "newWeightRange must be more than 0 and finite",
                    newWeightRange);
            check(weightLimit > 0 && Double.isFinite(weightLimit), "weightLimit must be more than 0 and finite",
                    weightLimit);
            checkNotNegative(excessCoefficient, "excessCoefficient");
            checkNotNegative(disjointCoefficient, "disjointCoefficient");
            checkNotNegative(weightCoefficient, "weightCoefficient");
            check(smallGenomeSize >= 0, "smallGenomeSize must be at least 0", smallGenomeSize);
            check(compatibilityThreshold > 0 && Double.isFinite(compatibilityThreshold),
                    "compatibilityThreshold must be more than 0 and finite", compatibilityThreshold);
            checkProbability(keepDisabledProbability, "keepDisabledProbability");
            checkProbability(averageWeightsProbability, "averageWeightsProbability");
            return new Settings(this);
        }

        private static void checkNotNegative(double value, String name) {
            check(value >= 0 && Double.isFinite(value), name + " must be at least 0 and finite", value);
        }

        private static void checkProbability(double value, String name) {
            check(value >= 0 && value <= 1, name + " must be within 0 to 1", value);
        }

        private static void check(boolean valid, String rule, Object value) {
            if (!valid) {
                throw new IllegalArgumentException(rule + ": " + value);
            }
        }
    }
}
