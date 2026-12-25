package lu.unreal.omnius.neat;

import java.util.List;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;

/** The compatibility distance of the NEAT paper. Genomes must use the numbers of one history. */
final class Distance {
    private Distance() {
    }

    /** Takes time in proportion to the number of connections, and gives the same bits in either order. */
    static double between(Settings settings, Genome a, Genome b) {
        List<ConnectionGene> first = a.connections();
        List<ConnectionGene> second = b.connections();
        int i = 0;
        int j = 0;
        int matching = 0;
        int disjoint = 0;
        double difference = 0;
        while (i < first.size() && j < second.size()) {
            ConnectionGene one = first.get(i);
            ConnectionGene other = second.get(j);
            if (one.innovation() == other.innovation()) {
                matching++;
                difference += Math.abs(one.weight() - other.weight());
                i++;
                j++;
            } else {
                disjoint++;
                if (one.innovation() < other.innovation()) {
                    i++;
                } else {
                    j++;
                }
            }
        }
        // One list is used up, so what is left of the other has higher numbers than all of it.
        int excess = first.size() - i + second.size() - j;
        int larger = Math.max(first.size(), second.size());
        double size = larger < settings.smallGenomeSize() ? 1 : Math.max(1, larger);
        double weights = matching == 0 ? 0 : difference / matching;
        return settings.excessCoefficient() * excess / size
                + settings.disjointCoefficient() * disjoint / size
                + settings.weightCoefficient() * weights;
    }
}
