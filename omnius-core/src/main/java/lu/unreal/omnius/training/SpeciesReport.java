package lu.unreal.omnius.training;

/**
 * How one species did in one generation.
 *
 * @param id the number of the species, which it keeps as long as it lives
 * @param size the number of members
 * @param bestScore the highest score of a member in this generation
 * @param averageScore the average score of the members in this generation
 * @param generationsWithoutImprovement how many generations ago the species reached its best score ever, 0 if that
 *        was in this one
 */
public record SpeciesReport(int id, int size, double bestScore, double averageScore,
        int generationsWithoutImprovement) {
}
