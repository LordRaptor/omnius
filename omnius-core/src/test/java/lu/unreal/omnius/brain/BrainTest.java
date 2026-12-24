package lu.unreal.omnius.brain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BrainTest {
    private static final BrainKind FORWARD = BrainKind.withoutMemory();
    private static final BrainKind MEMORY = BrainKind.withMemory();

    /** Inputs, the bias, outputs with the given activation and then one hidden node per id. */
    private static List<NodeGene> nodes(int inputs, int outputs, Activation output, Activation hidden, int... ids) {
        var nodes = new ArrayList<NodeGene>();
        for (int i = 0; i < inputs; i++) {
            nodes.add(new NodeGene(i, NodeType.INPUT, Activation.IDENTITY, null));
        }
        nodes.add(new NodeGene(inputs, NodeType.BIAS, Activation.IDENTITY, null));
        for (int i = 1; i <= outputs; i++) {
            nodes.add(new NodeGene(inputs + i, NodeType.OUTPUT, output, null));
        }
        for (int id : ids) {
            nodes.add(new NodeGene(id, NodeType.HIDDEN, hidden, new SplitOrigin(id, 0)));
        }
        return nodes;
    }

    private static ConnectionGene link(int innovation, int source, int target, double weight) {
        return new ConnectionGene(innovation, source, target, weight, true);
    }

    private static Genome genome(BrainKind kind, List<NodeGene> nodes, ConnectionGene... connections) {
        return Genome.of(kind, nodes, List.of(connections));
    }

    /** One input (0), the bias (1), one output (2) and one hidden node (3), all IDENTITY. */
    private static Genome chain(BrainKind kind) {
        return genome(kind, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY, 3),
                link(0, 0, 3, 2), link(1, 3, 2, 3));
    }

    @Test
    void computesADirectNetwork() {
        var brain = Brain.of(genome(FORWARD, nodes(2, 2, Activation.TANH, Activation.TANH),
                link(0, 0, 3, 0.5), link(1, 1, 3, -1), link(2, 2, 3, 0.25), link(3, 1, 4, 2)));
        assertArrayEquals(new double[] {Math.tanh(0.5 * 3 - 1 * 2 + 0.25), Math.tanh(4)}, brain.tick(3, 2), 1e-12);
    }

    @Test
    void computesANetworkWithAHiddenNode() {
        var brain = Brain.of(genome(FORWARD, nodes(1, 1, Activation.STEEP_SIGMOID, Activation.RELU, 3),
                link(0, 0, 3, 2), link(1, 1, 3, -1), link(2, 3, 2, 0.5), link(3, 0, 2, -0.25)));
        double hidden = 2 * 1.5 - 1;
        assertArrayEquals(new double[] {Activation.STEEP_SIGMOID.apply(0.5 * hidden - 0.25 * 1.5)},
                brain.tick(1.5), 1e-12);
        assertArrayEquals(new double[] {1.5, 1, Activation.STEEP_SIGMOID.apply(0.625), 2}, brain.nodeValues(), 1e-12);
    }

    @ParameterizedTest
    @ValueSource(ints = {5, 500})
    void followsDependenciesNotIds(int lower) {
        int higher = lower + 4;
        var brain = Brain.of(genome(FORWARD, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY, lower, higher),
                link(0, 0, higher, 2), link(1, higher, lower, 3), link(2, lower, 2, 5)));
        assertArrayEquals(new double[] {30}, brain.tick(1));
    }

    @Test
    void movesASignalOneConnectionPerStep() {
        var brain = Brain.of(chain(MEMORY));
        assertArrayEquals(new double[] {0}, brain.tick(1));
        assertArrayEquals(new double[] {6}, brain.tick(1));
    }

    @Test
    void updatesAllNodesAtOnce() {
        // Each source comes before its target, so updating one node after the other would pass the signal on early.
        var brain = Brain.of(genome(MEMORY, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY, 3, 4),
                link(0, 0, 3, 1), link(1, 3, 4, 1), link(2, 4, 2, 1)));
        assertArrayEquals(new double[] {0}, brain.tick(1));
        assertArrayEquals(new double[] {0}, brain.tick(1));
        assertArrayEquals(new double[] {1}, brain.tick(1));
    }

    @Test
    void takesSeveralStepsPerTick() {
        assertArrayEquals(new double[] {6}, Brain.of(chain(BrainKind.withMemory(2))).tick(1));
    }

    @Test
    void remembersThroughASelfLoopUntilReset() {
        var brain = Brain.of(genome(MEMORY, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY),
                link(0, 0, 2, 1), link(1, 2, 2, 1)));
        assertArrayEquals(new double[] {4}, brain.tick(4));
        assertArrayEquals(new double[] {4}, brain.tick(0));
        assertArrayEquals(new double[] {4}, brain.tick(0));
        brain.reset();
        assertArrayEquals(new double[] {0, 1, 0}, brain.nodeValues());
        assertArrayEquals(new double[] {0}, brain.tick(0));
    }

    @Test
    void startsWithOnlyTheBiasSet() {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            assertArrayEquals(new double[] {0, 1, 0, 0}, Brain.of(chain(kind)).nodeValues());
        }
    }

    @Test
    void givesNodesWithoutInputsTheActivationOfZero() {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            var brain = Brain.of(genome(kind, nodes(1, 1, Activation.GAUSSIAN, Activation.TANH)));
            assertArrayEquals(new double[] {1}, brain.tick(7));
        }
    }

    @Test
    void ignoresDisabledConnections() {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            var brain = Brain.of(genome(kind, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY),
                    new ConnectionGene(0, 0, 2, 5, false), link(1, 1, 2, 3)));
            assertArrayEquals(new double[] {3}, brain.tick(1));
        }
    }

    @Test
    void staysFiniteInAGrowingLoop() {
        var brain = Brain.of(genome(MEMORY, nodes(1, 1, Activation.RELU, Activation.RELU),
                link(0, 0, 2, 1), link(1, 2, 2, 1000)));
        for (int i = 0; i < 1000; i++) {
            assertTrue(Double.isFinite(brain.tick(1)[0]));
        }
        assertEquals(1e6, brain.tick(1)[0]);
    }

    @ParameterizedTest
    @ValueSource(strings = {"STEEP_SIGMOID", "TANH", "RELU", "IDENTITY", "SINE", "GAUSSIAN"})
    void staysFiniteWithHugeWeights(Activation activation) {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            // The two huge terms overflow to infinity with opposite signs.
            var brain = Brain.of(genome(kind, nodes(2, 1, activation, activation),
                    link(0, 0, 3, Double.MAX_VALUE), link(1, 1, 3, -Double.MAX_VALUE)));
            for (double value : brain.tick(Double.MAX_VALUE, Double.MAX_VALUE)) {
                assertTrue(Math.abs(value) <= 1e6, activation + " gave " + value);
            }
            for (double value : brain.tick(1e6, 0)) {
                assertTrue(Math.abs(value) <= 1e6, activation + " gave " + value);
            }
        }
    }

    @Test
    void limitsInputValues() {
        var brain = Brain.of(genome(FORWARD, nodes(2, 1, Activation.IDENTITY, Activation.IDENTITY),
                link(0, 0, 3, 1)));
        assertArrayEquals(new double[] {1e6}, brain.tick(1e9, -1e9));
        assertArrayEquals(new double[] {1e6, -1e6, 1, 1e6}, brain.nodeValues());
    }

    @Test
    void rejectsBadCallsWithoutChangingState() {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            var brain = Brain.of(chain(kind));
            brain.tick(1);
            double[] before = brain.nodeValues();
            double[] outputs = {42};
            assertThrows(IllegalArgumentException.class, () -> brain.tick(1, 2));
            assertThrows(IllegalArgumentException.class, () -> brain.tick(new double[0]));
            assertThrows(IllegalArgumentException.class, () -> brain.tick(new double[] {5}, new double[2]));
            assertThrows(IllegalArgumentException.class, () -> brain.tick((double[]) null));
            assertThrows(IllegalArgumentException.class, () -> brain.tick(new double[] {5}, null));
            for (double bad : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
                var thrown = assertThrows(IllegalArgumentException.class,
                        () -> brain.tick(new double[] {bad}, outputs));
                assertTrue(thrown.getMessage().contains(Double.toString(bad)), thrown.getMessage());
            }
            assertArrayEquals(before, brain.nodeValues());
            assertArrayEquals(new double[] {42}, outputs);
        }
    }

    @Test
    void checksEveryInputBeforeSettingAny() {
        var brain = Brain.of(genome(FORWARD, nodes(2, 1, Activation.IDENTITY, Activation.IDENTITY)));
        assertThrows(IllegalArgumentException.class, () -> brain.tick(3, Double.NaN));
        assertArrayEquals(new double[] {0, 0, 1, 0}, brain.nodeValues());
    }

    @Test
    void acceptsOneArrayForInputsAndOutputs() {
        var brain = Brain.of(chain(FORWARD));
        double[] both = {1};
        brain.tick(both, both);
        assertArrayEquals(new double[] {6}, both);
    }

    @Test
    void sharesNoStateBetweenBrains() {
        var genome = chain(MEMORY);
        var first = Brain.of(genome);
        var second = Brain.of(genome);
        assertSame(genome, first.genome());
        first.tick(1);
        assertArrayEquals(new double[] {0, 1, 0, 0}, second.nodeValues());
    }

    @Test
    void returnsACopyOfTheNodeValues() {
        var brain = Brain.of(chain(FORWARD));
        brain.nodeValues()[1] = 9;
        assertEquals(1, brain.nodeValues()[1]);
    }

    @Test
    void rejectsAMissingGenome() {
        assertThrows(IllegalArgumentException.class, () -> Brain.of(null));
    }

    @Test
    void buildsAndRunsAVeryLongChain() {
        int length = 100_000;
        int[] ids = new int[length];
        var connections = new ArrayList<ConnectionGene>();
        // The ids fall along the chain, so that the order of evaluation is the reverse of the ids.
        for (int i = 0; i < length; i++) {
            ids[i] = 3 + i;
            connections.add(link(i, i == length - 1 ? 0 : 4 + i, 3 + i, 1));
        }
        connections.add(link(length, 3, 2, 1));
        var genome = Genome.of(FORWARD, nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY, ids), connections);
        assertArrayEquals(new double[] {2}, Brain.of(genome).tick(2));
    }

    @Test
    void ticksWithoutAllocating() {
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (BrainKind kind : List.of(FORWARD, BrainKind.withMemory(2))) {
            var brain = Brain.of(genome(kind, nodes(1, 1, Activation.TANH, Activation.SINE, 3),
                    link(0, 0, 3, 2), link(1, 3, 2, 3), link(2, 1, 2, 1)));
            double[] inputs = {0.5};
            double[] outputs = new double[1];
            brain.tick(inputs, outputs);
            long before = threads.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 100_000; i++) {
                brain.tick(inputs, outputs);
            }
            long allocated = threads.getCurrentThreadAllocatedBytes() - before;
            // Even one small object per tick would be over 1,600,000 bytes.
            assertTrue(allocated < 100_000, kind + " allocated " + allocated + " bytes");
        }
    }
}
