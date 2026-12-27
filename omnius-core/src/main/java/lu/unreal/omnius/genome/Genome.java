package lu.unreal.omnius.genome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * The description of one network: its nodes and connections. A genome never changes.
 *
 * <p>Node ids follow a fixed layout: a network with {@code n} inputs and {@code m} outputs has the inputs
 * {@code 0} to {@code n - 1}, the bias {@code n}, the outputs {@code n + 1} to {@code n + m}, and its hidden
 * nodes above those.
 *
 * <p>Two genomes are equal if they have the same brain kind, nodes and connections.
 */
public final class Genome {
    private static final String FORMAT = "omnius-genome";
    /** The newest version. A genome that an older one can hold is saved in that, so that older libraries read it. */
    private static final int FORMAT_VERSION = 2;

    private final BrainKind brainKind;
    private final List<NodeGene> nodes;
    private final List<ConnectionGene> connections;
    private final int inputs;
    private final int outputs;

    private Genome(BrainKind brainKind, List<NodeGene> nodes, List<ConnectionGene> connections,
            int inputs, int outputs) {
        this.brainKind = brainKind;
        this.nodes = nodes;
        this.connections = connections;
        this.inputs = inputs;
        this.outputs = outputs;
    }

    /**
     * Creates a genome. The lists are copied and may be in any order.
     *
     * @param kind how the network runs
     * @param nodes all nodes: at least one input, exactly one bias, at least one output, and any hidden nodes,
     *        with ids laid out as described above; inputs and bias use {@link Activation#IDENTITY}, and no two
     *        hidden nodes have the same origin; without memory, every {@link NodeGene#keep} is 0
     * @param connections the connections, with unique innovation numbers; at most one per source and target,
     *        none into an input or the bias, and without memory none that closes a loop, disabled ones included
     * @return the genome
     * @throws IllegalArgumentException if a rule above is broken
     */
    public static Genome of(BrainKind kind, List<NodeGene> nodes, List<ConnectionGene> connections) {
        if (kind == null) {
            throw new IllegalArgumentException("brain kind must not be null");
        }
        List<NodeGene> sortedNodes = sorted(nodes, Comparator.comparingInt(NodeGene::id), "nodes");
        List<ConnectionGene> sortedConnections =
                sorted(connections, Comparator.comparingInt(ConnectionGene::innovation), "connections");

        var positions = new HashMap<Integer, Integer>();
        int[] counts = checkNodes(sortedNodes, positions);
        checkConnections(sortedNodes, positions, sortedConnections);
        if (!kind.memory()) {
            checkNoKeep(sortedNodes);
            checkNoLoop(positions, sortedConnections);
        }
        return new Genome(kind, sortedNodes, sortedConnections,
                counts[NodeType.INPUT.ordinal()], counts[NodeType.OUTPUT.ordinal()]);
    }

    /**
     * Loads a genome that {@link #toJson} saved.
     *
     * @param json the JSON text
     * @return an equal genome
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws SaveFormatException if the text is not a valid genome document
     */
    public static Genome fromJson(String json) {
        return SavedObject.read(json, FORMAT, FORMAT_VERSION, saved -> {
            SavedObject kind = saved.object("brainKind");
            return of(new BrainKind(kind.flag("memory"), kind.integer("stepsPerTick")),
                    saved.objects("nodes", Genome::readNode), saved.objects("connections", Genome::readConnection));
        });
    }

    private static NodeGene readNode(SavedObject saved) {
        SplitOrigin origin = null;
        if (saved.has("origin")) {
            SavedObject split = saved.object("origin");
            origin = new SplitOrigin(split.integer("connection"), split.integer("occurrence"));
        }
        return new NodeGene(saved.integer("id"), saved.constant("type", NodeType.class),
                saved.constant("activation", Activation.class), origin,
                // Version 1 knew no such field.
                saved.version() >= 2 && saved.has("keep") ? saved.number("keep") : 0);
    }

