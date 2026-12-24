package lu.unreal.omnius.training;

import java.util.List;
import lu.unreal.omnius.genome.Genome;

/**
 * What happened in one generation. It describes the genomes that were scored, not the ones bred from them.
 *
 * @param generation the number of the generation, starting with 0
 * @param genomes all genomes of the generation
 * @param scores the score of each genome, in the same order
 * @param species the species the genomes belong to, by id
 * @param best the genome with the highest score in this generation, the first one if there are several
 * @param bestScore the score of that genome
 * @param averageScore the average of all scores
 */
public record GenerationReport(int generation, List<Genome> genomes, List<Double> scores,
        List<SpeciesReport> species, Genome best, double bestScore, double averageScore) {
    /** Copies the lists, so that the report never changes. */
    public GenerationReport {
        genomes = copy(genomes, "genomes");
        scores = copy(scores, "scores");
        species = copy(species, "species");
        if (scores.size() != genomes.size()) {
            throw new IllegalArgumentException("scores must have one value for each of the " + genomes.size()
                    + " genomes: " + scores.size());
        }
        if (best == null) {
            throw new IllegalArgumentException("best must not be null");
        }
    }

    private static <T> List<T> copy(List<T> list, String name) {
        if (list == null || list.stream().anyMatch(element -> element == null)) {
            throw new IllegalArgumentException(name + " must not be or contain null: " + list);
        }
        return List.copyOf(list);
    }
}
