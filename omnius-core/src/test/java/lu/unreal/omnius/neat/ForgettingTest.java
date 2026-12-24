package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import org.junit.jupiter.api.Test;

class ForgettingTest {
    private static final Settings SETTINGS = Settings.builder(3, 2, BrainKind.withoutMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.6)
            .removeConnectionProbability(0.2)
            .build();

    private static Genome drift(Neat neat, int generations) {
        Genome genome = neat.newGenome();
        for (int i = 0; i < generations; i++) {
            genome = neat.mutate(genome);
        }
        return genome;
    }

    private static List<Genome> several(Neat neat, int count) {
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < count; i++) {
            genomes.add(drift(neat, 40));
        }
        return genomes;
    }

    private static int highestNumber(List<Genome> genomes) {
        return genomes.stream().flatMap(g -> g.connections().stream())
                .mapToInt(ConnectionGene::innovation).max().orElseThrow();
    }

    private static int highestId(List<Genome> genomes) {
        return genomes.stream().flatMap(g -> g.nodes().stream()).mapToInt(NodeGene::id).max().orElseThrow();
    }

    @Test
    void leavesTheLivingGenomesBreedingAsBefore() {
        var neat = Neat.create(SETTINGS, 1);
        var same = Neat.create(SETTINGS, 1);
        var genomes = several(neat, 20);
        several(same, 20);
        var living = genomes.subList(0, 5);

        neat.forgetExcept(living);

        for (Genome a : living) {
            for (Genome b : living) {
                assertEquals(same.crossover(a, b, Dominance.NEITHER), neat.crossover(a, b, Dominance.NEITHER));
                assertEquals(same.distance(a, b), neat.distance(a, b));
            }
        }
        // Mutation may number forgotten changes anew, so its results are not compared.
        for (Genome a : living) {
            for (Genome b : living) {
                neat.breed(a, b);
            }
            neat.mutate(a);
        }
    }

    @Test
    void rejectsForgottenGenomesButStillRunsThem() {
        var neat = Neat.create(SETTINGS, 2);
        var kept = drift(neat, 40);
        var forgotten = drift(neat, 40);

        neat.forgetExcept(List.of(kept));

        neat.mutate(kept);
        assertThrows(IllegalArgumentException.class, () -> neat.mutate(forgotten));
        assertThrows(IllegalArgumentException.class, () -> neat.crossover(kept, forgotten, Dominance.FIRST));
        assertThrows(IllegalArgumentException.class, () -> neat.breed(forgotten, kept));
        assertThrows(IllegalArgumentException.class, () -> neat.distance(kept, forgotten));
        assertEquals(2, Brain.of(forgotten).tick(new double[] {1, 2, 3}).length);
    }

    @Test
    void neverGivesANumberTwice() {
        var neat = Neat.create(SETTINGS, 3);
        var earlier = several(neat, 20);
        neat.forgetExcept(List.of());
        var later = several(neat, 20);

        int number = highestNumber(earlier);
        assertTrue(later.stream().flatMap(g -> g.connections().stream()).allMatch(c -> c.innovation() > number));
        int id = highestId(earlier);
        int firstHiddenId = 6;
        assertTrue(later.stream().flatMap(g -> g.nodes().stream())
                .allMatch(n -> n.id() < firstHiddenId || n.id() > id));
    }

    @Test
    void forgetsNothingIfAGenomeDoesNotBelongToThisRun() {
        var neat = Neat.create(SETTINGS, 4);
        var genome = drift(neat, 40);
        var stranger = drift(Neat.create(SETTINGS, 5), 40);

        var failure = assertThrows(IllegalArgumentException.class,
                () -> neat.forgetExcept(List.of(genome, stranger)));
        assertTrue(failure.getMessage().startsWith("living genome 1 "), failure.getMessage());
        assertThrows(IllegalArgumentException.class, () -> neat.forgetExcept(Arrays.asList(genome, null)));
        assertThrows(IllegalArgumentException.class, () -> neat.forgetExcept(null));
        neat.mutate(genome);
    }
}