    private static ConnectionGene readConnection(SavedObject saved) {
        return new ConnectionGene(saved.integer("innovation"), saved.integer("source"), saved.integer("target"),
                saved.number("weight"), saved.flag("enabled"));
    }

    /**
     * Saves this genome as a JSON object, which can be part of a larger JSON document.
     *
     * @return the JSON text, for {@link #fromJson}
     */
    public String toJson() {
        // The field that version 2 added is only written where it isn't 0.
        int version = nodes.stream().allMatch(node -> node.keep() == 0) ? 1 : FORMAT_VERSION;
        return SaveWriter.document(FORMAT, version, out -> {
            out.object("brainKind", kind -> {
                kind.flag("memory", brainKind.memory());
                kind.integer("stepsPerTick", brainKind.stepsPerTick());
            });
            out.objects("nodes", nodes, Genome::writeNode);
            out.objects("connections", connections, Genome::writeConnection);
        });
    }

    private static void writeNode(SaveWriter out, NodeGene node) {
        out.integer("id", node.id());
        out.constant("type", node.type());
        out.constant("activation", node.activation());
        if (node.keep() != 0) {
            out.number("keep", node.keep());
        }
        if (node.origin() != null) {
            out.object("origin", split -> {
                split.integer("connection", node.origin().connection());
                split.integer("occurrence", node.origin().occurrence());
            });
        }
    }

    private static void writeConnection(SaveWriter out, ConnectionGene connection) {
        out.integer("innovation", connection.innovation());
        out.integer("source", connection.source());
        out.integer("target", connection.target());
        out.number("weight", connection.weight());
        out.flag("enabled", connection.enabled());
    }

    private static <T> List<T> sorted(List<T> genes, Comparator<T> order, String name) {
        if (genes == null) {
            throw new IllegalArgumentException(name + " must not be null");
        }
        var copy = new ArrayList<>(genes);
        if (copy.stream().anyMatch(gene -> gene == null)) {
            throw new IllegalArgumentException(name + " must not contain null");
        }
        copy.sort(order);
        return List.copyOf(copy);
    }

    /** Checks the nodes, sorted by id, records the position of each id and returns the number of each type. */
    private static int[] checkNodes(List<NodeGene> nodes, Map<Integer, Integer> positions) {
        var origins = new HashSet<SplitOrigin>();
        // The types must appear in the order in which NodeType declares them.
        NodeType previous = NodeType.INPUT;
        int[] counts = new int[NodeType.values().length];
        for (int i = 0; i < nodes.size(); i++) {
            NodeGene node = nodes.get(i);
            if (positions.put(node.id(), i) != null) {
                throw new IllegalArgumentException("node id " + node.id() + " is used twice");
            }
            boolean secondBias = node.type() == NodeType.BIAS && counts[NodeType.BIAS.ordinal()] > 0;
            if (node.type().compareTo(previous) < 0 || secondBias) {
                throw new IllegalArgumentException(node.type() + " node " + node.id() + " is out of place: ids must "
                        + "be the inputs first, then one bias, then the outputs, then the hidden nodes");
            }
            previous = node.type();
            counts[node.type().ordinal()]++;
            if ((node.type() == NodeType.INPUT || node.type() == NodeType.BIAS)
                    && node.activation() != Activation.IDENTITY) {
                throw new IllegalArgumentException(node.type() + " node " + node.id() + " must use IDENTITY, not "
                        + node.activation());
            }
            if (node.origin() != null && !origins.add(node.origin())) {
                throw new IllegalArgumentException("two hidden nodes have the origin " + node.origin());
            }
        }
        require(counts, NodeType.INPUT, "input");
        require(counts, NodeType.BIAS, "bias");
        require(counts, NodeType.OUTPUT, "output");
        // Without gaps, the inputs, bias and outputs have the same id as position.
        int fixed = nodes.size() - counts[NodeType.HIDDEN.ordinal()];
        for (int i = 0; i < fixed; i++) {
            if (nodes.get(i).id() != i) {
                throw new IllegalArgumentException("expected node id " + i + " but found id " + nodes.get(i).id());
            }
        }
        return counts;
    }

