package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;

/**
 * The copy of a genome that a {@link MutationStrategy} changes. It gives new connections and nodes their numbers, and
 * rejects changes that would make the genome invalid with an {@link IllegalArgumentException}; nothing has changed then.
 *
 * <p>There are three kinds of changes, which can be mixed:
 *
 * <ul>
 * <li>{@link #standard()}: everything that {@link Neat#mutate} does without a strategy, each with its probability.
 * <li>Single steps of that, each done once for certain: {@link #mutateWeights}, {@link #removeRandomConnection},
 * {@link #enableRandomConnection}, {@link #addRandomConnection}, {@link #addRandomNode}, {@link #changeRandomActivation} and
 * {@link #changeRandomKeep}. The probability for the whole step in the {@link Settings} doesn't count here. A step that
 * finds nothing to work on does nothing.
 * <li>Changes of a certain connection or node, such as {@link #setWeight} and {@link #addConnection}. Connections are named
 * by their {@linkplain ConnectionGene#innovation() number}, nodes by their {@linkplain NodeGene#id() id}.
 * </ul>
 *
 * <p>An editor only works until its mutation has returned; after that, all methods but {@link #settings} throw an
 * {@link IllegalStateException}. The methods that need a number for a new connection or node also throw one if there are
 * none left.
 */
public final class GenomeEditor {
    private final Settings settings;
    private final InnovationHistory history;
    private final SeededRandom random;
    private final Mutation mutation;
    private final List<NodeGene> nodes;
    private final List<ConnectionGene> connections;
    private boolean closed;

    GenomeEditor(Genome parent, Settings settings, InnovationHistory history, SeededRandom random, Mutation mutation) {
        this.settings = settings;
        this.history = history;
        this.random = random;
        this.mutation = mutation;
        nodes = new ArrayList<>(parent.nodes());
        connections = new ArrayList<>(parent.connections());
    }

    Genome result() {
        return Genome.of(settings.brainKind(), nodes, connections);
    }

    void close() {
        closed = true;
    }

    /** {@return the settings of the {@link Neat}} */
    public Settings settings() {
        return settings;
    }

    /** {@return the generator to use for random choices} */
    public SeededRandom random() {
        checkOpen();
        return random;
    }

    /**
     * The nodes as they are now. Later changes don't affect the list, so you can edit the genome while you go through it.
     * But if you remove connections meanwhile, nodes in the list may be gone from the genome; {@link #hasNode} tells.
     *
     * @return a list that can't be changed: the inputs, the bias, the outputs and the hidden nodes
     */
    public List<NodeGene> nodes() {
        checkOpen();
        return List.copyOf(nodes);
    }

    /**
     * The connections as they are now, disabled ones included. Later changes don't affect the list, so you can edit the
     * genome while you go through it. But if you remove connections meanwhile, others in the list may be gone from the genome
     * too, see {@link #removeConnection}; {@link #hasConnection} tells.
     *
     * @return a list that can't be changed, new connections last
     */
    public List<ConnectionGene> connections() {
        checkOpen();
        return List.copyOf(connections);
    }

    /**
     * Says whether the genome has a connection now.
     *
     * @param innovation the number of the connection
     * @return whether it is there, enabled or not
     */
    public boolean hasConnection(int innovation) {
        checkOpen();
        return find(innovation) >= 0;
    }

    /**
     * Says whether the genome has a node now.
     *
     * @param node the id of the node
     * @return whether it is there
     */
    public boolean hasNode(int node) {
        checkOpen();
        return position(node) >= 0;
    }

    /** Does what {@link Neat#mutate} does without a strategy: every kind of mutation, each with its probability. */
    public void standard() {
        checkOpen();
        mutation.mutate(nodes, connections);
    }

    /**
     * Changes all weights, or the {@linkplain Settings#mutateWeightShare() share} in the settings. Each is replaced, with
     * the {@linkplain Settings#replaceWeightProbability() probability} in the settings, or nudged.
     */
    public void mutateWeights() {
        checkOpen();
        mutation.mutateWeights(connections);
    }

    /** Removes any one connection, as {@link #removeConnection} does. */
    public void removeRandomConnection() {
        checkOpen();
        mutation.removeConnection(nodes, connections);
    }

