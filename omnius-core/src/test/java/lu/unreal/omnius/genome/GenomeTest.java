package lu.unreal.omnius.genome;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

class GenomeTest {
    // Two inputs (0, 1), the bias (2), one output (3) and two hidden nodes (4, 5).
    private static final NodeGene IN0 = new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null);
    private static final NodeGene IN1 = new NodeGene(1, NodeType.INPUT, Activation.IDENTITY, null);
    private static final NodeGene BIAS = new NodeGene(2, NodeType.BIAS, Activation.IDENTITY, null);
    private static final NodeGene OUT = new NodeGene(3, NodeType.OUTPUT, Activation.TANH, null);
    private static final NodeGene H4 = hidden(4, 0);
    private static final NodeGene H5 = hidden(5, 1);
    private static final List<NodeGene> NODES = List.of(IN0, IN1, BIAS, OUT, H4, H5);

    private static NodeGene hidden(int id, int splitConnection) {
        return new NodeGene(id, NodeType.HIDDEN, Activation.RELU, new SplitOrigin(splitConnection, 0));
    }

    private static ConnectionGene connection(int innovation, int source, int target) {
        return new ConnectionGene(innovation, source, target, 0.5, true);
    }

    private static Genome feedForward(List<NodeGene> nodes, ConnectionGene... connections) {
        return Genome.of(BrainKind.withoutMemory(), nodes, List.of(connections));
    }

    private static void assertRejected(String named, List<NodeGene> nodes, ConnectionGene... connections) {
        var thrown = assertThrows(IllegalArgumentException.class, () -> feedForward(nodes, connections));
        assertTrue(thrown.getMessage().contains(named), thrown.getMessage());
    }

    private static List<NodeGene> without(NodeGene node) {
        return NODES.stream().filter(n -> n != node).toList();
    }

    private static List<NodeGene> replacing(NodeGene old, NodeGene replacement) {
        return NODES.stream().map(n -> n == old ? replacement : n).toList();
    }

    private static List<NodeGene> adding(NodeGene node) {
        var nodes = new ArrayList<>(NODES);
        nodes.add(node);
        return nodes;
    }

    @Test
    void sortsGenesAndCountsInputsAndOutputs() {
        var genome = feedForward(List.of(H5, OUT, IN1, H4, BIAS, IN0), connection(7, 4, 3), connection(2, 0, 4));
        assertEquals(NODES, genome.nodes());
        assertEquals(List.of(connection(2, 0, 4), connection(7, 4, 3)), genome.connections());
        assertEquals(2, genome.inputs());
        assertEquals(1, genome.outputs());
        assertEquals(BrainKind.withoutMemory(), genome.brainKind());
    }

    @Test
    void equalsByValue() {
        var genome = feedForward(NODES, connection(0, 0, 3), connection(1, 1, 3));
        var same = feedForward(NODES.reversed(), connection(1, 1, 3), connection(0, 0, 3));
        assertEquals(genome, same);
        assertEquals(genome.hashCode(), same.hashCode());
        assertNotEquals(genome, feedForward(NODES, connection(0, 0, 3)));
        assertNotEquals(genome, feedForward(without(H5), connection(0, 0, 3), connection(1, 1, 3)));
        var withMemory = Genome.of(BrainKind.withMemory(), NODES, genome.connections());
        assertNotEquals(genome, withMemory);
        assertNotEquals(withMemory,
                Genome.of(BrainKind.withMemory(), replacing(H4, H4.withKeep(0.5)), genome.connections()));
    }

    @Test
    void keepsItsOwnUnmodifiableLists() {
        var nodes = new ArrayList<>(NODES);
        var connections = new ArrayList<>(List.of(connection(0, 0, 3)));
        var genome = Genome.of(BrainKind.withoutMemory(), nodes, connections);
        nodes.clear();
        connections.clear();
        assertEquals(NODES, genome.nodes());
        assertEquals(List.of(connection(0, 0, 3)), genome.connections());
        assertThrows(UnsupportedOperationException.class, () -> genome.nodes().add(H4));
        assertThrows(UnsupportedOperationException.class, () -> genome.connections().clear());
    }

    @Test
    void rejectsMissingArguments() {
        assertThrows(IllegalArgumentException.class, () -> Genome.of(null, NODES, List.of()));
        assertThrows(IllegalArgumentException.class, () -> Genome.of(BrainKind.withMemory(), null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> Genome.of(BrainKind.withMemory(), NODES, null));
        assertThrows(IllegalArgumentException.class,
                () -> Genome.of(BrainKind.withMemory(), Collections.singletonList(null), List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> Genome.of(BrainKind.withMemory(), NODES, Collections.singletonList(null)));
    }

    @Test
    void rejectsNodesThatBreakTheIdLayout() {
        assertRejected("input", List.of(BIAS, OUT));
        assertRejected("output", List.of(IN0, IN1, BIAS));
        assertRejected("bias", without(BIAS));
        assertRejected("id 1", without(IN0));
        assertRejected("id 4", replacing(OUT, new NodeGene(4, NodeType.OUTPUT, Activation.TANH, null)).stream()
                .filter(n -> n != H4).toList());
        assertRejected("BIAS", adding(new NodeGene(6, NodeType.BIAS, Activation.IDENTITY, null)));
        assertRejected("INPUT", adding(new NodeGene(6, NodeType.INPUT, Activation.IDENTITY, null)));
        assertRejected("OUTPUT", adding(new NodeGene(6, NodeType.OUTPUT, Activation.TANH, null)));
    }

    @Test
    void rejectsInputsAndBiasWithAnotherActivation() {
        assertRejected("TANH", replacing(IN0, new NodeGene(0, NodeType.INPUT, Activation.TANH, null)));
        assertRejected("RELU", replacing(BIAS, new NodeGene(2, NodeType.BIAS, Activation.RELU, null)));
    }

    @Test
    void acceptsKeepOnlyWithMemory() {
        assertRejected("node 3", replacing(OUT, OUT.withKeep(0.5)));
        assertRejected("0.5", replacing(OUT, OUT.withKeep(0.5)));
        assertRejected("node 5", replacing(H5, H5.withKeep(0.25)));
        var nodes = replacing(H5, H5.withKeep(0.25));
        assertEquals(nodes, Genome.of(BrainKind.withMemory(), nodes, List.of()).nodes());
    }

    @Test
    void rejectsRepeatedNodes() {
        assertRejected("node id 4", adding(hidden(4, 2)));
        assertRejected("node id 0", adding(IN0));
        assertRejected("SplitOrigin[connection=1, occurrence=0]", adding(hidden(6, 1)));
    }

    @Test
    void acceptsTwoOccurrencesOfOneSplit() {
        var second = new NodeGene(6, NodeType.HIDDEN, Activation.RELU, new SplitOrigin(1, 1));
        assertEquals(7, feedForward(adding(second)).nodes().size());
    }

    @Test
    void rejectsBadConnections() {
        assertRejected("innovation 1", NODES, connection(1, 0, 3), connection(1, 1, 3));
        assertRejected("9", NODES, connection(0, 9, 3));
        assertRejected("8", NODES, connection(0, 0, 8));
        assertRejected("0 to node 3", NODES, connection(0, 0, 3), connection(1, 0, 3));
        assertRejected("node 1", NODES, connection(0, 4, 1));
        assertRejected("node 2", NODES, connection(0, 4, 2));
    }

    @Test
    void rejectsLoopsWithoutMemory() {
        assertRejected("loop", NODES, connection(0, 4, 4));
        assertRejected("loop", NODES, connection(0, 3, 3));
        assertRejected("loop", NODES, connection(0, 4, 5), connection(1, 5, 4));
        assertRejected("loop", NODES, connection(0, 0, 4), connection(1, 4, 5), connection(2, 5, 3),
                connection(3, 3, 4));
        assertRejected("loop", NODES, connection(0, 4, 5), new ConnectionGene(1, 5, 4, 1, false));
    }

    @Test
    void acceptsLoopsWithMemory() {
        var loops = List.of(connection(0, 4, 4), connection(1, 4, 5), connection(2, 5, 4), connection(3, 3, 3));
        assertEquals(loops, Genome.of(BrainKind.withMemory(), NODES, loops).connections());
    }

    @Test
    void checksALongChainQuickly() {
        var nodes = new ArrayList<>(List.of(IN0, IN1, BIAS, OUT));
        var connections = new ArrayList<ConnectionGene>();
        int previous = 0;
        for (int id = 4; id < 100_004; id++) {
            nodes.add(hidden(id, id));
            connections.add(connection(id, previous, id));
            previous = id;
        }
        assertEquals(100_000, Genome.of(BrainKind.withoutMemory(), nodes, connections).connections().size());
    }
}
