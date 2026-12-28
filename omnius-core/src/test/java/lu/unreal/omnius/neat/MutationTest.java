package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MutationTest {
    private static final BrainKind FORWARD = BrainKind.withoutMemory();
    private static final BrainKind MEMORY = BrainKind.withMemory();

    /** Settings with which a mutation changes nothing; each test switches on what it needs. */
    private static Settings.Builder still(int inputs, int outputs, BrainKind kind) {
        return Settings.builder(inputs, outputs, kind)
                .mutateWeightsProbability(0)
                .addNodeProbability(0)
                .addConnectionProbability(0)
                .enableConnectionProbability(0);
    }

    private static Settings.Builder busy(BrainKind kind) {
        return Settings.builder(3, 2, kind)
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU, Activation.SINE))
                .addNodeProbability(0.3)
                .addConnectionProbability(0.6)
                .removeConnectionProbability(0.2)
                .changeActivationProbability(0.2)
                .enableConnectionProbability(0.2);
    }

    private static List<Genome> lineage(Neat neat, int length) {
        var genomes = new ArrayList<Genome>();
        Genome genome = neat.newGenome();
        for (int i = 0; i < length; i++) {
            genome = neat.mutate(genome);
            genomes.add(genome);
        }
        return genomes;
    }

    private static List<NodeGene> hidden(Genome genome) {
        return genome.nodes().stream().filter(n -> n.type() == NodeType.HIDDEN).toList();
    }

    private static String ends(ConnectionGene connection) {
        return connection.source() + ">" + connection.target();
    }

    private static Genome allEnabled(Genome genome) {
        return Genome.of(genome.brainKind(), genome.nodes(), genome.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), c.weight(), true))
                .toList());
    }

    /** Mutates the parent until the new hidden node comes from splitting the given connection. */
    private static Genome split(Neat neat, Genome parent, int connection) {
        for (int i = 0; i < 1000; i++) {
            Genome child = neat.mutate(parent);
            var added = new ArrayList<>(hidden(child));
            added.removeAll(hidden(parent));
            if (added.getFirst().origin().connection() == connection) {
                return child;
            }
        }
        throw new AssertionError("connection " + connection + " was never split");
    }

    @Test
    void changesNothingWithoutAnyProbability() {
        var neat = Neat.create(still(2, 2, FORWARD).build(), 1);
        var parent = neat.newGenome();
        assertEquals(parent, neat.mutate(parent));
    }

    @Test
    void splitsAConnectionWithANewNode() {
        var neat = Neat.create(still(1, 1, FORWARD).addNodeProbability(1).build(), 1);
        var parent = neat.newGenome();
        var child = neat.mutate(parent);

        var node = hidden(child).getFirst();
        var old = parent.connections().get(node.origin().connection());
        assertEquals(3, node.id());
        assertEquals(0, node.origin().occurrence());
        assertEquals(Activation.STEEP_SIGMOID, node.activation());
        assertEquals(4, child.connections().size());
        assertTrue(child.connections().contains(
                new ConnectionGene(old.innovation(), old.source(), old.target(), old.weight(), false)));
        var in = child.connections().get(2);
        var out = child.connections().get(3);
        assertEquals(old.source() + ">3", ends(in));
        assertEquals("3>" + old.target(), ends(out));
        assertEquals(1, in.weight());
        assertEquals(old.weight(), out.weight());
        assertTrue(in.enabled() && out.enabled());
    }

    @Test
    void givesTheSameSplitTheSameNumbersInEveryGenome() {
        var neat = Neat.create(still(1, 1, FORWARD).addNodeProbability(1).build(), 1);
        var first = split(neat, neat.newGenome(), 0);
        lineage(neat, 1000);
        var second = split(neat, neat.newGenome(), 0);

        assertEquals(hidden(first), hidden(second));
        assertEquals(first.connections().stream().map(c -> c.innovation() + ":" + ends(c)).toList(),
                second.connections().stream().map(c -> c.innovation() + ":" + ends(c)).toList());
        var other = split(neat, neat.newGenome(), 1);
        assertNotEquals(hidden(first).getFirst().id(), hidden(other).getFirst().id());
    }

    @Test
    void givesASecondSplitOfTheSameConnectionANewNode() {
        var neat = Neat.create(still(1, 1, FORWARD).addNodeProbability(1).build(), 1);
        var once = split(neat, neat.newGenome(), 0);
        var twice = split(neat, allEnabled(once), 0);

        var nodes = hidden(twice);
        assertEquals(2, nodes.size());
        assertNotEquals(nodes.get(0).id(), nodes.get(1).id());
        assertEquals(List.of(0, 1), nodes.stream().map(n -> n.origin().occurrence()).toList());
    }

    @Test
    void leavesTheParentUnchanged() {
        var neat = Neat.create(busy(FORWARD).build(), 2);
        for (Genome parent : lineage(neat, 100)) {
            var copy = Genome.of(parent.brainKind(), new ArrayList<>(parent.nodes()),
                    new ArrayList<>(parent.connections()));
            neat.mutate(parent);
            assertEquals(copy, parent);
        }
    }

    @Test
    void aNewReluNodeLeavesTheOutputForPositiveInputsUnchanged() {
        var neat = Neat.create(still(3, 2, FORWARD)
                .addNodeProbability(1)
                .hiddenActivations(List.of(Activation.RELU))
                .build(), 3);
        // Positive weights only, so that no node ever sends a negative value into a new node.
        var start = neat.newGenome();
        Genome genome = Genome.of(start.brainKind(), start.nodes(), start.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), Math.abs(c.weight()), true))
                .toList());
        double[] inputs = {0.1, 0.2, 0.3};
        double[] expected = Brain.of(genome).tick(inputs);
        for (int i = 0; i < 20; i++) {
            genome = neat.mutate(genome);
            assertArrayEquals(expected, Brain.of(genome).tick(inputs), 1e-12);
        }
        assertEquals(20, hidden(genome).size());
    }

    @Test
    void splitsAndBreedsWithNodeIdsAbove127() {
        var neat = Neat.create(still(3, 2, FORWARD)
                .addNodeProbability(1)
                .hiddenActivations(List.of(Activation.RELU))
                .build(), 3);
        // Positive weights only, so that no node ever sends a negative value into a new node.
        var start = neat.newGenome();
        Genome genome = Genome.of(start.brainKind(), start.nodes(), start.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), Math.abs(c.weight()), true))
                .toList());
        double[] inputs = {0.1, 0.2, 0.3};
        double[] expected = Brain.of(genome).tick(inputs);
        for (int i = 0; i < 200; i++) {
            genome = neat.mutate(genome);
        }

        assertTrue(genome.nodes().getLast().id() > 200);
        assertArrayEquals(expected, Brain.of(genome).tick(inputs), 1e-12);
        assertEquals(genome.nodes(), neat.crossover(genome, genome, Dominance.NEITHER).nodes());
        assertEquals(0, neat.distance(genome, genome));
    }

    @Test
    void neverGivesDifferentSplitsTheSameNode() {
        var neat = Neat.create(busy(FORWARD).build(), 7);
        var origins = new HashMap<Integer, SplitOrigin>();
        for (int i = 0; i < 10; i++) {
            for (Genome genome : lineage(neat, 100)) {
                for (NodeGene node : hidden(genome)) {
                    var earlier = origins.put(node.id(), node.origin());
                    assertTrue(earlier == null || earlier.equals(node.origin()),
                            () -> "node " + node.id() + " comes from " + earlier + " and " + node.origin());
                }
            }
        }
        assertEquals(origins.size(), new HashSet<>(origins.values()).size());
        assertTrue(origins.keySet().stream().anyMatch(id -> id > 127));
    }

    @Test
    void neverReusesAnOutputId() {
        var neat = Neat.create(still(2, 3, FORWARD)
                .initialConnections(InitialConnections.NONE)
                .addNodeProbability(0.5)
                .addConnectionProbability(1)
                .build(), 4);
        var genome = lineage(neat, 100).getLast();
        assertTrue(hidden(genome).size() > 20);
        assertTrue(hidden(genome).stream().allMatch(n -> n.id() > 5));
        assertEquals(List.of(3, 4, 5), genome.nodes().stream()
                .filter(n -> n.type() == NodeType.OUTPUT).map(NodeGene::id).toList());
    }

    @Test
    void addsEveryLegalConnectionAndNoOtherWithoutMemory() {
        // Splits and connects at once until the genome is full of hidden nodes, then only connects what is left.
        var neat = Neat.create(still(2, 2, FORWARD).addNodeProbability(0.5).addConnectionProbability(1).build(), 5);
        Genome genome = lineage(neat, 20).getLast();
        assertTrue(hidden(genome).size() > 3);
        int previous;
        do {
            previous = genome.connections().size();
            // Without a new node, a mutation adds exactly one connection while any is missing.
            genome = withoutNewNodes(neat, genome);
        } while (genome.connections().size() > previous);

        var existing = genome.connections().stream().map(MutationTest::ends).collect(Collectors.toSet());
        for (NodeGene source : genome.nodes()) {
            for (NodeGene target : genome.nodes()) {
                if (source.type() == NodeType.OUTPUT || target.type() == NodeType.INPUT
                        || target.type() == NodeType.BIAS || existing.contains(source.id() + ">" + target.id())) {
                    continue;
                }
                var connections = new ArrayList<>(genome.connections());
                connections.add(new ConnectionGene(1_000_000, source.id(), target.id(), 1, true));
                var nodes = genome.nodes();
                assertThrows(IllegalArgumentException.class, () -> Genome.of(FORWARD, nodes, connections),
                        source.id() + ">" + target.id() + " was missing");
            }
        }
    }

    /** Mutates until a child has no new hidden node, which leaves at most one new connection. */
    private static Genome withoutNewNodes(Neat neat, Genome parent) {
        for (int i = 0; i < 1000; i++) {
            Genome child = neat.mutate(parent);
            if (child.nodes().size() == parent.nodes().size()) {
                assertTrue(child.connections().size() <= parent.connections().size() + 1);
                return child;
            }
        }
        throw new AssertionError("every mutation added a node");
    }

    @Test
    void picksEveryMissingConnectionAboutEquallyOften() {
        var neat = Neat.create(still(2, 2, FORWARD)
                .initialConnections(InitialConnections.NONE)
                .addConnectionProbability(1)
                .build(), 6);
        var empty = neat.newGenome();
        var counts = new HashMap<String, Integer>();
        for (int i = 0; i < 6000; i++) {
            counts.merge(ends(neat.mutate(empty).connections().getFirst()), 1, Integer::sum);
        }
        assertEquals(6, counts.size(), counts.toString());
        assertTrue(counts.values().stream().allMatch(n -> n > 850 && n < 1150), counts.toString());
    }

    @Test
    void addsNoConnectionWhenNoneIsMissing() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            var neat = Neat.create(still(1, 1, kind)
                    .initialConnections(InitialConnections.NONE)
                    .addConnectionProbability(1)
                    .build(), 7);
            var genomes = lineage(neat, 10);
            // Without memory the input and the bias can lead to the output, with memory the output can too.
            int possible = kind.memory() ? 3 : 2;
            for (int i = 0; i < genomes.size(); i++) {
                assertEquals(Math.min(i + 1, possible), genomes.get(i).connections().size(), kind.toString());
            }
        }
    }

    @Test
    void neverCreatesALoopWithoutMemory() {
        var neat = Neat.create(busy(FORWARD).build(), 8);
        for (Genome genome : lineage(neat, 2000)) {
            assertEquals(genome, Genome.of(FORWARD, genome.nodes(), genome.connections()));
        }
    }

    @Test
    void createsSelfLoopsWithMemory() {
        var neat = Neat.create(busy(MEMORY).build(), 9);
        assertTrue(lineage(neat, 200).stream()
                .anyMatch(g -> g.connections().stream().anyMatch(c -> c.source() == c.target())));
    }

    @Test
    void nudgesOrReplacesEveryWeight() {
        var settings = still(5, 5, FORWARD).mutateWeightsProbability(1);
        var nudging = Neat.create(settings.replaceWeightProbability(0).weightNudge(0.01).build(), 10);
        var parent = nudging.newGenome();
        var child = nudging.mutate(parent);
        for (int i = 0; i < parent.connections().size(); i++) {
            double change = child.connections().get(i).weight() - parent.connections().get(i).weight();
            assertTrue(change != 0 && Math.abs(change) < 0.1, "change " + change);
        }

        var replacing = Neat.create(settings.replaceWeightProbability(1).weightNudge(0).build(), 10);
        parent = replacing.newGenome();
        child = replacing.mutate(parent);
        for (int i = 0; i < parent.connections().size(); i++) {
            assertNotEquals(parent.connections().get(i).weight(), child.connections().get(i).weight());
        }
    }

    @Test
    void changesOnlyAShareOfTheWeights() {
        for (double share : new double[] {0, 0.2, 1}) {
            var neat = Neat.create(still(99, 10, FORWARD).mutateWeightsProbability(1).mutateWeightShare(share).build(), 1);
            var parent = neat.newGenome();
            int changed = 0;
            for (int i = 0; i < 10; i++) {
                var child = neat.mutate(parent);
                for (int c = 0; c < 1000; c++) {
                    changed += child.connections().get(c).equals(parent.connections().get(c)) ? 0 : 1;
                }
            }
            assertEquals(10_000 * share, changed, share == 0.2 ? 200 : 0);
        }
    }

    @ParameterizedTest
    @CsvSource({"2, 5, 2", "0.5, 5, 0.5", "30, 40, 30", "30, 5, 5"})
    void spreadsNewWeightsEvenlyWithinTheirRange(double range, double limit, double largest) {
        var neat = Neat.create(still(99, 10, FORWARD).newWeightRange(range).weightLimit(limit)
                .mutateWeightsProbability(1).replaceWeightProbability(1).build(), 1);
        var created = neat.newGenome();
        for (Genome genome : List.of(created, neat.mutate(created))) {
            var weights = genome.connections().stream().mapToDouble(ConnectionGene::weight).summaryStatistics();
            assertTrue(weights.getMax() <= largest && weights.getMax() > 0.98 * largest, weights.toString());
            assertTrue(weights.getMin() >= -largest && weights.getMin() < -0.98 * largest, weights.toString());
            assertEquals(0, weights.getAverage(), 0.1 * largest);
        }
    }

    @Test
    void keepsWeightsWithinTheLimit() {
        var neat = Neat.create(busy(FORWARD).weightLimit(0.5).weightNudge(2).build(), 11);
        var weights = lineage(neat, 200).stream()
                .flatMap(g -> g.connections().stream())
                .mapToDouble(c -> Math.abs(c.weight()))
                .summaryStatistics();
        // A new node's incoming weight is 1, or the limit if that is smaller.
        assertEquals(0.5, weights.getMax());
    }

    @Test
    void removesConnectionsAndTheHiddenNodesLeftAlone() {
        var settings = still(2, 1, FORWARD).addNodeProbability(1).removeConnectionProbability(0.7).build();
        var neat = Neat.create(settings, 12);
        int removedNodes = 0;
        Genome genome = neat.newGenome();
        for (int i = 0; i < 300; i++) {
            Genome child = neat.mutate(genome);
            var used = new HashSet<Integer>();
            child.connections().forEach(c -> {
                used.add(c.source());
                used.add(c.target());
            });
            assertTrue(hidden(child).stream().allMatch(n -> used.contains(n.id())), child.toString());
            var gone = new ArrayList<>(hidden(genome));
            gone.removeAll(hidden(child));
            removedNodes += gone.size();
            genome = child;
        }
        assertTrue(removedNodes > 0);
    }

    /**
     * Finds everything that removing a connection can make of a genome with input 0, bias 1, output 2 and the hidden
     * nodes 3 and 4.
     *
     * @param connections the ends of all connections, such as "3>2"; a disabled one ends with "off"
     * @return for each possible child, the ends of its connections and then the ids of its hidden nodes
     */
    private static Set<List<String>> childrenAfterRemoving(String... connections) {
        var nodes = List.of(new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(1, NodeType.BIAS, Activation.IDENTITY, null),
                new NodeGene(2, NodeType.OUTPUT, Activation.TANH, null),
                new NodeGene(3, NodeType.HIDDEN, Activation.TANH, new SplitOrigin(0, 0)),
                new NodeGene(4, NodeType.HIDDEN, Activation.TANH, new SplitOrigin(1, 0)));
        var genes = new ArrayList<ConnectionGene>();
        for (String connection : connections) {
            genes.add(new ConnectionGene(genes.size(), connection.charAt(0) - '0', connection.charAt(2) - '0', 1,
                    !connection.endsWith("off")));
        }
        Genome parent = Genome.of(MEMORY, nodes, genes);
        var mutation = new Mutation(still(1, 1, MEMORY).removeConnectionProbability(1).build(),
                new InnovationHistory(3), new SeededRandom(1));
        var children = new HashSet<List<String>>();
        for (int i = 0; i < 200; i++) {
            Genome child = mutation.mutate(parent);
            var left = new ArrayList<>(child.connections().stream().map(MutationTest::ends).toList());
            hidden(child).forEach(node -> left.add(String.valueOf(node.id())));
            children.add(left);
        }
        return children;
    }

    @Test
    void removingAConnectionAlsoRemovesWhatOnlyLedToIt() {
        assertEquals(Set.of(
                List.of("3>4", "4>2", "1>2", "3", "4"),
                List.of("4>2", "1>2", "4"),
                List.of("1>2"),
                List.of("0>3", "3>4", "4>2", "3", "4")), childrenAfterRemoving("0>3", "3>4", "4>2", "1>2"));
    }

    @Test
    void aConnectionToItselfDoesNotKeepANode() {
        assertEquals(Set.of(
                List.of("3>3", "3>4", "4>4", "4>2", "3", "4"),
                List.of("0>3", "3>4", "4>4", "4>2", "3", "4"),
                List.of("4>4", "4>2", "4"),
                List.of("0>3", "3>3", "3>4", "4>2", "3", "4"),
                List.of()), childrenAfterRemoving("0>3", "3>3", "3>4", "4>4", "4>2"));
    }

    @Test
    void aDisabledConnectionKeepsANode() {
        assertEquals(Set.of(
                List.of("3>2", "0>2", "3"),
                List.of("0>2"),
                List.of("0>3", "3>2", "3")), childrenAfterRemoving("0>3", "3>2 off", "0>2"));
    }

    @Test
    void removingWhatLeadsNowhereNeverChangesTheOutputs() {
        for (BrainKind kind : List.of(FORWARD, MEMORY)) {
            var neat = Neat.create(busy(kind).removeConnectionProbability(0).build(), 21);
            // Uses no numbers of its own, so it can work on the genomes of the other one.
            var mutation = new Mutation(still(3, 2, kind).removeConnectionProbability(1).build(),
                    new InnovationHistory(6), new SeededRandom(22));
            int alsoRemoved = 0;
            for (Genome parent : lineage(neat, 40)) {
                for (int i = 0; i < 20; i++) {
                    Genome child = mutation.mutate(parent);
                    var gone = new ArrayList<>(parent.connections());
                    gone.removeAll(child.connections());
                    alsoRemoved += gone.size() - 1;
                    // The child behaves like the parent without one connection, whatever else is gone.
                    assertTrue(gone.stream().anyMatch(one -> {
                        var rest = new ArrayList<>(parent.connections());
                        rest.remove(one);
                        return sameOutputs(Genome.of(kind, parent.nodes(), rest), child);
                    }), () -> parent + " became " + child);
                }
            }
            assertTrue(alsoRemoved > 0);
        }
    }

    private static boolean sameOutputs(Genome a, Genome b) {
        Brain first = Brain.of(a);
        Brain second = Brain.of(b);
        for (int i = 0; i < 10; i++) {
            if (!Arrays.equals(first.tick(Math.sin(i), 1, -0.1 * i), second.tick(Math.sin(i), 1, -0.1 * i))) {
                return false;
            }
        }
        return true;
    }

    @Test
    void removesTheOnlyConnectionAndThenDoesNothing() {
        var neat = Neat.create(still(1, 1, FORWARD).removeConnectionProbability(1).build(), 13);
        var genomes = lineage(neat, 3);
        assertEquals(1, genomes.get(0).connections().size());
        assertEquals(List.of(), genomes.get(1).connections());
        assertEquals(List.of(), genomes.get(2).connections());
    }

    @Test
    void enablesOneDisabledConnection() {
        var neat = Neat.create(still(1, 1, FORWARD).enableConnectionProbability(1).build(), 14);
        var parent = neat.newGenome();
        var disabled = Genome.of(FORWARD, parent.nodes(), parent.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), c.weight(), false))
                .toList());
        var once = neat.mutate(disabled);
        assertEquals(1, once.connections().stream().filter(ConnectionGene::enabled).count());
        assertEquals(parent, neat.mutate(once));
        assertEquals(parent, neat.mutate(parent));
    }

    @Test
    void changesTheActivationOfHiddenNodesOnly() {
        var neat = Neat.create(still(1, 1, FORWARD)
                .addNodeProbability(1)
                .changeActivationProbability(1)
                .hiddenActivations(List.of(Activation.TANH, Activation.SINE))
                .build(), 15);
        var activations = new HashMap<Integer, HashSet<Activation>>();
        for (Genome genome : lineage(neat, 50)) {
            for (NodeGene node : genome.nodes()) {
                if (node.type() == NodeType.HIDDEN) {
                    activations.computeIfAbsent(node.id(), id -> new HashSet<>()).add(node.activation());
                } else if (node.type() == NodeType.OUTPUT) {
                    assertEquals(Activation.STEEP_SIGMOID, node.activation());
                }
            }
        }
        assertTrue(activations.values().stream().anyMatch(seen -> seen.size() == 2), activations.toString());
        var fixed = Neat.create(still(1, 1, FORWARD).changeActivationProbability(1).build(), 15);
        var genome = fixed.newGenome();
        assertEquals(genome, fixed.mutate(genome));
    }

    @Test
    void changingAnActivationPreservesKeep() {
        var hidden = new NodeGene(3, NodeType.HIDDEN, Activation.TANH, new SplitOrigin(0, 0), 0.5);
        var parent = Genome.of(MEMORY, List.of(new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(1, NodeType.BIAS, Activation.IDENTITY, null),
                new NodeGene(2, NodeType.OUTPUT, Activation.TANH, null, 0.75), hidden), List.of());
        var mutation = new Mutation(still(1, 1, MEMORY).changeActivationProbability(1)
                .hiddenActivations(List.of(Activation.SINE)).build(), new InnovationHistory(3), new SeededRandom(1));
        var nodes = new ArrayList<>(parent.nodes());
        nodes.set(3, hidden.withActivation(Activation.SINE));
        assertEquals(nodes, mutation.mutate(parent).nodes());
    }

    /** Two inputs, the bias, two outputs and two hidden nodes, which are the ids 3 to 6 with these values. */
    private static Genome keeping(double... keep) {
        var nodes = List.of(new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(1, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(2, NodeType.BIAS, Activation.IDENTITY, null),
                new NodeGene(3, NodeType.OUTPUT, Activation.TANH, null, keep[0]),
                new NodeGene(4, NodeType.OUTPUT, Activation.TANH, null, keep[1]),
                new NodeGene(5, NodeType.HIDDEN, Activation.RELU, new SplitOrigin(0, 0), keep[2]),
                new NodeGene(6, NodeType.HIDDEN, Activation.SINE, new SplitOrigin(1, 0), keep[3]));
        return Genome.of(MEMORY, nodes, List.of(new ConnectionGene(0, 0, 3, 0.5, true)));
    }

    /** {@return a mutation that changes {@code keep} every time, and nothing else} */
    private static Mutation changingKeep(double limit, long seed) {
        return new Mutation(still(2, 2, MEMORY).changeKeepProbability(1).keepLimit(limit).build(),
                new InnovationHistory(5), new SeededRandom(seed));
    }

    /** {@return the only node of the child that differs from the parent, after checking that only its keep does} */
    private static NodeGene changedNode(Genome parent, Genome child) {
        var changed = new ArrayList<>(child.nodes());
        changed.removeAll(parent.nodes());
        assertEquals(1, changed.size(), child.toString());
        NodeGene node = changed.getFirst();
        var expected = new ArrayList<>(parent.nodes());
        expected.set(node.id(), expected.get(node.id()).withKeep(node.keep()));
        assertEquals(Genome.of(parent.brainKind(), expected, parent.connections()), child);
        return node;
    }

    // A node with 0.9 remembers 10 steps, which is halfway from 1 to 100 on a logarithmic scale, and one with 0.8
    // remembers 5, halfway from 1 to 25.
    @ParameterizedTest
    @CsvSource({"0.99, 0.9", "0.96, 0.8"})
    void givesOneNodeANewKeep(double limit, double halfway) {
        var parent = keeping(0, 0, 0, 0);
        var mutation = changingKeep(limit, 21);
        int[] changes = new int[7];
        int below = 0;
        for (int i = 0; i < 10_000; i++) {
            NodeGene node = changedNode(parent, mutation.mutate(parent));
            assertTrue(node.keep() >= 0 && node.keep() <= limit, node.toString());
            changes[node.id()]++;
            if (node.keep() < halfway) {
                below++;
            }
        }
        assertEquals(0.5, below / 10_000.0, 0.03);
        for (int id = 3; id <= 6; id++) {
            assertEquals(2500, changes[id], 200, Arrays.toString(changes));
        }
    }

    @Test
    void usuallyNudgesAKeepThatIsNotZero() {
        var parent = keeping(0.9, 0.9, 0.9, 0.9);
        var mutation = changingKeep(0.99, 22);
        int near = 0;
        for (int i = 0; i < 10_000; i++) {
            double steps = 1 / (1 - changedNode(parent, mutation.mutate(parent)).keep());
            if (Math.abs(Math.log(steps / 10)) < 1) {
                near++;
            }
        }
        // A nudge stays that near in 95.4% of cases, being two standard deviations, and a new value in 2 / log(100).
        assertEquals(0.9 * 0.954 + 0.1 * 0.434, near / 10_000.0, 0.02);
    }

    @Test
    void keepStaysInItsRangeAndReturnsToZeroAtTimes() {
        var mutation = changingKeep(0.99, 23);
        var genome = keeping(0, 0, 0, 0);
        int returns = 0;
        int atLimit = 0;
        for (int i = 0; i < 10_000; i++) {
            var child = mutation.mutate(genome);
            for (int id = 3; id <= 6; id++) {
                double before = genome.nodes().get(id).keep();
                double after = child.nodes().get(id).keep();
                assertTrue(after >= 0 && after <= 0.99, child.toString());
                returns += before > 0 && after == 0 ? 1 : 0;
                atLimit += before < 0.99 && after == 0.99 ? 1 : 0;
            }
            genome = child;
        }
        assertTrue(returns > 100, "returned to 0 " + returns + " times");
        assertTrue(atLimit > 100, "reached the limit " + atLimit + " times");
    }

    @Test
    void aKeepLimitOfZeroLeavesEverythingAtZero() {
        var parent = keeping(0, 0, 0, 0);
        var mutation = changingKeep(0, 24);
        for (int i = 0; i < 1000; i++) {
            assertEquals(parent, mutation.mutate(parent));
        }
    }

    @Test
    void limitsAKeepAboveTheLimitOnlyWhenItsNodeMutates() {
        for (double limit : new double[] {0, 0.5}) {
            var parent = keeping(0.999, 0.9, 0.95, Math.nextDown(1.0));
            var mutation = changingKeep(limit, 25);
            for (int i = 0; i < 1000; i++) {
                NodeGene node = changedNode(parent, mutation.mutate(parent));
                assertTrue(node.keep() <= limit, node.toString());
            }
        }
    }

    @Test
    void changesKeepAfterEverythingElse() {
        var settings = busy(MEMORY).build();
        for (int seed = 0; seed < 100; seed++) {
            var plain = Neat.create(settings, seed);
            var child = plain.mutate(plain.newGenome());
            var keeping = Neat.create(settings.toBuilder().changeKeepProbability(1).build(), seed);
            var other = keeping.mutate(keeping.newGenome());
            assertEquals(child.connections(), other.connections());
            changedNode(child, other);
        }
    }

    @Test
    void sameSeedGivesTheSameGenomes() {
        var settings = busy(MEMORY).build();
        assertEquals(lineage(Neat.create(settings, 16), 300), lineage(Neat.create(settings, 16), 300));
        assertNotEquals(lineage(Neat.create(settings, 16), 300), lineage(Neat.create(settings, 17), 300));
    }

    @Test
    void rejectsParentsThatDontBelongToThisRun() {
        var neat = Neat.create(still(2, 1, FORWARD).build(), 18);
        neat.newGenome();
        assertRejected(neat, null, "parent");
        assertRejected(neat, Neat.create(still(1, 1, FORWARD).build(), 18).newGenome(), "inputs");
        assertRejected(neat, Neat.create(still(2, 2, FORWARD).build(), 18).newGenome(), "outputs");
        assertRejected(neat, Neat.create(still(2, 1, MEMORY).build(), 18).newGenome(), "brain kind");

        var other = Neat.create(still(2, 1, FORWARD).addNodeProbability(1).build(), 18);
        assertRejected(neat, other.mutate(other.newGenome()), "this Neat");
        var own = neat.newGenome();
        var first = own.connections().getFirst();
        var renumbered = new ArrayList<>(own.connections());
        renumbered.set(0, new ConnectionGene(99, first.source(), first.target(), first.weight(), true));
        assertRejected(neat, Genome.of(FORWARD, own.nodes(), renumbered), "99");
    }

    private static void assertRejected(Neat neat, Genome parent, String named) {
        var thrown = assertThrows(IllegalArgumentException.class, () -> neat.mutate(parent));
        assertTrue(thrown.getMessage().contains(named), thrown.getMessage());
    }
}
