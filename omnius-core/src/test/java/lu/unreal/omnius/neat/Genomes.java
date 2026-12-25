package lu.unreal.omnius.neat;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;

/** Builds variations of genomes by hand, which keeps the numbers of the run that made them. */
final class Genomes {
    private Genomes() {
    }

    /** {@return the genome with only the connections of these numbers} */
    static Genome only(Genome genome, int... numbers) {
        return Genome.of(genome.brainKind(), genome.nodes(), genome.connections().stream()
                .filter(c -> Arrays.stream(numbers).anyMatch(n -> n == c.innovation()))
                .toList());
    }

    /** {@return the genome with these weights and enabled flags for its connections, in their order} */
    static Genome genes(Genome genome, boolean enabled, double... weights) {
        List<ConnectionGene> connections = genome.connections();
        var changed = IntStream.range(0, connections.size()).mapToObj(i -> {
            ConnectionGene c = connections.get(i);
            return new ConnectionGene(c.innovation(), c.source(), c.target(), weights[i], enabled);
        }).toList();
        return Genome.of(genome.brainKind(), genome.nodes(), changed);
    }
}