    /** Enables one of the disabled connections. */
    public void enableRandomConnection() {
        checkOpen();
        mutation.enableConnection(connections);
    }

    /** Adds one of the missing connections for which {@link #canConnect} is true, with a {@link #newWeight}. */
    public void addRandomConnection() {
        checkOpen();
        mutation.addConnection(nodes, connections);
    }

    /**
     * Splits one of the enabled connections, as {@link #splitConnection} does. The new node gets one of the
     * {@linkplain Settings#hiddenActivations() hidden activations}.
     */
    public void addRandomNode() {
        checkOpen();
        mutation.addNode(nodes, connections);
    }

    /** Gives a hidden node one of the {@linkplain Settings#hiddenActivations() hidden activations}, possibly its own. */
    public void changeRandomActivation() {
        checkOpen();
        mutation.changeActivation(nodes);
    }

    /**
     * Gives a hidden or output node another {@linkplain NodeGene#keep() keep}, up to the
     * {@linkplain Settings#keepLimit() keep limit}. Does nothing without memory.
     */
    public void changeRandomKeep() {
        checkOpen();
        if (settings.brainKind().memory()) {
            mutation.changeKeep(nodes);
        }
    }

    /**
     * Draws a weight as new connections get it, within the {@linkplain Settings#newWeightRange() range} in the settings.
     *
     * @return the weight
     */
    public double newWeight() {
        checkOpen();
        return mutation.newWeight();
    }

    /**
     * Changes the weight of a connection.
     *
     * @param innovation the number of the connection
     * @param weight the new weight, finite; beyond the {@linkplain Settings#weightLimit() weight limit}, the limit is used
     * @throws IllegalArgumentException if there is no such connection or the weight is not finite
     */
    public void setWeight(int innovation, double weight) {
        checkOpen();
        int position = connection(innovation);
        ConnectionGene old = connections.get(position);
        connections.set(position, new ConnectionGene(old.innovation(), old.source(), old.target(), limited(weight),
                old.enabled()));
    }

    /**
     * Enables or disables a connection. A disabled one has no effect, but stays part of the genome.
     *
     * @param innovation the number of the connection
     * @param enabled whether it is to be used
     * @throws IllegalArgumentException if there is no such connection
     */
    public void setEnabled(int innovation, boolean enabled) {
        checkOpen();
        int position = connection(innovation);
        connections.set(position, Mutation.withEnabled(connections.get(position), enabled));
    }

    /**
     * Says whether a connection can be added: both nodes exist, they aren't connected in this direction yet, not even by a
     * disabled connection, and the target is a hidden or output node. Without memory, the source must also not be an output,
     * and the connection must not close a loop, counting disabled ones too.
     *
     * @param source the id of the node it would start at
     * @param target the id of the node it would lead into
     * @return whether {@link #addConnection} would accept it
     */
    public boolean canConnect(int source, int target) {
        checkOpen();
        int from = position(source);
        int to = position(target);
        // Inputs and the bias come first and take no incoming connections.
        return from >= 0 && to > settings.inputs() && !mutation.forbidden(nodes, connections)[to].get(from);
    }

    /**
     * Adds an enabled connection. It gets the number that the same connection has in other genomes, or a new one.
     *
     * @param source the id of the node it starts at
     * @param target the id of the node it leads into
     * @param weight its weight, finite; beyond the {@linkplain Settings#weightLimit() weight limit}, the limit is used
     * @return the number of the connection
     * @throws IllegalArgumentException if {@link #canConnect} is false or the weight is not finite
     */
    public int addConnection(int source, int target, double weight) {
        checkOpen();
        double limited = limited(weight);
        if (!canConnect(source, target)) {
            throw new IllegalArgumentException("a connection from node " + source + " to node " + target
                    + " can't be added; canConnect says whether one can");
        }
        int innovation = history.connection(source, target);
        connections.add(new ConnectionGene(innovation, source, target, limited, true));
        return innovation;
    }

    /**
     * Removes a connection, if the genome has it. Hidden nodes that then lead to no other node go too, with the connections
     * into them, until there are none; this makes no difference to the outputs. So one call can remove several connections. As
     * one that is gone already is no error, you can go through {@link #connections} and remove some of them.
     *
     * @param innovation the number of the connection
     * @return whether the genome had it
     */
    public boolean removeConnection(int innovation) {
        checkOpen();
        int position = find(innovation);
        if (position < 0) {
            return false;
        }
        connections.remove(position);
        Mutation.removeDeadEnds(nodes, connections);
        return true;
    }

