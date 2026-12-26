package lu.unreal.omnius.neat;

/** Which connections a new genome starts with. */
public enum InitialConnections {
    /** A connection with a random weight from every input and the bias to every output. */
    ALL,
    /**
     * No connections but the {@linkplain Settings#randomInitialConnections() random ones}, if any; evolution has to
     * find the ones that are useful.
     */
    NONE
}
