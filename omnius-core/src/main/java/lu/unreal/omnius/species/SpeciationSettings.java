package lu.unreal.omnius.species;

/**
 * How a {@link Speciation} adjusts its threshold, the distance within which genomes belong to one species. It
 * starts at the {@linkplain lu.unreal.omnius.neat.Settings#compatibilityThreshold() compatibility threshold} of the
 * run and can follow a wanted number of species: after each {@link Speciation#assign} it moves one step up if there
 * are more species than that, which merges species, and one step down if there are fewer, which splits them.
 *
 * @param targetSpecies the wanted number of species, or 0 to keep the threshold fixed
 * @param thresholdStep how far the threshold moves at once; unused if it is fixed
 * @param minimumThreshold the threshold never moves below this; unused if it is fixed
 */
public record SpeciationSettings(int targetSpecies, double thresholdStep, double minimumThreshold) {
    /** Checks that no value is negative or infinite. */
    public SpeciationSettings {
        if (targetSpecies < 0) {
            throw new IllegalArgumentException("targetSpecies must not be negative: " + targetSpecies);
        }
        check(thresholdStep, "thresholdStep");
        check(minimumThreshold, "minimumThreshold");
    }

    /** {@return settings that keep the threshold fixed} */
    public static SpeciationSettings fixed() {
        return new SpeciationSettings(0, 0, 0);
    }

    /**
     * Settings that move the threshold towards a number of species, in steps of 0.3 and never below 0.3.
     *
     * @param target the wanted number of species; 0 keeps the threshold fixed
     * @return the settings
     * @throws IllegalArgumentException if the target is negative
     */
    public static SpeciationSettings towards(int target) {
        return new SpeciationSettings(target, 0.3, 0.3);
    }

    private static void check(double value, String name) {
        if (!(value >= 0 && Double.isFinite(value))) {
            throw new IllegalArgumentException(name + " must be at least 0 and finite: " + value);
        }
    }
}
