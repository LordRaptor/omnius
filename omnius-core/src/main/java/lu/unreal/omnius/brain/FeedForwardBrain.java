package lu.unreal.omnius.brain;

import lu.unreal.omnius.genome.Genome;

/** A brain without memory: every tick computes each node once, after all the nodes it depends on. */
final class FeedForwardBrain extends Brain {
    /** The computed nodes, each after its sources. */
    private final int[] order;

    FeedForwardBrain(Genome genome) {
        super(genome);
        order = dependencyOrder();
    }

    /**
     * Walks back from every node to its sources and lists a node once all of those are listed. The stack is kept
     * in an array, because a long chain of nodes would overflow the call stack.
     */
    private int[] dependencyOrder() {
        int size = values.length;
        int[] result = new int[size - firstComputed];
        int count = 0;
        boolean[] listed = new boolean[size];
        for (int i = 0; i < firstComputed; i++) {
            listed[i] = true;
        }
        // For each node, the first incoming connection that hasn't been looked at.
        int[] cursor = start.clone();
        int[] stack = new int[size];
        for (int root = firstComputed; root < size; root++) {
            if (listed[root]) {
                continue;
            }
            int depth = 0;
            stack[depth++] = root;
            while (depth > 0) {
                int node = stack[depth - 1];
                while (cursor[node] < start[node + 1] && listed[sources[cursor[node]]]) {
                    cursor[node]++;
                }
                if (cursor[node] < start[node + 1]) {
                    // There are no loops, so this source is not on the stack yet.
                    stack[depth++] = sources[cursor[node]];
                } else {
                    listed[node] = true;
                    result[count++] = node;
                    depth--;
                }
            }
        }
        return result;
    }

    @Override
    void run() {
        for (int node : order) {
            values[node] = compute(node);
        }
    }
}
