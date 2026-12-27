package lu.unreal.omnius.species;

/**
 * Lets a {@link Speciation} tell genomes apart by what they do, and not only by their genes. The distance of two genomes
 * is then their {@linkplain lu.unreal.omnius.neat.Neat#distance distance} by genes, plus the weight times the mean
 * absolute difference of their {@linkplain Behaviour#signature signatures}. So two strategies can live on in species of
 * their own even if their genomes are alike.
 *
 * <p>Choose the weight along with the {@linkplain lu.unreal.omnius.neat.Settings#compatibilityThreshold() threshold}. If
 * all numbers in the signatures are between 0 and 1, the behaviour adds at most the weight. If they are between -1 and 1,
 * like the outputs of {@link lu.unreal.omnius.genome.Activation#TANH}, it adds at most twice the weight. If that is below
 * the threshold, the behaviour never separates two genomes on its own. A threshold that follows a {@linkplain
 * SpeciationSettings#targetSpecies() wanted number of species} can rise above any weight. It then still decides which
 * genomes are separated first, but not that they are.
 *
 * <p>Instances never change, but the function may use things that do; see {@link Behaviour}.
 */
public final class BehaviourDistance {
    private static final BehaviourDistance NONE = new BehaviourDistance(null, 0);

    /** Never called if the weight is 0, and {@code null} for {@link #NONE}. */
    private final Behaviour behaviour;
    private final double weight;

    private BehaviourDistance(Behaviour behaviour, double weight) {
        this.behaviour = behaviour;
        this.weight = weight;
    }

    /**
     * Compares genomes by behaviour, too.
     *
     * @param behaviour gives the signature of a genome
     * @param weight how much a mean difference of 1 adds to the distance, 0 or more. With 0, the behaviour doesn't count,
     *        as with {@link #none()}, and the function is never called. With a {@linkplain SpeciationSettings#targetSpecies()
     *        wanted number of species}, the threshold can rise above what the behaviour adds, and genomes that behave
     *        differently share a species again; a higher weight makes that less likely
     * @return the distance
     * @throws IllegalArgumentException if the behaviour is {@code null}, or the weight is negative or not finite
     */
    public static BehaviourDistance of(Behaviour behaviour, double weight) {
        if (behaviour == null) {
            throw new IllegalArgumentException("behaviour must not be null");
        }
        if (!(weight >= 0 && Double.isFinite(weight))) {
            throw new IllegalArgumentException("weight must be at least 0 and finite: " + weight);
        }
        // Turns -0.0 into 0.0.
        return new BehaviourDistance(behaviour, weight + 0.0);
    }

    /** {@return the default, with which only the genes count} */
    public static BehaviourDistance none() {
        return NONE;
    }

    /** {@return how much a mean difference of 1 adds to the distance, or 0 if the behaviour doesn't count} */
    public double weight() {
        return weight;
    }

    /** {@return whether the behaviour counts} */
    boolean counts() {
        return weight > 0;
    }

    Behaviour behaviour() {
        return behaviour;
    }

    /**
     * {@return what the behaviour adds to the distance of two genomes, the same in either order} Values that are too
     * large for a double give infinity, but equal signatures always give 0.
     */
    double between(double[] a, double[] b) {
        if (!counts()) {
            return 0;
        }
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += Math.abs(a[i] - b[i]);
        }
        return weight * (sum / a.length);
    }
}
