package lu.unreal.omnius.genome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class GenomeSavingTest {
    private static final Genome GENOME = Genome.of(BrainKind.withMemory(2),
            List.of(new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                    new NodeGene(1, NodeType.BIAS, Activation.IDENTITY, null),
                    new NodeGene(2, NodeType.OUTPUT, Activation.TANH, null),
                    new NodeGene(7, NodeType.HIDDEN, Activation.RELU, new SplitOrigin(0, 1))),
            List.of(new ConnectionGene(0, 0, 2, 0.1, false), new ConnectionGene(4, 0, 7, -2.5, true)));
    private static final String JSON = "{\"format\":\"omnius-genome\",\"version\":1,"
            + "\"brainKind\":{\"memory\":true,\"stepsPerTick\":2},"
            + "\"nodes\":[{\"id\":0,\"type\":\"INPUT\",\"activation\":\"IDENTITY\"},"
            + "{\"id\":1,\"type\":\"BIAS\",\"activation\":\"IDENTITY\"},"
            + "{\"id\":2,\"type\":\"OUTPUT\",\"activation\":\"TANH\"},"
            + "{\"id\":7,\"type\":\"HIDDEN\",\"activation\":\"RELU\",\"origin\":{\"connection\":0,\"occurrence\":1}}],"
            + "\"connections\":[{\"innovation\":0,\"source\":0,\"target\":2,\"weight\":0.1,\"enabled\":false},"
            + "{\"innovation\":4,\"source\":0,\"target\":7,\"weight\":-2.5,\"enabled\":true}]}";

    /** The same with a hidden node that forgets slowly. */
    private static final String WITH_KEEP = JSON.replace("\"version\":1", "\"version\":2")
            .replace("\"RELU\"", "\"RELU\",\"keep\":0.75");

    private static void assertRejected(String json, String... messageParts) {
        var failure = assertThrows(SaveFormatException.class, () -> Genome.fromJson(json), json);
        for (String part : messageParts) {
            assertTrue(failure.getMessage().contains(part), failure.getMessage());
        }
        assertTrue(failure.getMessage().contains("omnius-genome"), failure.getMessage());
    }

    private static String with(String part, String replacement) {
        assertTrue(JSON.contains(part), part);
        return JSON.replace(part, replacement);
    }

    @Test
    void writesTheDocumentedFormat() {
        assertEquals(JSON, GENOME.toJson());
        assertEquals(GENOME, Genome.fromJson(JSON));
    }

    @Test
    void writesKeepInVersion2OnlyWhereItIsUsed() {
        var nodes = GENOME.nodes().stream().map(node -> node.id() == 7 ? node.withKeep(0.75) : node).toList();
        var genome = Genome.of(GENOME.brainKind(), nodes, GENOME.connections());
        assertEquals(WITH_KEEP, genome.toJson());
        assertEquals(genome, Genome.fromJson(WITH_KEEP));
    }

    @Test
    void ignoresKeepInVersion1() {
        for (String value : List.of("0.75", "1.0", "\"x\"", "null")) {
            assertEquals(GENOME, Genome.fromJson(with("\"RELU\"", "\"RELU\",\"keep\":" + value)), value);
        }
    }

    @Test
    void checksKeepInVersion2() {
        assertRejected(WITH_KEEP.replace("0.75", "1.0"), "node 7", "1.0");
        assertRejected(WITH_KEEP.replace("0.75", "\"x\""), "nodes[3].keep", "x");
        assertRejected(WITH_KEEP.replace("0.75", "null"), "nodes[3].keep", "null");
        assertRejected(WITH_KEEP.replace("\"memory\":true,\"stepsPerTick\":2", "\"memory\":false,\"stepsPerTick\":1"),
                "node 7", "0.75");
        assertEquals(GENOME, Genome.fromJson(WITH_KEEP.replace(",\"keep\":0.75", "")));
    }

    @Test
    void savesTheNamesOfConstants() {
        // Files contain these names. If one changes, old files can't be read any more.
        assertEquals("[STEEP_SIGMOID, TANH, RELU, IDENTITY, SINE, GAUSSIAN]", names(Activation.values()));
        assertEquals("[INPUT, BIAS, OUTPUT, HIDDEN]", names(NodeType.values()));
    }

    private static String names(Enum<?>[] constants) {
        return Arrays.stream(constants).map(Enum::name).toList().toString();
    }

    @Test
    void keepsWeightsExactly() {
        for (double weight : new double[] {1.0 / 3, Math.PI, -0.0, Double.MIN_VALUE, -Double.MAX_VALUE, 1e23,
                Math.nextUp(1.0), 123456789012345680.0}) {
            var genome = Genome.of(GENOME.brainKind(), GENOME.nodes(),
                    List.of(new ConnectionGene(0, 0, 2, weight, true)));
            assertEquals(genome, Genome.fromJson(genome.toJson()));
        }
    }

    @Test
    void readsWhatOtherToolsMakeOfADocument() {
        // Spaces, another order of the fields, 2.0 for 2, and fields that a later version may add.
        String changed = with("\"stepsPerTick\":2", " \"stepsPerTick\" : 2.0 ,\n \"new\": [1, {\"a\": null}]")
                .replace("\"id\":0,\"type\":\"INPUT\"", "\"type\":\"INPUT\",\"id\":0e0");
        assertEquals(GENOME, Genome.fromJson(changed));
    }

    @Test
    void rejectsOtherDocumentsAndVersions() {
        assertRejected(with("omnius-genome", "omnius-neat"), "omnius-neat");
        assertRejected(with("\"version\":1", "\"version\":3"), "version 3");
        assertRejected("{}", "format");
        assertRejected("[]");
        assertRejected("null");
        assertThrows(IllegalArgumentException.class, () -> Genome.fromJson(null));
    }

    @Test
    void saysWhereTheProblemIs() {
        assertRejected(with("\"target\":7,", ""), "connections[1].target");
        assertRejected(with("\"occurrence\":1", "\"occurrence\":\"1\""), "nodes[3].origin.occurrence");
        assertRejected(with("\"RELU\"", "\"CUBE\""), "nodes[3].activation", "CUBE");
        assertRejected(with("\"memory\":true", "\"memory\":1"), "brainKind.memory");
        assertRejected(with("\"innovation\":4", "\"innovation\":4.5"), "connections[1].innovation", "4.5");
        assertRejected(with("\"innovation\":4", "\"innovation\":3000000000"), "connections[1].innovation");
        assertRejected(with("-2.5", "1e999"), "connections[1].weight", "1e999");
        assertRejected(with("{\"id\":0,\"type\":\"INPUT\",\"activation\":\"IDENTITY\"}", "3"), "nodes[0]");
    }

    @Test
    void rejectsWhatTheGenomeRejectsAndKeepsTheCause() {
        var failure = assertThrows(SaveFormatException.class,
                () -> Genome.fromJson(with("\"target\":7", "\"target\":9")));
        assertTrue(failure.getMessage().contains("missing node 9"), failure.getMessage());
        assertEquals(IllegalArgumentException.class, failure.getCause().getClass());
        assertRejected(with(",\"origin\":{\"connection\":0,\"occurrence\":1}", ""), "origin");
    }

    @Test
    void rejectsMalformedText() {
        assertRejected("");
        assertRejected("hello");
        assertRejected(JSON + "x");
        assertRejected(JSON + JSON);
        assertRejected(with("-2.5", "NaN"));
        assertRejected(with("-2.5", "-2.5,\"weight\":1"), "weight", "twice");
        assertRejected(with("\"version\":1", "\"version\":1,\"version\":1"), "version", "twice");
        assertRejected(JSON.replace('"', '\''));
        assertRejected("/* comment */" + JSON);
        var failure = assertThrows(SaveFormatException.class, () -> Genome.fromJson("{\"format\""));
        assertNotNull(failure.getCause());
    }

    @Test
    void survivesHostileText() {
        int depth = 1_000_000;
        assertRejected("[".repeat(depth));
        assertRejected("{\"a\":".repeat(depth));
        assertRejected(with("\"version\":1", "\"version\":1,\"new\":" + "[".repeat(depth) + "]".repeat(depth)));
        assertRejected(with("\"innovation\":4", "\"innovation\":" + "9".repeat(depth)));
        assertRejected(with("\"innovation\":4", "\"innovation\":1e999999999"));
        assertRejected(with("-2.5", "1".repeat(depth)));
    }
}
