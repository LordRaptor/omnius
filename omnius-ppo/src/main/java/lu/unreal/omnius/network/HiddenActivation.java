package lu.unreal.omnius.network;

/** What a hidden node makes of the sum of its inputs. Outputs return their sum unchanged. */
public enum HiddenActivation {
    /** Between -1 and 1. The usual choice for small networks that learn to act. */
    TANH,
    /** The sum itself, or 0 if it is negative. Faster than {@link #TANH}. */
    RELU
}
