package lu.unreal.omnius.genome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class GeneTest {
    private static void assertRejected(String named, Executable executable) {
        var thrown = assertThrows(IllegalArgumentException.class, executable);
        assertTrue(thrown.getMessage().contains(named), thrown.getMessage());
    }

    @Test
    void splitOriginRejectsNegativeNumbers() {
        assertRejected("-1", () -> new SplitOrigin(-1, 0));
        assertRejected("-2", () -> new SplitOrigin(0, -2));
    }

    @Test
    void nodeGeneChecksItsFields() {
        var origin = new SplitOrigin(0, 0);
        assertRejected("-1", () -> new NodeGene(-1, NodeType.INPUT, Activation.IDENTITY, null));
        assertRejected("type", () -> new NodeGene(0, null, Activation.IDENTITY, null));
        assertRejected("activation", () -> new NodeGene(0, NodeType.INPUT, null, null));
        assertRejected("origin", () -> new NodeGene(3, NodeType.HIDDEN, Activation.TANH, null));
        assertRejected("origin", () -> new NodeGene(2, NodeType.OUTPUT, Activation.TANH, origin));
    }

    @Test
    void connectionGeneChecksItsFields() {
        assertRejected("-1", () -> new ConnectionGene(-1, 0, 1, 1, true));
        assertRejected("-2", () -> new ConnectionGene(0, -2, 1, 1, true));
        assertRejected("-3", () -> new ConnectionGene(0, 0, -3, 1, true));
        assertRejected("NaN", () -> new ConnectionGene(0, 0, 1, Double.NaN, true));
        assertRejected("Infinity", () -> new ConnectionGene(0, 0, 1, Double.POSITIVE_INFINITY, true));
        assertRejected("-Infinity", () -> new ConnectionGene(0, 0, 1, Double.NEGATIVE_INFINITY, false));
    }

    @Test
    void brainKinds() {
        assertEquals(new BrainKind(false, 1), BrainKind.withoutMemory());
        assertEquals(new BrainKind(true, 1), BrainKind.withMemory());
        assertEquals(new BrainKind(true, 3), BrainKind.withMemory(3));
        assertRejected("0", () -> BrainKind.withMemory(0));
        assertRejected("2", () -> new BrainKind(false, 2));
    }
}
