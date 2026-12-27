package lu.unreal.omnius.brain;

import java.util.Arrays;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;

/** A brain with memory: each step computes all nodes at once from the values of the step before. */
final class RecurrentBrain extends Brain {
    private final int steps;
    /** Holds the new values until every node has been computed. */
    private final double[] next;
    /** How slowly each node forgets, or {@code null} if all of them forget at once. */
    private final double[] keep;

    RecurrentBrain(Genome genome) {
        super(genome);
        steps = genome.brainKind().stepsPerTick();
        next = new double[values.length];
        double[] keeps = genome.nodes().stream().mapToDouble(NodeGene::keep).toArray();
        keep = Arrays.stream(keeps).allMatch(k -> k == 0) ? null : keeps;
    }

    @Override
    void run() {
        for (int step = 0; step < steps; step++) {
            if (keep == null) {
                for (int node = firstComputed; node < values.length; node++) {
                    next[node] = compute(node);
                }
            } else {
                for (int node = firstComputed; node < values.length; node++) {
                    next[node] = keep[node] == 0 ? compute(node) : blend(keep[node], values[node], compute(node));
                }
            }
            System.arraycopy(next, firstComputed, values, firstComputed, values.length - firstComputed);
        }
    }

    private static double blend(double keep, double old, double computed) {
        // Rounding could take the result a little past the two values, and so past the limit of all values.
        return Math.clamp(keep * old + (1 - keep) * computed, Math.min(old, computed), Math.max(old, computed));
    }
}
