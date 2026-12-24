package lu.unreal.omnius.genome;

/** The role of a node in a network. */
public enum NodeType {
    /** Receives one value from outside on every tick. */
    INPUT,
    /** Always has the value 1. */
    BIAS,
    /** Gives one value back on every tick. */
    OUTPUT,
    /** A node that evolution added between others. */
    HIDDEN
}
