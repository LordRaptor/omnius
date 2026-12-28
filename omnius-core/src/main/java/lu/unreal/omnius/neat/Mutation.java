package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.function.Supplier;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;

/**
 * Makes the random changes to genomes. Parents must use the numbers of the given history.
 */
final class Mutation {
    /** The probability that a {@code keep} other than 0 is replaced by a new one instead of nudged. */
    private static final double REPLACE_KEEP_PROBABILITY = 0.1;
    /** The standard deviation of a nudge, on the logarithmic scale of how many steps a node remembers. */
    private static final double KEEP_NUDGE = 0.5;

    private final Settings settings;
    private final InnovationHistory history;
    private final SeededRandom random;

    Mutation(Settings settings, InnovationHistory history, SeededRandom random) {
        this.settings = settings;
        this.history = history;
        this.random = random;
    }

    /**
     * Tries every kind of mutation once, each with its probability, in this order: weights, removing a
     * connection, enabling one, adding one, adding a node, changing an activation, changing how
     * slowly a node forgets. Each works on what the ones before it left.
     */
    Genome mutate(Genome parent) {
        var nodes = new ArrayList<>(parent.nodes());
        var connections = new ArrayList<>(parent.connections());
        mutate(nodes, connections);
        return Genome.of(parent.brainKind(), nodes, connections);
    }

    /** Does the same to the genes of a genome. */
    void mutate(List<NodeGene> nodes, List<ConnectionGene> connections) {
        if (happens(settings.mutateWeightsProbability())) {
            mutateWeights(connections);
        }
        if (happens(settings.removeConnectionProbability())) {
            removeConnection(nodes, connections);
        }
        if (happens(settings.enableConnectionProbability())) {
            enableConnection(connections);
        }
        if (happens(settings.addConnectionProbability())) {
            addConnection(nodes, connections);
        }
        if (happens(settings.addNodeProbability())) {
            addNode(nodes, connections);
        }
        if (happens(settings.changeActivationProbability())) {
            changeActivation(nodes);
        }
        // Without this kind of mutation no number is drawn, so that the same seed gives the same as before it existed.
        if (settings.changeKeepProbability() > 0 && happens(settings.changeKeepProbability())) {
            changeKeep(nodes);
        }
    }

    /** {@return a weight for a new connection, or to replace one with} */
    double newWeight() {
        double range = Math.min(settings.newWeightRange(), settings.weightLimit());
        return (2 * random.nextDouble() - 1) * range;
    }

    private boolean happens(double probability) {
        return random.nextDouble() < probability;
    }

    private <T> T pick(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }

    void mutateWeights(List<ConnectionGene> connections) {
        double limit = settings.weightLimit();
        double share = settings.mutateWeightShare();
        connections.replaceAll(connection -> {
            // If all change, no number is drawn, so that the same seed gives the same as before there was a share.
            if (share < 1 && !happens(share)) {
                return connection;
            }
            double weight = happens(settings.replaceWeightProbability())
                    ? newWeight()
                    : Math.clamp(connection.weight() + random.nextGaussian() * settings.weightNudge(), -limit, limit);
            return new ConnectionGene(connection.innovation(), connection.source(), connection.target(), weight,
                    connection.enabled());
        });
    }

    void removeConnection(List<NodeGene> nodes, List<ConnectionGene> connections) {
        if (connections.isEmpty()) {
            return;
        }
        connections.remove(random.nextInt(connections.size()));
        removeDeadEnds(nodes, connections);
    }

    /**
     * Removes the hidden nodes that lead to no other node, with the connections into them, until there are none.
     * Nothing depends on their values, so the outputs stay the same. Disabled connections count too, as they can be
     * enabled again.
     */
    static void removeDeadEnds(List<NodeGene> nodes, List<ConnectionGene> connections) {
        boolean removed;
        do {
            var leading = new HashSet<Integer>();
            for (ConnectionGene connection : connections) {
                if (connection.source() != connection.target()) {
                    leading.add(connection.source());
                }
            }
            var deadEnds = new HashSet<Integer>();
            for (NodeGene node : nodes) {
                if (node.type() == NodeType.HIDDEN && !leading.contains(node.id())) {
                    deadEnds.add(node.id());
                }
            }
            connections.removeIf(connection -> deadEnds.contains(connection.target()));
            removed = nodes.removeIf(node -> deadEnds.contains(node.id()));
        } while (removed);
    }

    void enableConnection(List<ConnectionGene> connections) {
        var disabled = connections.stream().filter(connection -> !connection.enabled()).toList();
        if (!disabled.isEmpty()) {
            ConnectionGene chosen = pick(disabled);
            connections.set(connections.indexOf(chosen), withEnabled(chosen, true));
        }
    }

    /**
     * Adds one of the missing connections that are allowed, each equally likely. Takes time in proportion to the
     * number of connections, and without memory also to nodes times connections / 64.
     */
    void addConnection(List<NodeGene> nodes, List<ConnectionGene> connections) {
        int size = nodes.size();
        BitSet[] forbidden = forbidden(nodes, connections);
        // Inputs and the bias come first and take no incoming connections.
        int firstTarget = settings.inputs() + 1;
        long missing = 0;
        for (int target = firstTarget; target < size; target++) {
            missing += size - forbidden[target].cardinality();
        }
        if (missing == 0) {
            return;
        }
        long chosen = random.nextLong(missing);
        int target = firstTarget;
        while (chosen >= size - forbidden[target].cardinality()) {
            chosen -= size - forbidden[target].cardinality();
            target++;
        }
        int source = forbidden[target].nextClearBit(0);
        for (; chosen > 0; chosen--) {
            source = forbidden[target].nextClearBit(source + 1);
        }
        int sourceId = nodes.get(source).id();
        int targetId = nodes.get(target).id();
        connections.add(new ConnectionGene(history.connection(sourceId, targetId), sourceId, targetId, newWeight(),
                true));
    }

