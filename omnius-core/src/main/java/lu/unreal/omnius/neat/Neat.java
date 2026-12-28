package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * Creates the genomes of one run of NEAT. It numbers every new connection and hidden node, so that genomes which
 * made the same structural change share the number. Use one instance for all genomes that are to be compared or
 * bred with each other.
 *
 * <p>Any genome can run on its own, but mutating, breeding and comparing need genomes that match this instance:
 * the same numbers of inputs and outputs and brain kind as the settings, and for every connection and hidden node
 * the number that this instance gave that change. Other genomes are rejected, instead of silently mixing
 * unrelated genes. No genome is ever changed; new ones are created.
 *
 * <p>The same settings, seed and calls always give the same genomes.
 *
 * <p>New weights are spread evenly within the {@linkplain Settings#newWeightRange() range for new weights}, -2 to 2 by
 * default, or within the {@linkplain Settings#weightLimit() weight limit} if that is smaller.
 *
 * <p>Only one thread may use an instance at a time, with one exception: any number of threads may call
 * {@link #distance}, {@link #compatible}, {@link #settings} and {@link #seed} at the same time, as these change
 * nothing. No other method may run meanwhile, and the threads must see what earlier calls changed, as they do if they
 * are started, or given their work through an executor, after those calls.
 */
public final class Neat {
    private static final String FORMAT = "omnius-neat";
    /** The newest version. Settings that an older one can hold are saved in that, so that older libraries read them. */
    private static final int FORMAT_VERSION = 6;

    private final Settings settings;
    private final long seed;
    private final SeededRandom random;
    private final InnovationHistory history;
    private final Mutation mutation;
    private final Crossover crossover;
    private final Strategies strategies;

    private Neat(Settings settings, long seed, SeededRandom random, InnovationHistory history,
            Strategies strategies) {
        this.settings = settings;
        this.seed = seed;
        this.random = random;
        this.history = history;
        mutation = new Mutation(settings, history, random);
        crossover = new Crossover(settings, random);
        this.strategies = strategies;
    }

    /**
     * Starts a new run.
     *
     * @param settings the shape of the genomes and how they mutate
     * @param seed decides all random choices
     * @return the new instance
     * @throws IllegalArgumentException if the settings are {@code null}
     */
    public static Neat create(Settings settings, long seed) {
        return create(settings, seed, Strategies.standard());
    }

    /**
     * Starts a new run with mutation or crossover of your own.
     *
     * @param settings the shape of the genomes and how they mutate
     * @param seed decides all random choices
     * @param strategies how {@link #mutate}, {@link #crossover} and {@link #breed} work
     * @return the new instance
     * @throws IllegalArgumentException if the settings or strategies are {@code null}
     */
    public static Neat create(Settings settings, long seed, Strategies strategies) {
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        checkStrategies(strategies);
        return new Neat(settings, seed, new SeededRandom(seed), new InnovationHistory(firstHiddenId(settings)),
                strategies);
    }

    /**
     * Starts a new run with genomes whose {@link Neat} is lost, so that they can be mutated, bred and compared again. For
     * example, a saved champion can become the start of a new training. If you still have the {@link Neat}, use that instead:
     * only it knows all numbers.
     *
     * <p>The genomes must all be from the same earlier {@link Neat}. They are rejected if they contradict each other, but
     * don't rely on that to notice a mix: small genomes of different ones often fit together. That is usually harmless, but
     * the same number can then mean unrelated genes. Genomes of one {@link Neat} can contradict each other too, if it had
     * {@linkplain #forgetExcept forgotten} numbers of one before the other came about, or if the same saved one was loaded
     * twice and both went on. A single genome is always accepted if its shape is right.
     *
     * <p>Genomes of the earlier {@link Neat} that you don't list may not match the new one, so list all that you want to go
     * on with.
     *
     * <p>New changes get numbers above all those in the genomes. The random numbers start anew from the seed.
     *
     * @param settings the shape of the genomes, which must be that of the given ones, and how they mutate from now on
     * @param seed decides all random choices
     * @param genomes the genomes to go on with; if there are none, this is the same as {@link #create(Settings, long)}
     * @return the new instance, which doesn't keep the genomes
     * @throws IllegalArgumentException if an argument or a genome is {@code null}, a genome has another number of inputs or
     *         outputs or another brain kind than the settings, or the genomes contradict each other
     */
    public static Neat create(Settings settings, long seed, Collection<Genome> genomes) {
        return create(settings, seed, genomes, Strategies.standard());
    }

    /**
     * Starts a new run with genomes whose {@link Neat} is lost, as {@link #create(Settings, long, Collection)} does, and with
     * mutation or crossover of your own.
     *
     * @param settings the shape of the genomes, which must be that of the given ones, and how they mutate from now on
     * @param seed decides all random choices
     * @param genomes the genomes to go on with, all from the same earlier {@link Neat}
     * @param strategies how {@link #mutate}, {@link #crossover} and {@link #breed} work
     * @return the new instance, which doesn't keep the genomes
     * @throws IllegalArgumentException if an argument or a genome is {@code null}, a genome has another number of inputs or
     *         outputs or another brain kind than the settings, or the genomes contradict each other
     */
    public static Neat create(Settings settings, long seed, Collection<Genome> genomes, Strategies strategies) {
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        if (genomes == null) {
            throw new IllegalArgumentException("genomes must not be null");
        }
        checkStrategies(strategies);
        var given = new ArrayList<>(genomes);
        for (int i = 0; i < given.size(); i++) {
            checkShape(settings, given.get(i), "genome " + i);
        }
        return new Neat(settings, seed, new SeededRandom(seed), InnovationHistory.of(given, firstHiddenId(settings)),
                strategies);
    }

    private static void checkStrategies(Strategies strategies) {
        if (strategies == null) {
            throw new IllegalArgumentException("strategies must not be null; Strategies.standard() has none of your own");
        }
    }

    private static int firstHiddenId(Settings settings) {
        return settings.inputs() + 1 + settings.outputs();
    }

    /**
     * Loads an instance that {@link #toJson} saved. It continues exactly where the saved one was.
     *
     * @param json the JSON text
     * @return the instance
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws SaveFormatException if the text is not a valid document of a Neat, or the Neat had a mutation or crossover
     *         strategy of its own; load it with {@link #fromJson(String, Strategies)} then
     */
    public static Neat fromJson(String json) {
        return read(json, null);
    }

    /**
     * Loads an instance that {@link #toJson} saved, and lets it use the given strategies. These are code and not part of the
     * document, so pass them here again. With the same ones, it continues exactly where the saved one was.
     *
     * <p>What you pass counts from now on, whatever the saved one used: other strategies, some where there were none, or
     * {@link Strategies#standard()} to go on without any of your own.
     *
     * @param json the JSON text
     * @param strategies how {@link #mutate}, {@link #crossover} and {@link #breed} work from now on
     * @return the instance
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid document of a Neat
     */
    public static Neat fromJson(String json, Strategies strategies) {
        checkStrategies(strategies);
        return read(json, strategies);
    }

    /** Loads an instance. If the strategies are {@code null}, the saved one must not have had any of its own. */
    private static Neat read(String json, Strategies strategies) {
        return SavedObject.read(json, FORMAT, FORMAT_VERSION, saved -> {
            Settings settings = Settings.read(saved.object("settings"));
            // Versions 1 to 4 knew no strategies.
            boolean customMutation = saved.version() >= 5 && saved.flag("customMutation");
            boolean customCrossover = saved.version() >= 5 && saved.flag("customCrossover");
            var neat = new Neat(settings, saved.longText("seed"),
                    SeededRandom.fromState(saved.longTexts("randomState")),
                    InnovationHistory.read(saved.object("history"), settings.inputs(), firstHiddenId(settings)),
                    strategies == null ? Strategies.standard() : strategies);
            if (strategies == null && (customMutation || customCrossover)) {
                throw saved.invalid("the Neat used a " + (customMutation ? "mutation" : "crossover")
                        + " strategy of its own, which can't be saved; load it with Neat.fromJson(json, strategies), or its "
                        + "trainer with Trainer.fromJson(json, selection, behaviour, strategies), and pass the strategies "
                        + "again");
            }
            return neat;
        });
    }

    /**
     * Saves the settings, the seed, the state of the random generator and the numbers given so far as a JSON object,
     * which can be part of a larger JSON document. The genomes are not included, as they belong to whoever holds
     * them: save them at the same moment with {@link Genome#toJson}.
     *
     * <p>{@link Strategies} of your own are code, which can't be saved. Pass them to
     * {@link #fromJson(String, Strategies)} again.
     *
     * @return the JSON text, for {@link #fromJson(String)}
     */
    public String toJson() {
        boolean custom = strategies.mutation() != null || strategies.crossover() != null;
        int version = history.hasUnknownSplits() ? 6 : custom ? 5 : settings.formatVersion();
        return SaveWriter.document(FORMAT, version, out -> {
            out.object("settings", to -> settings.write(to, version));
            if (version >= 5) {
                out.flag("customMutation", strategies.mutation() != null);
                out.flag("customCrossover", strategies.crossover() != null);
            }
            out.longText("seed", seed);
            out.longTexts("randomState", random.state());
            out.object("history", history::write);
        });
    }

    /** {@return the settings of this run} */
    public Settings settings() {
        return settings;
    }

    /** {@return the seed this run started with} */
    public long seed() {
        return seed;
    }

    /**
     * The generator this instance draws from. A simulation may use it for its own random choices, so that one seed
     * and one saved state cover everything. Drawing from it changes which genomes follow.
     *
     * @return the generator
     */
    public SeededRandom random() {
        return random;
    }

    /**
     * Creates a genome without hidden nodes, with the initial connections of the settings.
     *
     * @return the genome
     */
    public Genome newGenome() {
        int bias = settings.inputs();
        int firstOutput = bias + 1;
        int size = firstOutput + settings.outputs();
        var nodes = new ArrayList<NodeGene>(size);
        for (int id = 0; id < size; id++) {
            NodeType type = id < bias ? NodeType.INPUT : id == bias ? NodeType.BIAS : NodeType.OUTPUT;
            Activation activation = type == NodeType.OUTPUT ? settings.outputActivation() : Activation.IDENTITY;
            nodes.add(new NodeGene(id, type, activation, null));
        }
        List<ConnectionGene> connections = new ArrayList<>();
        if (settings.initialConnections() == InitialConnections.ALL) {
            for (int source = 0; source <= bias; source++) {
                for (int target = firstOutput; target < size; target++) {
                    connections.add(new ConnectionGene(history.connection(source, target), source, target,
                            mutation.newWeight(), true));
                }
            }
        } else {
            for (long pair : randomPairs((bias + 1L) * settings.outputs(), settings.randomInitialConnections())) {
                int source = (int) (pair / settings.outputs());
                int target = firstOutput + (int) (pair % settings.outputs());
                connections.add(new ConnectionGene(history.connection(source, target), source, target,
                        mutation.newWeight(), true));
            }
        }
        return Genome.of(settings.brainKind(), nodes, connections);
    }

    /** {@return different numbers from 0 to below the total, with every set of them equally likely} */
    private Set<Long> randomPairs(long total, int count) {
        var chosen = new LinkedHashSet<Long>();
        for (long last = total - count; last < total; last++) {
            if (!chosen.add(random.nextLong(last + 1))) {
                chosen.add(last);
            }
        }
        return chosen;
    }

    /**
     * Creates a changed copy of a genome. Each kind of mutation happens with its probability in the settings,
     * independently of the others, in this order:
     *
     * <ol>
     * <li>Weights: every weight, or the {@linkplain Settings#mutateWeightShare() share} in the settings, is replaced by a
     * new one or nudged.
     * <li>Removing a connection: any one. Hidden nodes that then lead to no other node go too, with the connections
     * into them, until there are none; this makes no difference to the outputs.
     * <li>Enabling a connection: one of the disabled ones.
     * <li>Adding a connection: one of the missing ones that the brain kind allows.
     * <li>Adding a node: an enabled connection is disabled, and two new ones lead over the new node, the first
     * with weight 1 (or the weight limit, if smaller) and the second with the old weight.
     * <li>Changing an activation: a hidden node gets one of the
     * {@linkplain Settings#hiddenActivations() hidden activations}, possibly the one it has.
     * <li>Changing how slowly a node forgets: a hidden or output node gets another
     * {@linkplain NodeGene#keep() keep}, up to the {@linkplain Settings#keepLimit() keep limit}. Usually it moves a
     * little; at times, and always if it was 0, the node gets a new one. It can also return to 0.
     * </ol>
     *
     * <p>A mutation that finds nothing to work on does nothing.
     *
     * <p>With a {@link MutationStrategy} of your own, that decides what happens instead. If it fails, its exception is
     * passed on; random numbers and new numbers of genes may have been used up then, which does no harm.
     *
     * @param parent a genome that matches this instance's numbers; it does not change
     * @return the new genome, which may equal the parent
     * @throws IllegalArgumentException if the parent is {@code null}, has another number of inputs or outputs or
     *         another brain kind than the settings, or has numbers that this instance did not give
     * @throws IllegalStateException if a new connection or hidden node is needed and there are no numbers left
     */
    public Genome mutate(Genome parent) {
        check(parent, "parent");
        return mutated(parent);
    }

    /** {@return a mutated copy of a genome that is known to match} */
    private Genome mutated(Genome parent) {
        if (strategies.mutation() == null) {
            return mutation.mutate(parent);
        }
        var editor = new GenomeEditor(parent, settings, history, random, mutation);
        try {
            strategies.mutation().mutate(editor);
            return editor.result();
        } finally {
            editor.close();
        }
    }

    /**
     * Combines two genomes without mutating the result.
     *
     * <p>Connections match if they have the same number. A matching one comes from either parent at random, the
     * others come from the {@code dominance} parent, or each with probability 0.5 if neither dominates. A
     * connection that is disabled in either parent is disabled in the child with the
     * {@linkplain Settings#keepDisabledProbability() keep disabled probability}. The child has the hidden nodes
     * that its connections use. A node of both parents comes from the dominant one, or from either, with its activation
     * and {@linkplain NodeGene#keep() keep}.
     * Without memory, a connection that would close a loop is left out; matching ones never are. With the
     * {@linkplain Settings#averageWeightsProbability() average weights probability}, all matching ones get the mean of both
     * weights instead.
     *
     * <p>With a {@link CrossoverStrategy} of your own, that decides what happens instead. If it fails, its exception is
     * passed on.
     *
     * @param first one parent, a genome that matches this instance's numbers
     * @param second the other parent; may be the same
     * @param dominance which parent passes on the genes that only one of them has
     * @return the child
     * @throws IllegalArgumentException if the dominance is {@code null}, a parent would be rejected by
     *         {@link #mutate}, or a strategy of your own returns {@code null} or a genome that would be
     */
    public Genome crossover(Genome first, Genome second, Dominance dominance) {
        check(first, "first");
        check(second, "second");
        if (dominance == null) {
            throw new IllegalArgumentException("dominance must not be null");
        }
        if (strategies.crossover() == null) {
            return crossover.cross(first, second, dominance);
        }
        Genome child = strategies.crossover().cross(first, second, dominance, new CrossoverContext(this));
        check(child, "the child of the crossover strategy");
        return child;
    }

    /** The crossover of the library, whatever the strategies are, for {@link CrossoverContext#standard}. */
    Genome standardCrossover(Genome first, Genome second, Dominance dominance) {
        check(first, "first");
        check(second, "second");
        if (dominance == null) {
            throw new IllegalArgumentException("dominance must not be null");
        }
        return crossover.cross(first, second, dominance);
    }

    /**
     * Creates a child of two genomes, of which neither dominates: {@link #crossover} followed by {@link #mutate}.
     *
     * @param first one parent, a genome that matches this instance's numbers
     * @param second the other parent; may be the same
     * @return the child
     * @throws IllegalArgumentException if a parent would be rejected by {@link #mutate}, or a {@link CrossoverStrategy}
     *         returns something invalid
     * @throws IllegalStateException if a new connection or hidden node is needed and there are no numbers left
     */
    public Genome breed(Genome first, Genome second) {
        return breed(first, second, Dominance.NEITHER);
    }

    /**
     * Creates a child of two genomes: {@link #crossover} followed by {@link #mutate}.
     *
     * <p>That holds with {@link Strategies} of your own too: the mutation gets what the crossover returned, always, and all
     * random numbers of the crossover are drawn before those of the mutation.
     *
     * @param first one parent, a genome that matches this instance's numbers
     * @param second the other parent; may be the same
     * @param dominance which parent passes on the genes that only one of them has
     * @return the child
     * @throws IllegalArgumentException if the dominance is {@code null}, a parent would be rejected by
     *         {@link #mutate}, or a {@link CrossoverStrategy} returns something invalid
     * @throws IllegalStateException if a new connection or hidden node is needed and there are no numbers left
     */
    public Genome breed(Genome first, Genome second, Dominance dominance) {
        return mutated(crossover(first, second, dominance));
    }

    /**
     * Measures how different two genomes are, with the formula of the NEAT paper:
     * {@code c1 * E / N + c2 * D / N + c3 * W}. The coefficients {@code c1}, {@code c2} and {@code c3} are the
     * excess, disjoint and weight coefficient of the settings. Connections match if they have the same number.
     * {@code E} counts the unmatched ones with a number above the highest of the other genome (all of them, if
     * that has no connections), {@code D} counts the other unmatched ones, and {@code W} is the average weight
     * difference of the matching ones, disabled ones included, or 0 if none match. {@code N} is the larger number
     * of connections, or 1 if both are below the {@linkplain Settings#smallGenomeSize() small genome size}.
     * Differences between nodes, such as their activation or {@code keep}, don't count.
     *
     * @param a a genome that matches this instance's numbers
     * @param b another one
     * @return the distance, 0 or more; the same for {@code b} and {@code a}
     * @throws IllegalArgumentException if a genome would be rejected by {@link #mutate}
     */
    public double distance(Genome a, Genome b) {
        check(a, "a");
        check(b, "b");
        return Distance.between(settings, a, b);
    }

    /**
     * Says whether two genomes are close enough to belong together.
     *
     * @param a a genome that matches this instance's numbers
     * @param b another one
     * @return whether their {@link #distance} is below the
     *         {@linkplain Settings#compatibilityThreshold() compatibility threshold}
     * @throws IllegalArgumentException if a genome would be rejected by {@link #mutate}
     */
    public boolean compatible(Genome a, Genome b) {
        return distance(a, b) < settings.compatibilityThreshold();
    }

    /**
     * Forgets the numbers of all changes that none of the living genomes has, so that very long runs don't keep
     * growing. Also remembered is how the hidden nodes of the living genomes came about. Forgotten numbers are
     * never given again; a change that happens again gets a new one.
     *
     * <p>Genomes that are not listed, saved champions included, can no longer be bred, only run: {@link #mutate},
     * {@link #crossover}, {@link #breed} and {@link #distance} reject a genome with a forgotten number. So list
     * every genome you may still want to breed or compare. If you use a {@code Speciation}, also list the
     * representative of each of its species.
     *
     * @param living the genomes to keep on working with, each matching this instance's numbers
     * @throws IllegalArgumentException if the collection or a genome in it is {@code null}, or a genome would be
     *         rejected by {@link #mutate}; nothing is forgotten then
     */
    public void forgetExcept(Collection<Genome> living) {
        if (living == null) {
            throw new IllegalArgumentException("living must not be null");
        }
        var connections = new HashSet<Integer>();
        var nodes = new HashSet<SplitOrigin>();
        int position = 0;
        for (Genome genome : living) {
            check(genome, "living genome " + position++);
            for (ConnectionGene connection : genome.connections()) {
                connections.add(connection.innovation());
            }
            for (NodeGene node : genome.nodes()) {
                if (node.type() == NodeType.HIDDEN) {
                    nodes.add(node.origin());
                }
            }
        }
        history.forgetExcept(connections, nodes);
    }

    /** Rejects genomes that can't belong to a run with these settings, whatever their numbers. */
    private static void checkShape(Settings settings, Genome genome, String name) {
        if (genome == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        if (genome.inputs() != settings.inputs()) {
            throw new IllegalArgumentException(name + " has " + genome.inputs() + " inputs, not " + settings.inputs());
        }
        if (genome.outputs() != settings.outputs()) {
            throw new IllegalArgumentException(name + " has " + genome.outputs() + " outputs, not "
                    + settings.outputs());
        }
        if (!genome.brainKind().equals(settings.brainKind())) {
            throw new IllegalArgumentException(name + " has the brain kind " + genome.brainKind() + ", not "
                    + settings.brainKind());
        }
    }

    /** Rejects genomes whose numbers would clash with the ones of this run. */
    private void check(Genome genome, String name) {
        checkShape(settings, genome, name);
        for (ConnectionGene connection : genome.connections()) {
            if (!history.isConnection(connection.innovation(), connection.source(), connection.target())) {
                throw new IllegalArgumentException(name + " has a number that this Neat did not give or has forgotten: "
                        + connection);
            }
        }
        for (NodeGene node : genome.nodes()) {
            if (node.type() == NodeType.HIDDEN && !history.isNode(node.id(), node.origin())) {
                throw new IllegalArgumentException(name + " has a number that this Neat did not give or has forgotten: "
                        + node);
            }
        }
    }
}
