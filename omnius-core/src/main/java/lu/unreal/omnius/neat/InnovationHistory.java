package lu.unreal.omnius.neat;

import java.util.LinkedHashMap;
import java.util.Map;
import lu.unreal.omnius.genome.SplitOrigin;

/**
 * Remembers the number of every structural change of one run, so that genomes which make the same change share it.
 * The two maps and the two counters are all of its state. A number is never given twice.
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

    /** Integer.MAX_VALUE stays unused, so that "one past the highest number" is still an int. */
    private static int after(int number, String name) {
        if (number == Integer.MAX_VALUE) {
            throw new IllegalStateException("there are no " + name + " left");
        }
        return number + 1;
    }
}