    /**
     * Puts a new hidden node into a connection. The connection is disabled, and two new ones lead over the node, the first
     * with weight 1 (or the weight limit, if smaller) and the second with the old weight.
     *
     * @param innovation the number of the connection, which must be enabled
     * @param activation the activation of the new node; it doesn't have to be one of the
     *        {@linkplain Settings#hiddenActivations() hidden activations}
     * @return the id of the new node
     * @throws IllegalArgumentException if there is no such connection, it is disabled, or the activation is {@code null}
     */
    public int splitConnection(int innovation, Activation activation) {
        checkOpen();
        checkActivation(activation);
        ConnectionGene split = connections.get(connection(innovation));
        if (!split.enabled()) {
            throw new IllegalArgumentException("connection " + innovation + " is disabled, so it can't be split");
        }
        return mutation.split(nodes, connections, split, () -> activation);
    }

    /**
     * Changes the activation of a node.
     *
     * @param node the id of a hidden or output node
     * @param activation the new activation; it doesn't have to be one of the
     *        {@linkplain Settings#hiddenActivations() hidden activations}
     * @throws IllegalArgumentException if there is no such hidden or output node, or the activation is {@code null}
     */
    public void setActivation(int node, Activation activation) {
        checkOpen();
        checkActivation(activation);
        int position = changeable(node);
        nodes.set(position, nodes.get(position).withActivation(activation));
    }

    /**
     * Changes how slowly a node forgets.
     *
     * @param node the id of a hidden or output node
     * @param keep the new {@linkplain NodeGene#keep() keep}, at least 0 and less than 1; beyond the
     *        {@linkplain Settings#keepLimit() keep limit}, the limit is used
     * @throws IllegalArgumentException if there is no such hidden or output node, the value is out of range, or it isn't 0
     *         and the genome has no memory
     */
    public void setKeep(int node, double keep) {
        checkOpen();
        int position = changeable(node);
        if (!(keep >= 0 && keep < 1)) {
            throw new IllegalArgumentException("keep must be at least 0 and less than 1: " + keep);
        }
        if (keep != 0 && !settings.brainKind().memory()) {
            throw new IllegalArgumentException("keep must be 0 without memory: " + keep);
        }
        nodes.set(position, nodes.get(position).withKeep(Math.min(keep, settings.keepLimit())));
    }

    private void checkOpen() {
        if (closed) {
            throw new IllegalStateException("this editor can't be used any more, because its mutation is over");
        }
    }

    private double limited(double weight) {
        if (!Double.isFinite(weight)) {
            throw new IllegalArgumentException("weight must be finite: " + weight);
        }
        return Math.clamp(weight, -settings.weightLimit(), settings.weightLimit());
    }

    private static void checkActivation(Activation activation) {
        if (activation == null) {
            throw new IllegalArgumentException("activation must not be null");
        }
    }

    /** {@return the position of the connection with this number, or -1 if there is none} */
    private int find(int innovation) {
        for (int i = 0; i < connections.size(); i++) {
            if (connections.get(i).innovation() == innovation) {
                return i;
            }
        }
        return -1;
    }

    /** {@return the position of the connection with this number, which must exist} */
    private int connection(int innovation) {
        int position = find(innovation);
        if (position < 0) {
            throw new IllegalArgumentException("the genome has no connection " + innovation);
        }
        return position;
    }

    /** {@return the position of the node with this id, or -1 if there is none} */
    private int position(int node) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id() == node) {
                return i;
            }
        }
        return -1;
    }

    /** {@return the position of the hidden or output node with this id} */
    private int changeable(int node) {
        int position = position(node);
        if (position < 0) {
            throw new IllegalArgumentException("the genome has no node " + node);
        }
        NodeType type = nodes.get(position).type();
        if (type != NodeType.HIDDEN && type != NodeType.OUTPUT) {
            throw new IllegalArgumentException("node " + node + " is neither a hidden nor an output node: " + type);
        }
        return position;
    }
}
