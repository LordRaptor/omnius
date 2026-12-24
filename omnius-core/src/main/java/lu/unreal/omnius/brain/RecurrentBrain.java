package lu.unreal.omnius.brain;

import lu.unreal.omnius.genome.Genome;

/** A brain with memory: each step computes all nodes at once from the values of the step before. */
final class RecurrentBrain extends Brain {
    private final int steps;
    /** Holds the new values until every node has been computed. */
    private final double[] next;

    RecurrentBrain(Genome genome) {
        super(genome);
        steps = genome.brainKind().stepsPerTick();
        next = new double[values.length];
    }

    @Override
    void run() {
        for (int step = 0; step < steps; step++) {
            for (int node = firstComputed; node < values.length; node++) {
                next[node] = compute(node);
            }
            System.arraycopy(next, firstComputed, values, firstComputed, values.length - firstComputed);
        }
    }
}
