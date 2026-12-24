package lu.unreal.omnius.genome;

/**
 * How the network of a genome runs.
 *
 * <p>Without memory, the network has no loops and one tick carries the inputs all the way to the outputs. With
 * memory, any connection is allowed, and each step uses the values of the step before, so a signal moves one
 * connection per step.
 *
 * @param memory whether values last from one tick to the next
 * @param stepsPerTick how many steps one tick takes; always 1 without memory
 */
public record BrainKind(boolean memory, int stepsPerTick) {
    /** Checks the number of steps. */
    public BrainKind {
        if (stepsPerTick < 1) {
            throw new IllegalArgumentException("stepsPerTick must be at least 1: " + stepsPerTick);
        }
        if (!memory && stepsPerTick != 1) {
            throw new IllegalArgumentException("stepsPerTick must be 1 without memory: " + stepsPerTick);
        }
    }

    /**
     * A network without loops, whose outputs depend only on the current inputs.
     *
     * @return the kind
     */
    public static BrainKind withoutMemory() {
        return new BrainKind(false, 1);
    }

    /**
     * A network with memory that takes one step per tick.
     *
     * @return the kind
     */
    public static BrainKind withMemory() {
        return withMemory(1);
    }

    /**
     * A network with memory.
     *
     * @param stepsPerTick how many steps one tick takes, at least 1
     * @return the kind
     */
    public static BrainKind withMemory(int stepsPerTick) {
        return new BrainKind(true, stepsPerTick);
    }
}
