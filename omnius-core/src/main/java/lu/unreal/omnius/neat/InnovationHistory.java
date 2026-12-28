package lu.unreal.omnius.neat;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * Remembers the number of every structural change of one run, so that genomes which make the same change share it.
 * The two maps and the two counters are all of its state. A number is never given twice.
 *
 * <p>A history made {@linkplain #of from genomes} can know hidden nodes that split a connection it doesn't know, because no
 * genome has that any more. The number of that connection is not given again either, so its nodes can't be mistaken for others.
 *
 * <p>{@link #isConnection} and {@link #isNode} only read, so that several threads can compare genomes at the same time.
 * The maps must therefore stay in insertion order: one in access order changes when it is read.
 */
final class InnovationHistory {
    private record Ends(int source, int target) {
    }

    private final Map<Ends, Integer> connections = new LinkedHashMap<>();
    private final Map<SplitOrigin, Integer> nodes = new LinkedHashMap<>();
    private int nextConnection;
    private int nextNode;

    InnovationHistory(int firstHiddenId) {
        this(0, firstHiddenId);
    }

    InnovationHistory(int nextConnection, int nextNode) {
        this.nextConnection = nextConnection;
        this.nextNode = nextNode;
    }

    /**
     * Collects the numbers in genomes that another history gave.
     *
     * @throws IllegalArgumentException if the genomes contradict each other, so that they can't be from one history
     */
    static InnovationHistory of(List<Genome> genomes, int firstHiddenId) {
        var history = new InnovationHistory(firstHiddenId);
        var ends = new HashMap<Integer, Ends>();
        var origins = new HashMap<Integer, SplitOrigin>();
        for (int i = 0; i < genomes.size(); i++) {
            for (ConnectionGene connection : genomes.get(i).connections()) {
                int number = connection.innovation();
                var own = new Ends(connection.source(), connection.target());
                Ends sameNumber = ends.putIfAbsent(number, own);
                Integer sameEnds = history.connections.putIfAbsent(own, number);
                if (sameNumber != null && !sameNumber.equals(own) || sameEnds != null && sameEnds != number) {
                    throw contradiction(i, connection);
                }
                history.nextConnection = Math.max(history.nextConnection, afterGiven(number));
            }
            for (NodeGene node : genomes.get(i).nodes()) {
                if (node.type() != NodeType.HIDDEN) {
                    continue;
                }
                SplitOrigin sameId = origins.putIfAbsent(node.id(), node.origin());
                Integer sameOrigin = history.nodes.putIfAbsent(node.origin(), node.id());
                if (sameId != null && !sameId.equals(node.origin()) || sameOrigin != null && sameOrigin != node.id()) {
                    throw contradiction(i, node);
                }
                history.nextNode = Math.max(history.nextNode, afterGiven(node.id()));
                history.nextConnection = Math.max(history.nextConnection, afterGiven(node.origin().connection()));
            }
        }
        return history;
    }

    private static IllegalArgumentException contradiction(int genome, Object gene) {
        return new IllegalArgumentException("genome " + genome + " uses a number differently than one before it, so they "
                + "are not from the same Neat, or it had forgotten numbers in between: " + gene);
    }

    private static int afterGiven(int number) {
        if (number == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("a genome has the number " + number + ", which is too high");
        }
        return number + 1;
    }

    /** {@return whether a hidden node split a connection that this history doesn't know} */
    boolean hasUnknownSplits() {
        var numbers = new HashSet<>(connections.values());
        return nodes.keySet().stream().anyMatch(origin -> !numbers.contains(origin.connection()));
    }

    /** Reads what {@link #write} wrote, and checks that no number is used twice, too high or missing. */
    static InnovationHistory read(SavedObject saved, int inputs, int firstHiddenId) {
        var history = new InnovationHistory(saved.integer("nextInnovation"), saved.integer("nextNodeId"));
        if (history.nextNode < firstHiddenId) {
            throw saved.invalid("nextNodeId must be at least " + firstHiddenId + ": " + history.nextNode);
        }
        var numbers = new HashSet<Integer>();
        saved.objects("connections", connection -> {
            int number = connection.integer("innovation");
            var ends = new Ends(connection.integer("source"), connection.integer("target"));
            if (number < 0 || number >= history.nextConnection) {
                throw saved.invalid("connection number " + number + " is not between 0 and nextInnovation, "
                        + history.nextConnection);
            }
            if (!numbers.add(number)) {
                throw saved.invalid("connection number " + number + " is used twice in the history");
            }
            if (history.connections.put(ends, number) != null) {
                throw saved.invalid("the history has two connections from node " + ends.source + " to node "
                        + ends.target);
            }
            return number;
        });
        var ids = new HashSet<Integer>();
        saved.objects("hiddenNodes", node -> {
            int id = node.integer("id");
            SavedObject split = node.object("origin");
            var origin = new SplitOrigin(split.integer("connection"), split.integer("occurrence"));
            if (id < firstHiddenId || id >= history.nextNode) {
                throw saved.invalid("hidden node id " + id + " is not between " + firstHiddenId + " and nextNodeId, "
                        + history.nextNode);
            }
            if (!ids.add(id)) {
                throw saved.invalid("hidden node id " + id + " is used twice in the history");
            }
            if (history.nodes.put(origin, id) != null) {
                throw saved.invalid("the history has two hidden nodes with the origin " + origin);
            }
            if (origin.connection() >= history.nextConnection) {
                throw saved.invalid("hidden node " + id + " splits connection " + origin.connection()
                        + ", which is not below nextInnovation, " + history.nextConnection);
            }
            // Versions 1 to 5 knew no history that was made from genomes.
            if (saved.version() < 6 && !numbers.contains(origin.connection())) {
                throw saved.invalid("hidden node " + id + " splits connection " + origin.connection()
                        + ", which is missing in the history");
            }
            return id;
        });
        for (Ends ends : history.connections.keySet()) {
            // The bias has the id after the inputs.
            if (ends.target <= inputs) {
                throw saved.invalid("the history has a connection into node " + ends.target
                        + ", which is an input or the bias");
            }
            // The inputs, the bias and the outputs always exist.
            for (int id : new int[] {ends.source, ends.target}) {
                if (id < 0 || id >= firstHiddenId && !ids.contains(id)) {
                    throw saved.invalid("the history has a connection of node " + id + ", which is missing");
                }
            }
        }
        return history;
    }

    void write(SaveWriter out) {
        out.integer("nextInnovation", nextConnection);
        out.integer("nextNodeId", nextNode);
        out.objects("connections", connections.entrySet(), (connection, entry) -> {
            connection.integer("innovation", entry.getValue());
            connection.integer("source", entry.getKey().source);
            connection.integer("target", entry.getKey().target);
        });
        out.objects("hiddenNodes", nodes.entrySet(), (node, entry) -> {
            node.integer("id", entry.getValue());
            node.object("origin", split -> {
                split.integer("connection", entry.getKey().connection());
                split.integer("occurrence", entry.getKey().occurrence());
            });
        });
    }

    /** {@return the innovation number of the connection between two nodes, a new one if it has none} */
    int connection(int source, int target) {
        var ends = new Ends(source, target);
        Integer number = connections.get(ends);
        if (number == null) {
            number = nextConnection;
            nextConnection = after(number, "connection numbers");
            connections.put(ends, number);
        }
        return number;
    }

    /** {@return whether this history gave the connection between these nodes this number} */
    boolean isConnection(int number, int source, int target) {
        return Integer.valueOf(number).equals(connections.get(new Ends(source, target)));
    }

    /** {@return whether this history gave the hidden node of this origin this id} */
    boolean isNode(int id, SplitOrigin origin) {
        return Integer.valueOf(id).equals(nodes.get(origin));
    }

    /** {@return the id of the hidden node of this origin, a new one if it has none} */
    int node(SplitOrigin origin) {
        Integer id = nodes.get(origin);
        if (id == null) {
            id = nextNode;
            nextNode = after(id, "hidden node ids");
            nodes.put(origin, id);
        }
        return id;
    }

    /**
     * Drops the entries that are not listed. Kept in any case are those that say how a listed node came about: its
     * split connection if it is known, and the hidden nodes at the ends of that, with their split connections and so on. The
     * counters stay, so no number is given twice.
     */
    void forgetExcept(Set<Integer> usedConnections, Set<SplitOrigin> usedNodes) {
        var ends = new HashMap<Integer, Ends>();
        connections.forEach((connectionEnds, number) -> ends.put(number, connectionEnds));
        var origins = new HashMap<Integer, SplitOrigin>();
        nodes.forEach((origin, id) -> origins.put(id, origin));

        var keptConnections = new HashSet<>(usedConnections);
        var keptNodes = new HashSet<SplitOrigin>();
        var open = new ArrayDeque<>(usedNodes);
        while (!open.isEmpty()) {
            SplitOrigin origin = open.remove();
            if (keptNodes.add(origin)) {
                keptConnections.add(origin.connection());
                Ends split = ends.get(origin.connection());
                if (split == null) {
                    continue;
                }
                for (int id : new int[] {split.source(), split.target()}) {
                    if (origins.containsKey(id)) {
                        open.add(origins.get(id));
                    }
                }
            }
        }
        connections.values().retainAll(keptConnections);
        nodes.keySet().retainAll(keptNodes);
    }

    /** Integer.MAX_VALUE stays unused, so that "one past the highest number" is still an int. */
    private static int after(int number, String name) {
        if (number == Integer.MAX_VALUE) {
            throw new IllegalStateException("there are no " + name + " left");
        }
        return number + 1;
    }
}
