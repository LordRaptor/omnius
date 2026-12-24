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
        mutation = new Mutation(settings, random);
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
}
