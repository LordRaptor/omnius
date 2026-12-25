package lu.unreal.omnius.genome;

/**
 * One node of a network.
 *
 * @param id the number that identifies the node within its genome
 * @param type the role of the node
 * @param activation the function the node applies
 * @param origin the split that created a hidden node, {@code null} for every other type
 */
public record NodeGene(int id, NodeType type, Activation activation, SplitOrigin origin) {
    /** Checks that the id is not negative and that exactly the hidden nodes have an origin. */
    public NodeGene {
        if (id < 0) {
            throw new IllegalArgumentException("node id must not be negative: " + id);
        }
        if (type == null) {
            throw new IllegalArgumentException("type of node " + id + " must not be null");
        }
        if (activation == null) {
            throw new IllegalArgumentException("activation of node " + id + " must not be null");
        }
        if ((type == NodeType.HIDDEN) != (origin != null)) {
            throw new IllegalArgumentException("only hidden nodes have an origin, but " + type + " node " + id
                    + " has origin " + origin);
        }
    }
}
