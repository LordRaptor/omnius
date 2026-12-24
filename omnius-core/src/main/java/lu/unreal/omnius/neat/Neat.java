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
        check(parent);
        return mutation.mutate(parent);
    }

    /** Rejects genomes whose numbers would clash with the ones of this run. */
    private void check(Genome parent) {
        if (parent == null) {
            throw new IllegalArgumentException("parent must not be null");
        }
        if (parent.inputs() != settings.inputs()) {
            throw new IllegalArgumentException("parent has " + parent.inputs() + " inputs, not " + settings.inputs());
        }
        if (parent.outputs() != settings.outputs()) {
            throw new IllegalArgumentException("parent has " + parent.outputs() + " outputs, not "
                    + settings.outputs());
        }
        if (!parent.brainKind().equals(settings.brainKind())) {
            throw new IllegalArgumentException("parent has the brain kind " + parent.brainKind() + ", not "
                    + settings.brainKind());
        }
        for (ConnectionGene connection : parent.connections()) {
            if (!history.isConnection(connection.innovation(), connection.source(), connection.target())) {
                throw new IllegalArgumentException("parent was not created by this Neat: " + connection);
            }
        }
        for (NodeGene node : parent.nodes()) {
            if (node.type() == NodeType.HIDDEN && !history.isNode(node.id(), node.origin())) {
                throw new IllegalArgumentException("parent was not created by this Neat: " + node);
            }
        }
    }
}
