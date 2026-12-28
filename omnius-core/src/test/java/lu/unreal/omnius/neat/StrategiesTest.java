package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import org.junit.jupiter.api.Test;

/** Mutation and crossover that the caller wrote. */
class StrategiesTest {
    private static final BrainKind FORWARD = BrainKind.withoutMemory();
    private static final BrainKind MEMORY = BrainKind.withMemory();

    private static Settings.Builder busy(BrainKind kind) {
        return Settings.builder(3, 2, kind).addNodeProbability(0.3).addConnectionProbability(0.5)
                .removeConnectionProbability(0.2).changeActivationProbability(0.2)
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU));
    }

    /** {@return a Neat with two inputs (0 and 1), the bias (2) and an output (3), whose mutation is the given one} */
    private static Neat neat(BrainKind kind, MutationStrategy mutation) {
        return Neat.create(Settings.builder(2, 1, kind).weightLimit(3).keepLimit(0.9).build(), 1,
                Strategies.standard().withMutation(mutation));
    }

    private static Genome edited(BrainKind kind, Consumer<GenomeEditor> edit) {
        var neat = neat(kind, edit::accept);
        Genome parent = neat.newGenome();
        Genome before = Genome.of(kind, parent.nodes(), parent.connections());
        Genome child = neat.mutate(parent);
        assertEquals(before, parent);
        neat.distance(child, child); // rejects a child that doesn't match
        return child;
    }

    /** Checks that a change is rejected and leaves the genome as it was. */
    private static void assertRejected(BrainKind kind, String message, Consumer<GenomeEditor> edit) {
        edited(kind, genome -> {
            var nodes = genome.nodes();
            var connections = genome.connections();
            var failure = assertThrows(IllegalArgumentException.class, () -> edit.accept(genome));
            assertTrue(failure.getMessage().contains(message), failure.getMessage());
            assertEquals(nodes, genome.nodes());
            assertEquals(connections, genome.connections());
        });
    }

    @Test
    void callingTheStandardOnesGivesTheSameAsNoStrategies() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            var usual = Neat.create(busy(kind).build(), 5);
            var custom = Neat.create(busy(kind).build(), 5, Strategies.standard()
                    .withMutation(GenomeEditor::standard)
                    .withCrossover((first, second, dominance, context) -> context.standard(first, second, dominance)));
            Genome a = usual.newGenome();
            Genome b = usual.newGenome();
            Genome c = custom.newGenome();
            Genome d = custom.newGenome();
            for (int i = 0; i < 200; i++) {
                a = usual.mutate(a);
                b = usual.breed(a, b, Dominance.values()[i % 3]);
                c = custom.mutate(c);
                d = custom.breed(c, d, Dominance.values()[i % 3]);
                assertEquals(a, c);
                assertEquals(b, d);
            }
        }
    }

    @Test
    void strategiesDontAffectEachOther() {
        var noMutation = Strategies.standard().withMutation(genome -> { });
        var both = noMutation.withCrossover((first, second, dominance, context) -> second);
        var neat = Neat.create(busy(FORWARD).build(), 2, both);
        Genome a = neat.newGenome();
        Genome b = neat.newGenome();
        assertEquals(a, neat.mutate(a));
        assertSame(b, neat.crossover(a, b, Dominance.FIRST));
        assertEquals(b, neat.breed(a, b));

        var usualCrossover = Neat.create(busy(FORWARD).build(), 2, noMutation);
        Genome c = usualCrossover.newGenome();
        Genome d = usualCrossover.newGenome();
        assertNotEquals(d, usualCrossover.breed(c, d));
        // The shared standard strategies have not changed.
        var standard = Neat.create(busy(FORWARD).build(), 2, Strategies.standard());
        Genome e = standard.newGenome();
        assertNotEquals(e, standard.mutate(e));
    }

    @Test
    void singleStepsHappenWhateverTheirProbability() {
        var off = Settings.builder(2, 1, MEMORY).initialConnections(InitialConnections.NONE).mutateWeightsProbability(0)
                .addNodeProbability(0).addConnectionProbability(0).enableConnectionProbability(0).build();
        var sizes = new ArrayList<Integer>();
        var neat = Neat.create(off, 3, Strategies.standard().withMutation(genome -> {
            // Nothing to work on yet.
            genome.mutateWeights();
            genome.removeRandomConnection();
            genome.enableRandomConnection();
            genome.addRandomNode();
            genome.changeRandomActivation();
            sizes.add(genome.connections().size());
            genome.addRandomConnection();
            sizes.add(genome.connections().size());
            double weight = genome.connections().get(0).weight();
            genome.mutateWeights();
            assertNotEquals(weight, genome.connections().get(0).weight());
            genome.addRandomNode();
            sizes.add(genome.connections().size());
            assertFalse(genome.connections().get(0).enabled());
            genome.enableRandomConnection();
            assertTrue(genome.connections().get(0).enabled());
            genome.changeRandomKeep();
            assertEquals(1, genome.nodes().stream().filter(node -> node.keep() > 0).count());
            genome.removeRandomConnection();
            assertTrue(genome.connections().size() < 3);
        }));
        neat.mutate(neat.newGenome());
        assertEquals(List.of(0, 1, 3), sizes);
        assertEquals(0, edited(FORWARD, GenomeEditor::changeRandomKeep).nodes().get(3).keep());
    }

    @Test
    void changesCertainConnections() {
        Genome child = edited(FORWARD, genome -> {
            genome.setWeight(0, 1.5);
            genome.setWeight(1, 100);
            genome.setEnabled(1, false);
            genome.setWeight(2, -100);
        });
        assertEquals(List.of(new ConnectionGene(0, 0, 3, 1.5, true), new ConnectionGene(1, 1, 3, 3, false),
                new ConnectionGene(2, 2, 3, -3, true)), child.connections());
        assertRejected(FORWARD, "no connection 7", genome -> genome.setWeight(7, 1));
        assertRejected(FORWARD, "no connection 7", genome -> genome.setEnabled(7, true));
        for (double weight : new double[] {Double.NaN, Double.POSITIVE_INFINITY}) {
            assertRejected(FORWARD, "weight must be finite", genome -> genome.setWeight(0, weight));
        }
    }

    @Test
    void splitsConnectionsAndConnectsAndRemovesNodes() {
        Genome child = edited(FORWARD, genome -> {
            genome.setWeight(0, 2);
            int node = genome.splitConnection(0, Activation.SINE);
            assertEquals(4, node);
            assertTrue(genome.canConnect(1, node));
            assertEquals(5, genome.addConnection(1, node, -9));
            assertFalse(genome.canConnect(1, node));
        });
        assertEquals(new NodeGene(4, NodeType.HIDDEN, Activation.SINE, child.nodes().get(4).origin()),
                child.nodes().get(4));
        assertEquals(new ConnectionGene(0, 0, 3, 2, false), child.connections().get(0));
        assertEquals(List.of(new ConnectionGene(3, 0, 4, 1, true), new ConnectionGene(4, 4, 3, 2, true),
                new ConnectionGene(5, 1, 4, -3, true)), child.connections().subList(3, 6));

        // Without its way to the output, the node goes too, and with it the connections into it.
        Genome without = edited(FORWARD, genome -> {
            int node = genome.splitConnection(0, Activation.SINE);
            genome.removeConnection(genome.connections().getLast().innovation());
            assertEquals(-1, genome.nodes().stream().filter(n -> n.id() == node).findAny().map(n -> 1).orElse(-1));
        });
        assertEquals(3, without.connections().size());

        assertRejected(FORWARD, "no connection 7", genome -> genome.splitConnection(7, Activation.SINE));
        assertRejected(FORWARD, "activation must not be null", genome -> genome.splitConnection(0, null));
        edited(FORWARD, genome -> {
            genome.setEnabled(0, false);
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> genome.splitConnection(0, Activation.SINE));
            assertTrue(failure.getMessage().contains("is disabled"), failure.getMessage());
        });
    }

    @Test
    void onlyAddsConnectionsThatTheBrainKindAllows() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            edited(kind, genome -> {
                int first = genome.splitConnection(0, Activation.TANH);
                int second = genome.splitConnection(genome.connections().getLast().innovation(), Activation.TANH);
                // Now 0 > first > second > 3, the output.
                assertTrue(genome.canConnect(first, 3) == false, "a disabled connection counts");
                assertEquals(kind.memory(), genome.canConnect(second, first));
                assertEquals(kind.memory(), genome.canConnect(first, first));
                assertEquals(kind.memory(), genome.canConnect(3, first));
                assertEquals(kind.memory(), genome.canConnect(3, 3));
                assertTrue(genome.canConnect(0, second));
                for (int[] pair : new int[][] {{first, 0}, {first, 2}, {0, 99}, {99, 3}, {0, 3}, {-1, 3}}) {
                    assertFalse(genome.canConnect(pair[0], pair[1]), pair[0] + ">" + pair[1]);
                    assertThrows(IllegalArgumentException.class, () -> genome.addConnection(pair[0], pair[1], 1));
                }
            });
        }
        assertRejected(FORWARD, "weight must be finite", genome -> genome.addConnection(0, 3, Double.NaN));
    }

    @Test
    void theSameChangeGetsTheSameNumberInEveryGenome() {
        var neat = neat(MEMORY, genome -> genome.addConnection(3, genome.splitConnection(1, Activation.TANH), 1));
        Genome a = neat.mutate(neat.newGenome());
        Genome b = neat.mutate(neat.newGenome());
        assertEquals(a.nodes(), b.nodes());
        assertEquals(a.connections().stream().map(ConnectionGene::innovation).toList(),
                b.connections().stream().map(ConnectionGene::innovation).toList());
    }

    @Test
    void changesCertainNodes() {
        Genome child = edited(MEMORY, genome -> {
            genome.setActivation(3, Activation.GAUSSIAN);
            genome.setKeep(3, 0.5);
        });
        assertEquals(Activation.GAUSSIAN, child.nodes().get(3).activation());
        assertEquals(0.5, child.nodes().get(3).keep());
        assertEquals(0.9, edited(MEMORY, genome -> genome.setKeep(3, 0.99)).nodes().get(3).keep());
        assertEquals(0, edited(FORWARD, genome -> genome.setKeep(3, 0)).nodes().get(3).keep());
        for (double keep : new double[] {-0.1, 1, Double.NaN}) {
            assertRejected(MEMORY, "keep must be at least 0", genome -> genome.setKeep(3, keep));
        }
        assertRejected(FORWARD, "without memory", genome -> genome.setKeep(3, 0.5));
        assertRejected(MEMORY, "neither a hidden nor an output", genome -> genome.setKeep(0, 0.5));
        assertRejected(MEMORY, "neither a hidden nor an output", genome -> genome.setActivation(2, Activation.TANH));
        assertRejected(MEMORY, "no node 9", genome -> genome.setActivation(9, Activation.TANH));
        assertRejected(MEMORY, "activation must not be null", genome -> genome.setActivation(3, null));
    }

    @Test
    void listsDontChangeWhileTheGenomeIsEdited() {
        Genome child = edited(FORWARD, genome -> {
            var before = genome.connections();
            for (ConnectionGene connection : before) {
                genome.splitConnection(connection.innovation(), Activation.TANH);
            }
            assertEquals(3, before.size());
            assertThrows(UnsupportedOperationException.class, () -> before.remove(0));
            assertThrows(UnsupportedOperationException.class, () -> genome.nodes().remove(0));
        });
        assertEquals(9, child.connections().size());
        assertEquals(7, child.nodes().size());
    }

    @Test
    void connectionsCanBeRemovedWhileGoingThroughThem() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            Genome child = edited(kind, genome -> {
                int node = genome.splitConnection(0, Activation.TANH);
                var before = genome.connections();
                assertTrue(genome.hasNode(node));
                // The last one leads out of the new node, so the one into it goes at the same time.
                int gone = before.get(before.size() - 2).innovation();
                assertTrue(genome.removeConnection(before.getLast().innovation()));
                assertFalse(genome.hasConnection(gone));
                assertFalse(genome.hasNode(node));
                assertFalse(genome.removeConnection(gone));
                assertTrue(genome.hasConnection(0));
                for (ConnectionGene connection : before) {
                    genome.removeConnection(connection.innovation());
                }
            });
            assertEquals(List.of(), child.connections());
            assertEquals(4, child.nodes().size());
        }
    }

    @Test
    void randomEditsNeverGiveAnInvalidGenome() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            var neat = Neat.create(busy(kind).weightLimit(4).build(), 8, Strategies.standard().withMutation(genome -> {
                for (int i = 0; i < 6; i++) {
                    randomEdit(genome);
                }
            }));
            Genome genome = neat.newGenome();
            for (int i = 0; i < 3000; i++) {
                genome = i % 50 == 0 ? neat.newGenome() : neat.breed(genome, neat.mutate(genome));
                assertEquals(0, neat.distance(genome, genome));
                assertEquals(genome, Genome.fromJson(genome.toJson()));
                assertTrue(genome.connections().stream().allMatch(gene -> Math.abs(gene.weight()) <= 4));
            }
        }
    }

    /** Makes one change, or tries one that has to be rejected. */
    private static void randomEdit(GenomeEditor genome) {
        var random = genome.random();
        int connection = random.nextInt(-1, 40);
        int node = random.nextInt(-1, 20);
        int other = random.nextInt(-1, 20);
        var before = genome.connections();
        var nodesBefore = genome.nodes();
        try {
            switch (random.nextInt(10)) {
                case 0 -> genome.setWeight(connection, random.nextGaussian() * 5);
                case 1 -> genome.setEnabled(connection, random.nextBoolean());
                case 2, 3 -> {
                    boolean possible = genome.canConnect(node, other);
                    try {
                        genome.addConnection(node, other, genome.newWeight());
                        assertTrue(possible);
                    } catch (IllegalArgumentException e) {
                        assertFalse(possible);
                    }
                }
                case 4 -> genome.removeConnection(connection);
                case 5 -> genome.splitConnection(connection, Activation.SINE);
                case 6 -> genome.setActivation(node, Activation.RELU);
                case 7 -> genome.setKeep(node, random.nextDouble());
                case 8 -> genome.standard();
                default -> genome.addRandomConnection();
            }
        } catch (IllegalArgumentException e) {
            assertEquals(before, genome.connections());
            assertEquals(nodesBefore, genome.nodes());
        }
    }

    @Test
    void anEditorCantBeUsedAfterwards() {
        var kept = new AtomicReference<GenomeEditor>();
        var neat = neat(FORWARD, genome -> {
            kept.set(genome);
            if (genome.connections().size() < 3) {
                throw new IllegalCallerException("failed");
            }
        });
        Genome parent = neat.newGenome();
        neat.mutate(parent);
        assertThrows(IllegalStateException.class, () -> kept.get().setWeight(0, 1));
        assertThrows(IllegalStateException.class, () -> kept.get().standard());
        assertThrows(IllegalStateException.class, () -> kept.get().connections());

        assertThrows(IllegalCallerException.class, () -> neat.mutate(Genomes.only(parent, 0)));
        assertThrows(IllegalStateException.class, () -> kept.get().random());
        assertEquals(parent, neat.mutate(parent));
    }

    @Test
    void crossoverGetsTheParentsAndTheDominance() {
        var seen = new ArrayList<Object>();
        var neat = Neat.create(busy(FORWARD).build(), 4, Strategies.standard()
                .withCrossover((first, second, dominance, context) -> {
                    seen.addAll(List.of(first, second, dominance, context.settings(), context.random()));
                    return first;
                }));
        Genome a = neat.newGenome();
        Genome b = neat.newGenome();
        neat.crossover(a, b, Dominance.SECOND);
        assertEquals(List.of(a, b, Dominance.SECOND, neat.settings(), neat.random()), seen);
    }

    @Test
    void rejectsAChildThatDoesntMatch() {
        var child = new AtomicReference<Genome>();
        var neat = Neat.create(busy(FORWARD).build(), 4,
                Strategies.standard().withCrossover((first, second, dominance, context) -> child.get()));
        Genome a = neat.newGenome();
        var stranger = Neat.create(Settings.builder(3, 2, FORWARD).addNodeProbability(1).build(), 1);
        for (Genome wrong : new Genome[] {null, Neat.create(Settings.builder(1, 1, FORWARD).build(), 1).newGenome(),
                stranger.mutate(stranger.newGenome())}) {
            child.set(wrong);
            var failure = assertThrows(IllegalArgumentException.class, () -> neat.crossover(a, a, Dominance.FIRST));
            assertTrue(failure.getMessage().startsWith("the child of the crossover strategy"), failure.getMessage());
            assertThrows(IllegalArgumentException.class, () -> neat.breed(a, a));
        }
    }

    @Test
    void rejectsMissingStrategies() {
        var settings = busy(FORWARD).build();
        assertThrows(IllegalArgumentException.class, () -> Neat.create(settings, 1, (Strategies) null));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(null, 1, Strategies.standard()));
        assertThrows(IllegalArgumentException.class, () -> Strategies.standard().withMutation(null));
        assertThrows(IllegalArgumentException.class, () -> Strategies.standard().withCrossover(null));
        String json = Neat.create(settings, 1).toJson();
        assertThrows(IllegalArgumentException.class, () -> Neat.fromJson(json, null));
    }

    @Test
    void averagesTheWeightsOfMatchingConnections() {
        for (var dominance : Dominance.values()) {
            var neat = Neat.create(Settings.builder(2, 1, FORWARD).averageWeightsProbability(1).build(), 1);
            Genome base = neat.newGenome();
            Genome a = Genomes.genes(base, true, 1, -2, 5);
            Genome b = Genomes.genes(base, true, 2, 4, 5);
            assertEquals(List.of(1.5, 1.0, 5.0),
                    neat.crossover(a, b, dominance).connections().stream().map(ConnectionGene::weight).toList());
        }
    }

    @Test
    void averagesAsOftenAsTheProbabilitySays() {
        var neat = Neat.create(Settings.builder(9, 1, FORWARD).averageWeightsProbability(0.3).build(), 1);
        Genome base = neat.newGenome();
        Genome a = Genomes.genes(base, true, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1);
        Genome b = Genomes.genes(base, true, 3, 3, 3, 3, 3, 3, 3, 3, 3, 3);
        int averaged = 0;
        for (int i = 0; i < 2000; i++) {
            long means = neat.crossover(a, b, Dominance.NEITHER).connections().stream()
                    .filter(connection -> connection.weight() == 2).count();
            // All or none.
            assertTrue(means == 0 || means == 10);
            averaged += means == 10 ? 1 : 0;
        }
        assertEquals(600, averaged, 80);
    }

    @Test
    void averagingKeepsUnmatchedAndDisabledConnectionsAsUsual() {
        var neat = Neat.create(Settings.builder(2, 1, FORWARD).averageWeightsProbability(1).keepDisabledProbability(1)
                .build(), 1);
        Genome base = Genomes.genes(neat.newGenome(), true, 1, 1, 1);
        Genome a = Genomes.only(base, 0, 1);
        Genome b = Genomes.only(Genomes.genes(base, false, 3, 3, 3), 1, 2);
        assertEquals(List.of(new ConnectionGene(0, 0, 3, 1, true), new ConnectionGene(1, 1, 3, 2, false)),
                neat.crossover(a, b, Dominance.FIRST).connections());
        assertEquals(List.of(new ConnectionGene(1, 1, 3, 2, false), new ConnectionGene(2, 2, 3, 3, false)),
                neat.crossover(a, b, Dominance.SECOND).connections());
    }
}
