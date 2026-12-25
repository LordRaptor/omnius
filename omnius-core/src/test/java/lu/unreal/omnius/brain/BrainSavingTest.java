package lu.unreal.omnius.brain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class BrainSavingTest {
    private static final Genome REMEMBERING = genome(BrainKind.withMemory(2));

    private static Genome genome(BrainKind kind) {
        var neat = Neat.create(Settings.builder(2, 1, kind).addNodeProbability(0.5).addConnectionProbability(0.8)
                .build(), 1);
        var genome = neat.newGenome();
        for (int i = 0; i < 20; i++) {
            genome = neat.mutate(genome);
        }
        return genome;
    }

    private static String state(String values) {
        return "{\"format\":\"omnius-brain\",\"version\":1,\"nodeValues\":" + values + "}";
    }

    private static void assertRejected(String json, String messagePart) {
        // One input, the bias and one output.
        var genome = Neat.create(Settings.builder(1, 1, BrainKind.withMemory()).build(), 1).newGenome();
        var failure = assertThrows(SaveFormatException.class, () -> Brain.fromJson(genome, json), json);
        assertTrue(failure.getMessage().contains("omnius-brain"), failure.getMessage());
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    @Test
    void continuesWithItsMemory() {
        var brain = Brain.of(REMEMBERING);
        for (int i = 0; i < 10; i++) {
            brain.tick(i, -0.3 * i);
        }
        var loaded = Brain.fromJson(REMEMBERING, brain.stateToJson());
        assertArrayEquals(brain.nodeValues(), loaded.nodeValues());
        for (int i = 0; i < 10; i++) {
            assertArrayEquals(brain.tick(1, i), loaded.tick(1, i));
            assertArrayEquals(brain.nodeValues(), loaded.nodeValues());
        }
    }

    @Test
    void keepsTheValuesOfABrainWithoutMemory() {
        var genome = genome(BrainKind.withoutMemory());
        var brain = Brain.of(genome);
        brain.tick(1e9, -0.0);
        var loaded = Brain.fromJson(genome, brain.stateToJson());
        assertArrayEquals(brain.nodeValues(), loaded.nodeValues());
        assertArrayEquals(brain.tick(0.5, 2), loaded.tick(0.5, 2));
    }

    @Test
    void writesTheDocumentedFormat() {
        var genome = Neat.create(Settings.builder(1, 1, BrainKind.withMemory()).build(), 1).newGenome();
        assertEquals(state("[0.0,1.0,0.0]"), Brain.of(genome).stateToJson());
        assertArrayEquals(new double[] {-1e6, 1, 0.25},
                Brain.fromJson(genome, state("[-1000000,1,0.25]")).nodeValues());
    }

    @Test
    void rejectsStatesThatDoNotFit() {
        assertRejected(state("[0,1]"), "2 node values");
        assertRejected(state("[0,1,0,0]"), "4 node values");
        assertRejected(state("[0,0.5,0]"), "nodeValues[1]");
        assertRejected(state("[0,1,1000000.1]"), "nodeValues[2]");
        assertRejected(state("[-1e7,1,0]"), "nodeValues[0]");
        assertRejected(state("[1e999,1,0]"), "nodeValues[0]");
        assertRejected(state("[0,1,null]"), "nodeValues[2]");
        assertThrows(IllegalArgumentException.class, () -> Brain.fromJson(null, state("[0,1,0]")));
        assertThrows(IllegalArgumentException.class, () -> Brain.fromJson(REMEMBERING, null));
    }
}
