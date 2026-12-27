package lu.unreal.omnius.species;

import java.util.HashMap;
import java.util.Map;
import lu.unreal.omnius.genome.Genome;

/** The signatures that are compared with each other, such as those of one assignment. Each genome is asked for once. */
final class Signatures {
    private static final double[] NONE = {};

    private final BehaviourDistance distance;
    private final Map<Genome, double[]> known = new HashMap<>();
    /** The name and the length of the first signature, which the others must match. */
    private String firstName;
    private int length;

    Signatures(BehaviourDistance distance) {
        this.distance = distance;
    }

    /**
     * {@return the signature of a genome, an empty one if the behaviour does not count}
     *
     * @param name says in messages which genome it is
     * @throws IllegalArgumentException if the signature is not valid; exceptions of the function are passed on
     */
    double[] of(Genome genome, String name) {
        if (!distance.counts()) {
            return NONE;
        }
        double[] signature = known.get(genome);
        if (signature == null) {
            signature = checked(distance.behaviour().signature(genome), name);
            known.put(genome, signature);
        }
        return signature;
    }

    /** {@return a copy, as the function may use its array again} */
    private double[] checked(double[] given, String name) {
        if (given == null) {
            throw new IllegalArgumentException("the behaviour signature of " + name + " must not be null");
        }
        double[] signature = given.clone();
        if (signature.length == 0) {
            throw new IllegalArgumentException("the behaviour signature of " + name + " must not be empty");
        }
        if (firstName == null) {
            firstName = name;
            length = signature.length;
        }
        if (signature.length != length) {
            throw new IllegalArgumentException("all behaviour signatures must have the same length, but that of "
                    + firstName + " has " + length + " and that of " + name + " has " + signature.length);
        }
        for (int i = 0; i < length; i++) {
            if (!Double.isFinite(signature[i])) {
                throw new IllegalArgumentException("the behaviour signature of " + name + " must be finite, but value "
                        + i + " is " + signature[i]);
            }
        }
        return signature;
    }
}