    private static void require(int[] counts, NodeType type, String name) {
        if (counts[type.ordinal()] == 0) {
            throw new IllegalArgumentException("a genome needs at least one " + name + " node");
        }
    }

    private static void checkConnections(List<NodeGene> nodes, Map<Integer, Integer> positions,
            List<ConnectionGene> connections) {
        var pairs = new HashSet<Long>();
        int previousInnovation = -1;
        for (ConnectionGene connection : connections) {
            if (connection.innovation() == previousInnovation) {
                throw new IllegalArgumentException("innovation " + previousInnovation + " is used twice");
            }
            previousInnovation = connection.innovation();
            Integer source = positions.get(connection.source());
            Integer target = positions.get(connection.target());
            if (source == null || target == null) {
                throw new IllegalArgumentException("connection " + connection.innovation() + " uses the missing node "
                        + (source == null ? connection.source() : connection.target()));
            }
            NodeType targetType = nodes.get(target).type();
            if (targetType == NodeType.INPUT || targetType == NodeType.BIAS) {
                throw new IllegalArgumentException("connection " + connection.innovation() + " leads into "
                        + targetType + " node " + connection.target());
            }
            // A number per pair of positions. Packing the two ids into the halves of a long would hash them badly.
            if (!pairs.add((long) source * nodes.size() + target)) {
                throw new IllegalArgumentException("more than one connection leads from node " + connection.source()
                        + " to node " + connection.target());
            }
        }
    }

    private static void checkNoKeep(List<NodeGene> nodes) {
        for (NodeGene node : nodes) {
            if (node.keep() != 0) {
                throw new IllegalArgumentException("keep of node " + node.id() + " must be 0 without memory: "
                        + node.keep());
            }
        }
    }

    /** Removes nodes without incoming connections until none are left; any that remain are on or behind a loop. */
    private static void checkNoLoop(Map<Integer, Integer> positions, List<ConnectionGene> connections) {
        int size = positions.size();
        int[] incoming = new int[size];
        List<List<Integer>> targets = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            targets.add(new ArrayList<>());
        }
        for (ConnectionGene connection : connections) {
            int target = positions.get(connection.target());
            targets.get(positions.get(connection.source())).add(target);
            incoming[target]++;
        }
        int[] ready = new int[size];
        int count = 0;
        for (int i = 0; i < size; i++) {
            if (incoming[i] == 0) {
                ready[count++] = i;
            }
        }
        for (int next = 0; next < count; next++) {
            for (int target : targets.get(ready[next])) {
                if (--incoming[target] == 0) {
                    ready[count++] = target;
                }
            }
        }
        if (count < size) {
            throw new IllegalArgumentException("the connections form a loop, which needs a brain kind with memory");
        }
    }

    /** {@return how the network of this genome runs} */
    public BrainKind brainKind() {
        return brainKind;
    }

    /** {@return the number of input nodes} */
    public int inputs() {
        return inputs;
    }

    /** {@return the number of output nodes} */
    public int outputs() {
        return outputs;
    }

    /** {@return all nodes, sorted by id; the list cannot be changed} */
    public List<NodeGene> nodes() {
        return nodes;
    }

    /** {@return all connections, sorted by innovation number; the list cannot be changed} */
    public List<ConnectionGene> connections() {
        return connections;
    }

    @Override
    public boolean equals(Object other) {
        return other == this || other instanceof Genome genome && brainKind.equals(genome.brainKind)
                && nodes.equals(genome.nodes) && connections.equals(genome.connections);
    }

    @Override
    public int hashCode() {
        return 31 * (31 * brainKind.hashCode() + nodes.hashCode()) + connections.hashCode();
    }

    @Override
    public String toString() {
        return "Genome[" + brainKind + ", nodes=" + nodes + ", connections=" + connections + "]";
    }
}
