package lu.unreal.omnius.genome;

/**
 * A weighted link that carries the value of one node to another.
 *
 * @param innovation the number of this structural change; genomes that made the same change share it
 * @param source the id of the node the value comes from
 * @param target the id of the node the value goes to
 * @param weight the factor the value is multiplied with
 * @param enabled whether the connection is used; a disabled one carries nothing
 */
public record ConnectionGene(int innovation, int source, int target, double weight, boolean enabled) {
    /** Checks that no number is negative and that the weight is finite. */
    public ConnectionGene {
        if (innovation < 0) {
            throw new IllegalArgumentException("innovation must not be negative: " + innovation);
        }
        if (source < 0 || target < 0) {
            throw new IllegalArgumentException("node ids of connection " + innovation + " must not be negative: "
                    + source + " to " + target);
        }
        if (!Double.isFinite(weight)) {
            throw new IllegalArgumentException("weight of connection " + innovation + " must be finite: " + weight);
        }
    }
}
