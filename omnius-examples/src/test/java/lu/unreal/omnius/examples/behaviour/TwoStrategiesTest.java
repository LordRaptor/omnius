package lu.unreal.omnius.examples.behaviour;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.neat.Settings;
import org.junit.jupiter.api.Test;

class TwoStrategiesTest {
    /** A player whose answers depend on the bias alone, which is node 2. */
    private static Genome player(double biasWeight) {
        Genome genome = Neat.create(Settings.builder(2, 1, BrainKind.withoutMemory())
                .outputActivation(Activation.TANH).build(), 1).newGenome();
        return Genome.of(genome.brainKind(), genome.nodes(), genome.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), c.source() == 2 ? biasWeight : 0,
                        true))
                .toList());
    }

    private static double score(double biasWeight) {
        return TwoStrategies.score(player(biasWeight), new SeededRandom(1));
    }

    @Test
    void bothStrategiesAreEquallyGoodAndBetterThanAnythingBetween() {
        assertEquals(score(-3), score(3));
        assertTrue(score(3) > score(0.5));
        assertTrue(score(0.5) > score(0));
    }

    @Test
    void printsTheSameTableEveryTime() {
        List<String> lines = table();
        assertEquals(2 + TwoStrategies.Setup.ALL.size(), lines.size());
        assertTrue(lines.get(2).startsWith("| fixed threshold, default limits | "), lines.get(2));
        assertEquals(lines, table());
    }

    private static List<String> table() {
        var text = new ByteArrayOutputStream();
        TwoStrategies.run(new PrintStream(text, true, StandardCharsets.UTF_8), 1, 1, 3, 20);
        return text.toString(StandardCharsets.UTF_8).lines().toList();
    }
}
