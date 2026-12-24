package lu.unreal.omnius.genome;

/** The function a node applies to the weighted sum of its incoming values. */
public enum Activation {
    /** {@code 1 / (1 + e^(-4.9x))}, the steep S-curve of the original NEAT, between 0 and 1. */
    STEEP_SIGMOID,
    /** The hyperbolic tangent, between -1 and 1. */
    TANH,
    /** {@code x} if it is positive, otherwise 0. */
    RELU,
    /** {@code x} itself. Input and bias nodes use this. */
    IDENTITY,
    /** The sine of {@code x}. */
    SINE,
    /** The bell curve {@code e^(-x²)}, between 0 and 1. */
    GAUSSIAN;

    /**
     * Applies the function.
     *
     * @param x the weighted sum
     * @return the node's value
     */
    public double apply(double x) {
        return switch (this) {
            case STEEP_SIGMOID -> 1 / (1 + Math.exp(-4.9 * x));
            case TANH -> Math.tanh(x);
            case RELU -> Math.max(0, x);
            case IDENTITY -> x;
            case SINE -> Math.sin(x);
            case GAUSSIAN -> Math.exp(-x * x);
        };
    }
}
