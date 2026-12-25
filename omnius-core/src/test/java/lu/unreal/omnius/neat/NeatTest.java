package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import org.junit.jupiter.api.Test;

class NeatTest {
    private static Settings.Builder shape(int inputs, int outputs) {
        return Settings.builder(inputs, outputs, BrainKind.withoutMemory());
    }

    @Test
    void createsGenomesWithEveryInputAndTheBiasConnectedToEveryOutput() {
        var settings = shape(2, 2).outputActivation(Activation.TANH).build();
        var neat = Neat.create(settings, 5);
        var genome = neat.newGenome();

        assertEquals(List.of(
                new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(1, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(2, NodeType.BIAS, Activation.IDENTITY, null),
                new NodeGene(3, NodeType.OUTPUT, Activation.TANH, null),
                new NodeGene(4, NodeType.OUTPUT, Activation.TANH, null)), genome.nodes());
        assertEquals(List.of("0:0>3", "1:0>4", "2:1>3", "3:1>4", "4:2>3", "5:2>4"), genome.connections().stream()
                .map(c -> c.innovation() + ":" + c.source() + ">" + c.target()).toList());
        assertTrue(genome.connections().stream().allMatch(ConnectionGene::enabled));
        assertEquals(settings.brainKind(), genome.brainKind());
        assertEquals(settings, neat.settings());
        assertEquals(5, neat.seed());
    }

    @Test
    void newGenomesShareNumbersButNotWeights() {
        var neat = Neat.create(shape(2, 2).build(), 5);
        var first = neat.newGenome();
        var second = neat.newGenome();
        assertNotEquals(first, second);
        for (int i = 0; i < first.connections().size(); i++) {
            assertEquals(first.connections().get(i).innovation(), second.connections().get(i).innovation());
        }
    }

    @Test
    void canStartWithoutConnections() {
        var neat = Neat.create(shape(2, 1).initialConnections(InitialConnections.NONE).build(), 5);
        assertEquals(List.of(), neat.newGenome().connections());
        assertEquals(4, neat.newGenome().nodes().size());
    }

    @Test
    void keepsRandomWeightsWithinTheLimit() {
        for (double limit : new double[] {0.25, 8}) {
            var neat = Neat.create(shape(10, 10).weightLimit(limit).build(), 5);
            var weights = neat.newGenome().connections().stream().mapToDouble(ConnectionGene::weight)
                    .summaryStatistics();
            double range = Math.min(limit, 2);
            assertTrue(weights.getMin() >= -range && weights.getMin() < -0.8 * range, weights.toString());
            assertTrue(weights.getMax() <= range && weights.getMax() > 0.8 * range, weights.toString());
        }
    }

    @Test
    void sameSeedGivesTheSameGenomes() {
        var settings = shape(3, 2).build();
        assertEquals(Neat.create(settings, 5).newGenome(), Neat.create(settings, 5).newGenome());
        assertNotEquals(Neat.create(settings, 5).newGenome(), Neat.create(settings, 6).newGenome());
    }

    @Test
    void offersItsRandomGenerator() {
        var neat = Neat.create(shape(1, 1).build(), 5);
        assertEquals(new SeededRandom(5).nextLong(), neat.random().nextLong());
    }

    @Test
    void rejectsNullSettings() {
        var thrown = assertThrows(IllegalArgumentException.class, () -> Neat.create(null, 5));
        assertTrue(thrown.getMessage().contains("settings"), thrown.getMessage());
    }
}
