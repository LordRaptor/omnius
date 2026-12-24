package lu.unreal.omnius.neat;

import java.util.LinkedHashMap;
import java.util.Map;
import lu.unreal.omnius.genome.SplitOrigin;

/**
 * Remembers the number of every structural change of one run, so that genomes which make the same change share it.
 * The two maps are all of its state; the next number of each kind follows from their sizes.
 */
final class InnovationHistory {
    private record Ends(int source, int target) {
    }

    private final Map<Ends, Integer> connections = new LinkedHashMap<>();
    private final Map<SplitOrigin, Integer> nodes = new LinkedHashMap<>();
    private final int firstHiddenId;

    InnovationHistory(int firstHiddenId) {
        this.firstHiddenId = firstHiddenId;
    }

    /** {@return the innovation number of the connection between two nodes, a new one if it never existed} */
    int connection(int source, int target) {
        // A map can't hold more entries than there are int values, so the size is the next free number.
        return connections.computeIfAbsent(new Ends(source, target), ends -> connections.size());
    }

    /** {@return whether this history gave the connection between these nodes this number} */
    boolean isConnection(int number, int source, int target) {
        return Integer.valueOf(number).equals(connections.get(new Ends(source, target)));
    }

    /** {@return whether this history gave the hidden node of this origin this id} */
    boolean isNode(int id, SplitOrigin origin) {
        return Integer.valueOf(id).equals(nodes.get(origin));
    }

    /** {@return the id of the hidden node of this origin, a new one if it never existed} */
    int node(SplitOrigin origin) {
        Integer id = nodes.get(origin);
        if (id == null) {
            long next = (long) firstHiddenId + nodes.size();
            // Integer.MAX_VALUE stays unused, so that "one past the highest id" is still an int.
            if (next >= Integer.MAX_VALUE) {
                throw new IllegalStateException("there are no hidden node ids left");
            }
            id = (int) next;
            nodes.put(origin, id);
        }
        return id;
    }
}
