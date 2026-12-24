package lu.unreal.omnius.neat;

/** Which parent of a crossover passes on the genes that only one of them has. */
public enum Dominance {
    /** The first parent: the child has its nodes and connections. */
    FIRST,
    /** The second parent: the child has its nodes and connections. */
    SECOND,
    /** Neither: each gene that only one parent has is inherited with probability 0.5. */
    NEITHER
}
