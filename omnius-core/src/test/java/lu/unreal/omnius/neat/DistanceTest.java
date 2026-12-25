package lu.unreal.omnius.neat;

import static lu.unreal.omnius.neat.Genomes.genes;
import static lu.unreal.omnius.neat.Genomes.only;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import org.junit.jupiter.api.Test;

class DistanceTest {
    private static Settings.Builder settings(int inputs) {
        return Settings.builder(inputs, 1, BrainKind.withoutMemory());
    }

    private static int[] first(int count) {
        return IntStream.range(0, count).toArray();
    }

    @Test
    void countsExcessGenes() {
        var neat = Neat.create(settings(3).excessCoefficient(2).disjointCoefficient(7).build(), 1);
        var all = neat.newGenome();
        // Numbers 2 and 3 are above the highest number of the other genome.
        assertEquals(4, neat.distance(all, only(all, 0, 1)));
        assertEquals(4, neat.distance(only(all, 0, 1), all));
    }

    @Test
    void countsDisjointGenes() {
        var neat = Neat.create(settings(3).excessCoefficient(7).disjointCoefficient(3).build(), 1);
        var all = neat.newGenome();
        assertEquals(3, neat.distance(all, only(all, 0, 2, 3)));
    }

    @Test
    void averagesTheWeightDifferencesOfMatchingGenesEvenDisabledOnes() {
        var neat = Neat.create(settings(3).build(), 1);
        var base = neat.newGenome();
        var a = genes(base, true, 1, 1, 1, 1);
        var b = genes(base, false, 1.5, 0, 1, 0.5);
        assertEquals(0.4 * 0.5, neat.distance(a, b), 1e-15);
        var other = Neat.create(settings(3).weightCoefficient(2).build(), 1);
        other.newGenome();
        assertEquals(1, other.distance(a, b), 1e-15);
    }

    @Test
    void hasNoWeightTermWithoutMatchingGenes() {
        var neat = Neat.create(settings(3).excessCoefficient(10).disjointCoefficient(1).build(), 1);
        var all = neat.newGenome();
        assertEquals(22, neat.distance(only(all, 0, 1), only(all, 2, 3)));
    }

    @Test
    void treatsEveryGeneAsExcessAgainstAGenomeWithoutConnections() {
        var neat = Neat.create(settings(3).disjointCoefficient(10).build(), 1);
        var all = neat.newGenome();
        assertEquals(4, neat.distance(only(all), all));
        assertEquals(0, neat.distance(only(all), only(all)));
        var unscaled = Neat.create(settings(3).smallGenomeSize(0).build(), 1);
        var other = unscaled.newGenome();
        assertEquals(1, unscaled.distance(only(other), other));
        assertEquals(0, unscaled.distance(only(other), only(other)));
    }

    @Test
    void dividesByTheLargerSizeUnlessBothAreSmall() {
        var neat = Neat.create(settings(25).build(), 1);
        var all = neat.newGenome();
        assertEquals(1.0 / 26, neat.distance(all, only(all, IntStream.range(0, 26).filter(n -> n != 3).toArray())));
        // 20 genes are no longer small, even if the other genome is.
        assertEquals(1.0 / 20, neat.distance(only(all, first(20)), only(all, first(19))));
        assertEquals(1, neat.distance(only(all, first(19)), only(all, first(18))));
    }

    @Test
    void isZeroToItselfAndExactlySymmetric() {
        var neat = Neat.create(settings(3).addNodeProbability(0.5).addConnectionProbability(0.5).build(), 2);
        var genomes = new ArrayList<Genome>();
        Genome genome = neat.newGenome();
        for (int i = 0; i < 100; i++) {
            genome = neat.mutate(i % 10 == 0 ? neat.newGenome() : genome);
            genomes.add(genome);
        }
        for (Genome a : genomes) {
            assertEquals(0, neat.distance(a, a));
            for (Genome b : genomes) {
                assertEquals(neat.distance(a, b), neat.distance(b, a));
            }
        }
    }

    @Test
    void manyThreadsCanCompareAtTheSameTime() throws Exception {
        var neat = Neat.create(settings(5).addNodeProbability(0.5).addConnectionProbability(0.5).build(), 3);
        var genomes = new ArrayList<Genome>();
        Genome genome = neat.newGenome();
        for (int i = 0; i < 150; i++) {
            genome = neat.mutate(genome);
            genomes.add(genome);
        }
        double[] expected = distances(neat, genomes);
        String state = neat.toJson();
        int threads = 8;
        var start = new CyclicBarrier(threads);
        try (var pool = Executors.newFixedThreadPool(threads)) {
            var results = new ArrayList<Future<double[]>>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return distances(neat, genomes);
                }));
            }
            for (var result : results) {
                assertArrayEquals(expected, result.get());
            }
        }
        assertEquals(state, neat.toJson());
    }

    /** The distances of all pairs. */
    private static double[] distances(Neat neat, List<Genome> genomes) {
        return genomes.stream().flatMapToDouble(a -> genomes.stream().mapToDouble(b -> neat.distance(a, b))).toArray();
    }

    @Test
    void callsGenomesBelowTheThresholdCompatible() {
        var neat = Neat.create(settings(3).compatibilityThreshold(2).build(), 1);
        var all = neat.newGenome();
        assertTrue(neat.compatible(all, only(all, 0, 1, 2)));
        assertFalse(neat.compatible(all, only(all, 0, 1)));
    }

    @Test
    void rejectsNull() {
        var neat = Neat.create(settings(3).build(), 1);
        var genome = neat.newGenome();
        assertThrows(IllegalArgumentException.class, () -> neat.distance(null, genome));
        assertThrows(IllegalArgumentException.class, () -> neat.distance(genome, null));
        assertThrows(IllegalArgumentException.class, () -> neat.compatible(null, genome));
    }
}
