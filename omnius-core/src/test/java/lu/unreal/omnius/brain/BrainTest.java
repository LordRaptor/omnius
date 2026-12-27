package lu.unreal.omnius.brain;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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

    /** A genome with memory whose only input leads to each output with weight 1, one output per {@code keep}. */
    private static Genome keeping(int steps, Activation activation, double... keep) {
        var nodes = nodes(1, keep.length, activation, activation);
        var connections = new ConnectionGene[keep.length];
        for (int i = 0; i < keep.length; i++) {
            nodes.set(2 + i, nodes.get(2 + i).withKeep(keep[i]));
            connections[i] = link(i, 0, 2 + i, 1);
        }
        return genome(BrainKind.withMemory(steps), nodes, connections);
    }

    @Test
    void forgetsSlowlyWithKeep() {
        var brain = Brain.of(keeping(1, Activation.IDENTITY, 0.75));
        assertArrayEquals(new double[] {0.25}, brain.tick(1));
        assertArrayEquals(new double[] {0.4375}, brain.tick(1));
        assertArrayEquals(new double[] {0.578125}, brain.tick(1));
        brain.reset();
        assertArrayEquals(new double[] {0.25}, brain.tick(1));
    }

    @Test
    void appliesKeepInEveryStep() {
        assertArrayEquals(new double[] {0.578125}, Brain.of(keeping(3, Activation.IDENTITY, 0.75)).tick(1));
    }

    @Test
    void passesOnTheValueOfTheStepBeforeAlsoWithKeep() {
        var nodes = nodes(1, 1, Activation.IDENTITY, Activation.IDENTITY, 3);
        nodes.set(3, nodes.get(3).withKeep(0.5));
        var brain = Brain.of(genome(MEMORY, nodes, link(0, 0, 3, 1), link(1, 3, 2, 1)));
        assertArrayEquals(new double[] {0}, brain.tick(1));
        assertArrayEquals(new double[] {0.5}, brain.tick(1));
        assertArrayEquals(new double[] {0.75}, brain.tick(1));
    }

    @Test
    void nodesWithoutKeepIgnoreThatOfOthers() {
        for (Activation activation : Activation.values()) {
            var mixed = Brain.of(keeping(2, activation, 0.75, 0));
            var plain = Brain.of(keeping(2, activation, 0, 0));
            var random = new Random(5);
            for (int i = 0; i < 1000; i++) {
                double input = i % 10 == 0 ? -0.0 : random.nextGaussian();
                // Compares the bits, so that 0.0 and -0.0 differ.
                assertEquals(Double.doubleToRawLongBits(plain.tick(input)[1]),
                        Double.doubleToRawLongBits(mixed.tick(input)[1]), activation + " of " + input);
            }
        }
    }

    @Test
    void aNodeWithoutKeepLeavesAnOldMinusZeroBehind() {
        String state = "{\"format\":\"omnius-brain\",\"version\":1,\"nodeValues\":[0.0,1.0,-0.0,-0.0]}";
        double[] plain = Brain.fromJson(keeping(1, Activation.IDENTITY, 0, 0), state).tick(-0.0);
        double[] mixed = Brain.fromJson(keeping(1, Activation.IDENTITY, 0.75, 0), state).tick(-0.0);
        assertEquals(Double.doubleToRawLongBits(plain[1]), Double.doubleToRawLongBits(mixed[1]));
    }

    @Test
    void staysBetweenTheOldAndTheComputedValue() {
        double[] keep = {0.1, 0.3, 0.5, 0.7, 0.9, 0.99, Math.nextDown(1.0)};
        for (Activation activation : Activation.values()) {
            var brain = Brain.of(keeping(1, activation, keep));
            var plain = Brain.of(keeping(1, activation, 0));
            var random = new Random(3);
            double[] old = new double[keep.length];
            double input = 0;
            for (int i = 0; i < 1000; i++) {
                // Holding an input for a while brings the values so close to it that rounding matters.
                if (i % 50 == 0) {
                    input = random.nextGaussian();
                }
                double computed = plain.tick(input)[0];
                double[] values = brain.tick(input);
                for (int node = 0; node < keep.length; node++) {
                    double value = values[node];
                    assertTrue(value >= Math.min(old[node], computed) && value <= Math.max(old[node], computed),
                            activation + " with keep " + keep[node] + " went from " + old[node] + " to " + value
                                    + ", past " + computed);
                }
                old = values;
            }
        }
    }

    @Test
    void keepNeverPassesTheLimitOfValues() {
        for (double limit : new double[] {1e6, -1e6}) {
            var genome = keeping(1, Activation.IDENTITY, 0.99);
            var brain = Brain.of(genome);
            for (int i = 0; i < 10_000; i++) {
                assertTrue(Math.abs(brain.tick(limit)[0]) <= 1e6);
            }
            assertEquals(limit, brain.nodeValues()[2], 1e-6);
            assertArrayEquals(brain.nodeValues(), Brain.fromJson(genome, brain.stateToJson()).nodeValues());

            var full = Brain.fromJson(genome,
                    "{\"format\":\"omnius-brain\",\"version\":1,\"nodeValues\":[0,1," + limit + "]}");
            for (int i = 0; i < 1000; i++) {
                assertArrayEquals(new double[] {limit}, full.tick(limit));
            }
            Brain.fromJson(genome, full.stateToJson());
        }
    }

    @Test
    void ticksWithoutAllocating() {
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (double keep : new double[] {-1, 0, 0.5}) {
            // Below 0 stands for a brain without memory.
            BrainKind kind = keep < 0 ? FORWARD : BrainKind.withMemory(2);
            var nodes = nodes(1, 1, Activation.TANH, Activation.SINE, 3);
            nodes.set(3, nodes.get(3).withKeep(Math.max(0, keep)));
            var brain = Brain.of(genome(kind, nodes, link(0, 0, 3, 2), link(1, 3, 2, 3), link(2, 1, 2, 1)));
            double[] inputs = {0.5};
            double[] outputs = new double[1];
            brain.tick(inputs, outputs);
            long before = threads.getCurrentThreadAllocatedBytes();
            for (int i = 0; i < 100_000; i++) {
                brain.tick(inputs, outputs);
            }
            long allocated = threads.getCurrentThreadAllocatedBytes() - before;
            // Even one small object per tick would be over 1,600,000 bytes.
            assertTrue(allocated < 100_000, kind + " with keep " + keep + " allocated " + allocated + " bytes");
        }
    }
}