    /** {@return for each node, the positions of the sources that a new connection into it must not use} */
    BitSet[] forbidden(List<NodeGene> nodes, List<ConnectionGene> connections) {
        int size = nodes.size();
        var positions = new HashMap<Integer, Integer>();
        for (int i = 0; i < size; i++) {
            positions.put(nodes.get(i).id(), i);
        }
        var forbidden = new BitSet[size];
        for (int i = 0; i < size; i++) {
            forbidden[i] = new BitSet(size);
        }
        for (ConnectionGene connection : connections) {
            forbidden[positions.get(connection.target())].set(positions.get(connection.source()));
        }
        if (!settings.brainKind().memory()) {
            forbidLoops(nodes, positions, connections, forbidden);
        }
        return forbidden;
    }

    /**
     * Without memory, no output is a source, and the sources of a node must not be the node itself or any node
     * that can be reached from it. Disabled connections count too, as they can be enabled again.
     */
    private void forbidLoops(List<NodeGene> nodes, HashMap<Integer, Integer> positions,
            List<ConnectionGene> connections, BitSet[] forbidden) {
        int size = nodes.size();
        var outgoing = new ArrayList<List<Integer>>(size);
        for (int i = 0; i < size; i++) {
            outgoing.add(new ArrayList<>());
        }
        int[] incoming = new int[size];
        for (ConnectionGene connection : connections) {
            int target = positions.get(connection.target());
            outgoing.get(positions.get(connection.source())).add(target);
            incoming[target]++;
        }
        // Every node after all of its sources.
        int[] order = new int[size];
        int count = 0;
        for (int i = 0; i < size; i++) {
            if (incoming[i] == 0) {
                order[count++] = i;
            }
        }
        for (int next = 0; next < count; next++) {
            for (int target : outgoing.get(order[next])) {
                if (--incoming[target] == 0) {
                    order[count++] = target;
                }
            }
        }
        var reachable = new BitSet[size];
        for (int i = size - 1; i >= 0; i--) {
            int node = order[i];
            reachable[node] = new BitSet(size);
            reachable[node].set(node);
            for (int target : outgoing.get(node)) {
                reachable[node].or(reachable[target]);
            }
        }
        int firstOutput = settings.inputs() + 1;
        for (int node = 0; node < size; node++) {
            forbidden[node].or(reachable[node]);
            forbidden[node].set(firstOutput, firstOutput + settings.outputs());
        }
    }

    /** Splits one of the enabled connections, if there are any. */
    void addNode(List<NodeGene> nodes, List<ConnectionGene> connections) {
        var enabled = connections.stream().filter(ConnectionGene::enabled).toList();
        if (enabled.isEmpty()) {
            return;
        }
        ConnectionGene split = pick(enabled);
        split(nodes, connections, split, () -> pick(settings.hiddenActivations()));
    }

    /**
     * Replaces a connection by two that lead over a new node, with weights that keep its effect similar.
     *
     * @return the id of the new node
     */
    int split(List<NodeGene> nodes, List<ConnectionGene> connections, ConnectionGene split,
            Supplier<Activation> activation) {
        var origins = new HashSet<SplitOrigin>();
        for (NodeGene node : nodes) {
            origins.add(node.origin());
        }
        var origin = new SplitOrigin(split.innovation(), 0);
        while (origins.contains(origin)) {
            origin = new SplitOrigin(split.innovation(), origin.occurrence() + 1);
        }
        int id = history.node(origin);
        // All numbers first, so that nothing has changed if there are none left.
        int into = history.connection(split.source(), id);
        int outOf = history.connection(id, split.target());
        nodes.add(new NodeGene(id, NodeType.HIDDEN, activation.get(), origin));
        connections.set(connections.indexOf(split), withEnabled(split, false));
        connections.add(new ConnectionGene(into, split.source(), id,
                Math.min(1, settings.weightLimit()), true));
        connections.add(new ConnectionGene(outOf, id, split.target(),
                split.weight(), true));
        return id;
    }

    void changeActivation(List<NodeGene> nodes) {
        var hidden = nodes.stream().filter(node -> node.type() == NodeType.HIDDEN).toList();
        if (hidden.isEmpty()) {
            return;
        }
        NodeGene node = pick(hidden);
        nodes.set(nodes.indexOf(node), node.withActivation(pick(settings.hiddenActivations())));
    }

    void changeKeep(List<NodeGene> nodes) {
        // Inputs and the bias come first and remember nothing.
        int first = settings.inputs() + 1;
        int position = first + random.nextInt(nodes.size() - first);
        NodeGene node = nodes.get(position);
        nodes.set(position, node.withKeep(newKeep(node.keep())));
    }

    /**
     * Works on roughly how many steps a node remembers, 1 / (1 - keep), because equal differences of keep itself mean
     * almost nothing near 0 and very much near 1.
     */
    private double newKeep(double keep) {
        double limit = settings.keepLimit();
        double longest = 1 / (1 - limit);
        // StrictMath gives the same digits on every machine.
        double steps = keep == 0 || happens(REPLACE_KEEP_PROBABILITY)
                ? StrictMath.exp(random.nextDouble() * StrictMath.log(longest))
                : Math.clamp(1 / (1 - keep) * StrictMath.exp(KEEP_NUDGE * random.nextGaussian()), 1, longest);
        // Rounding could take it slightly past the limit.
        return Math.min(limit, 1 - 1 / steps);
    }

    static ConnectionGene withEnabled(ConnectionGene connection, boolean enabled) {
        return new ConnectionGene(connection.innovation(), connection.source(), connection.target(),
                connection.weight(), enabled);
    }
}
