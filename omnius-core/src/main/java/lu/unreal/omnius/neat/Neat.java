package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;

/**
 * Creates the genomes of one run of NEAT. It numbers every new connection and hidden node, so that genomes which
 * made the same structural change share the number. Use one instance for all genomes that are to be compared or
 * bred with each other.
 *
 * <p>The same settings, seed and calls always give the same genomes.
 *
 * <p>New weights are spread evenly between -2 and 2, or within the
 * {@linkplain Settings#weightLimit() weight limit} if that is smaller.
 *
 * <p>Not thread-safe: only one thread may use an instance at a time.
 */
public final class Neat {
    private final Settings settings;
    private final long seed;
    private final SeededRandom random;
    private final InnovationHistory history;
    private final Mutation mutation;

    private Neat(Settings settings, long seed) {
        this.settings = settings;
        this.seed = seed;
        random = new SeededRandom(seed);
        history = new InnovationHistory(settings.inputs() + 1 + settings.outputs());
        mutation = new Mutation(settings, history, random);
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
        if (settings == null) {
            throw new IllegalArgumentException("settings must not be null");
        }
        return new Neat(settings, seed);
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
        }
        return Genome.of(settings.brainKind(), nodes, connections);
    }

    /**
     * Creates a changed copy of a genome. Each kind of mutation happens with its probability in the settings,
     * independently of the others, in this order:
     *
     * <ol>
     * <li>Weights: every weight is replaced by a new one or nudged.
     * <li>Removing a connection: any one; hidden nodes left without connections go too.
     * <li>Enabling a connection: one of the disabled ones.
     * <li>Adding a connection: one of the missing ones that the brain kind allows.
     * <li>Adding a node: an enabled connection is disabled, and two new ones lead over the new node, the first
     * with weight 1 (or the weight limit, if smaller) and the second with the old weight.
     * <li>Changing an activation: a hidden node gets one of the
     * {@linkplain Settings#hiddenActivations() hidden activations}, possibly the one it has.
     * </ol>
     *
     * <p>A mutation that finds nothing to work on does nothing.
     *
     * @param parent a genome that this instance created; it does not change
     * @return the new genome, which may equal the parent
     * @throws IllegalArgumentException if the parent is {@code null}, has another number of inputs or outputs or
     *         another brain kind than the settings, or has numbers that this instance did not give
     * @throws IllegalStateException if a new connection or hidden node is needed and there are no numbers left
     */
    public Genome mutate(Genome parent) {
        check(parent, "parent");
        return mutation.mutate(parent);
    }

    /**
     * Measures how different two genomes are, with the formula of the NEAT paper:
     * {@code c1 * E / N + c2 * D / N + c3 * W}. The coefficients {@code c1}, {@code c2} and {@code c3} are the
     * excess, disjoint and weight coefficient of the settings. Connections match if they have the same number.
     * {@code E} counts the unmatched ones with a number above the highest of the other genome (all of them, if
     * that has no connections), {@code D} counts the other unmatched ones, and {@code W} is the average weight
     * difference of the matching ones, disabled ones included, or 0 if none match. {@code N} is the larger number
     * of connections, or 1 if both are below the {@linkplain Settings#smallGenomeSize() small genome size}.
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

    /** Rejects genomes whose numbers would clash with the ones of this run. */
    private void check(Genome genome, String name) {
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
        for (ConnectionGene connection : genome.connections()) {
            if (!history.isConnection(connection.innovation(), connection.source(), connection.target())) {
                throw new IllegalArgumentException(name + " was not created by this Neat: " + connection);
            }
        }
        for (NodeGene node : genome.nodes()) {
            if (node.type() == NodeType.HIDDEN && !history.isNode(node.id(), node.origin())) {
                throw new IllegalArgumentException(name + " was not created by this Neat: " + node);
            }
        }
    }
}
