package lu.unreal.omnius.genome;

/**
 * One node of a network.
 *
 * @param id the number that identifies the node within its genome
 * @param type the role of the node
 * @param activation the function the node applies
 * @param origin the split that created a hidden node, {@code null} for every other type
 * @param keep how slowly the node forgets, at least 0 and less than 1. In every step, its value becomes
 *        {@code keep * old value + (1 - keep) * activation(sum)}. With 0 it forgets at once; with 0.99, a value has
 *        halved after about 69 steps. With several steps per tick, a node forgets faster per tick. Only hidden and
 *        output nodes of a genome with memory can have another value than 0
 */
public record NodeGene(int id, NodeType type, Activation activation, SplitOrigin origin, double keep) {
    /**
     * Checks that the id is not negative, that exactly the hidden nodes have an origin, and that {@code keep} is in its
     * range and 0 for inputs and the bias. A {@code keep} of -0.0 becomes 0.0.
     */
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
        // Written so that NaN is rejected too.
        if (!(keep >= 0 && keep < 1)) {
            throw new IllegalArgumentException("keep of node " + id + " must be at least 0 and less than 1: " + keep);
        }
        if (keep == 0) {
            // It may be -0.0, which a record doesn't consider equal to 0.0.
            keep = 0.0;
        } else if (type == NodeType.INPUT || type == NodeType.BIAS) {
            throw new IllegalArgumentException("keep of " + type + " node " + id + " must be 0: " + keep);
        }
    }

    /**
     * Creates a node that forgets at once, with a {@code keep} of 0. To change a copy of a node, use
     * {@link #withActivation} or {@link #withKeep} instead, which preserve the rest.
     *
     * @param id the number that identifies the node within its genome
     * @param type the role of the node
     * @param activation the function the node applies
     * @param origin the split that created a hidden node, {@code null} for every other type
     */
    public NodeGene(int id, NodeType type, Activation activation, SplitOrigin origin) {
        this(id, type, activation, origin, 0);
    }

    /**
     * Copies this node with another {@code keep}.
     *
     * @param keep how slowly the copy forgets
     * @return the copy
     * @throws IllegalArgumentException if this node can't have that value
     */
    public NodeGene withKeep(double keep) {
        return new NodeGene(id, type, activation, origin, keep);
    }

    /**
     * Copies this node with another activation.
     *
     * @param activation the function the copy applies
     * @return the copy
     * @throws IllegalArgumentException if the activation is {@code null}
     */
    public NodeGene withActivation(Activation activation) {
        return new NodeGene(id, type, activation, origin, keep);
    }
}
