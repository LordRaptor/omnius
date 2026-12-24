package lu.unreal.omnius.neat;

/** Makes the random changes to genomes. */
final class Mutation {
    /** New weights are spread evenly between minus and plus this, or the weight limit if that is smaller. */
    private static final double NEW_WEIGHT_RANGE = 2;

    private final Settings settings;
    private final SeededRandom random;

    Mutation(Settings settings, SeededRandom random) {
        this.settings = settings;
        this.random = random;
    }

    /** {@return a weight for a new connection, or to replace one with} */
    double newWeight() {
        double range = Math.min(NEW_WEIGHT_RANGE, settings.weightLimit());
        return (2 * random.nextDouble() - 1) * range;
    }
}
