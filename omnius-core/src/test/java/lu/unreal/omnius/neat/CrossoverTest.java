package lu.unreal.omnius.neat;

import static lu.unreal.omnius.neat.Genomes.genes;
import static lu.unreal.omnius.neat.Genomes.only;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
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

class CrossoverTest {
    private static final BrainKind FORWARD = BrainKind.withoutMemory();
    private static final BrainKind MEMORY = BrainKind.withMemory();

    private static Settings.Builder busy(BrainKind kind) {
        return Settings.builder(3, 2, kind)
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU, Activation.SINE))
                .addNodeProbability(0.3)
                .addConnectionProbability(0.6)
                .removeConnectionProbability(0.1)
                .changeActivationProbability(0.2)
                .enableConnectionProbability(0.2);
    }

    /** {@return genomes that have drifted apart along separate lines from the same start} */
    private static List<Genome> population(Neat neat, int size, int generations) {
        Genome start = neat.newGenome();
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < size; i++) {
            Genome genome = start;
            for (int g = 0; g < generations; g++) {
                genome = neat.mutate(genome);
            }
            genomes.add(genome);
        }
        return genomes;
    }

    private static Set<Integer> numbers(Genome genome) {
        return genome.connections().stream().map(ConnectionGene::innovation).collect(Collectors.toSet());
    }

    private static List<Integer> ids(Genome genome) {
        return genome.nodes().stream().map(NodeGene::id).toList();
    }

    private static Genome copy(Genome genome) {
        return Genome.of(genome.brainKind(), new ArrayList<>(genome.nodes()), new ArrayList<>(genome.connections()));
    }

    @Test
    void givesTheChildTheStructureOfTheDominantParent() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            var neat = Neat.create(busy(kind).build(), 1);
            var genomes = population(neat, 20, 30);
            for (int i = 0; i + 1 < genomes.size(); i++) {
                Genome a = genomes.get(i);
                Genome b = genomes.get(i + 1);
                for (var dominance : List.of(Dominance.FIRST, Dominance.SECOND)) {
                    Genome dominant = dominance == Dominance.FIRST ? a : b;
                    Genome child = neat.crossover(a, b, dominance);
                    assertEquals(dominant.nodes(), child.nodes());
                    assertEquals(numbers(dominant), numbers(child));
                }
            }
        }
    }

    @Test
    void takesMatchingWeightsFromEitherParentAndActivationsFromTheDominantOne() {
        var neat = Neat.create(busy(FORWARD).addNodeProbability(1).addConnectionProbability(0)
                .removeConnectionProbability(0).changeActivationProbability(0).build(), 2);
        var base = neat.mutate(neat.newGenome());
        var a = genes(base, true, filled(base, 1));
        var nodes = a.nodes().stream()
                .map(n -> n.type() == NodeType.HIDDEN || n.type() == NodeType.OUTPUT
                        ? new NodeGene(n.id(), n.type(), Activation.GAUSSIAN, n.origin()) : n)
                .toList();
        var b = Genome.of(FORWARD, nodes, genes(base, true, filled(base, 2)).connections());

        var activations = new HashSet<List<NodeGene>>();
        var weights = new HashSet<Double>();
        for (int i = 0; i < 100; i++) {
            assertEquals(a.nodes(), neat.crossover(a, b, Dominance.FIRST).nodes());
            var child = neat.crossover(a, b, Dominance.SECOND);
            assertEquals(b.nodes(), child.nodes());
            child.connections().forEach(c -> weights.add(c.weight()));
            activations.add(neat.crossover(a, b, Dominance.NEITHER).nodes());
        }
        assertEquals(Set.of(1.0, 2.0), weights);
        // Three nodes, each with either of two functions.
        assertEquals(8, activations.size());
    }

    @Test
    void inheritsKeepTogetherWithTheActivation() {
        var neat = Neat.create(busy(MEMORY).addNodeProbability(1).addConnectionProbability(0)
                .removeConnectionProbability(0).changeActivationProbability(0).build(), 2);
        var base = neat.mutate(neat.newGenome());
        var sameActivation = List.of(withNodes(base, Activation.TANH, 0.25), withNodes(base, Activation.TANH, 0.75));
        var bothDiffer = List.of(withNodes(base, Activation.TANH, 0.25), withNodes(base, Activation.SINE, 0.75));
        for (var parents : List.of(sameActivation, bothDiffer)) {
            var a = parents.get(0);
            var b = parents.get(1);
            var inherited = new HashSet<List<NodeGene>>();
            for (int i = 0; i < 100; i++) {
                assertEquals(a.nodes(), neat.crossover(a, b, Dominance.FIRST).nodes());
                assertEquals(b.nodes(), neat.crossover(a, b, Dominance.SECOND).nodes());
                var nodes = neat.crossover(a, b, Dominance.NEITHER).nodes();
                for (int position = 0; position < nodes.size(); position++) {
                    NodeGene node = nodes.get(position);
                    assertTrue(node.equals(a.nodes().get(position)) || node.equals(b.nodes().get(position)),
                            node.toString());
                }
                inherited.add(nodes);
            }
            // Three nodes, each whole from either parent.
            assertEquals(8, inherited.size());
        }
    }

    /** {@return the genome with this activation and keep for its output and hidden nodes} */
    private static Genome withNodes(Genome genome, Activation activation, double keep) {
        return Genome.of(genome.brainKind(), genome.nodes().stream()
                .map(n -> n.type() == NodeType.HIDDEN || n.type() == NodeType.OUTPUT
                        ? n.withActivation(activation).withKeep(keep) : n)
                .toList(), genome.connections());
    }

    private static double[] filled(Genome genome, double weight) {
        return genome.connections().stream().mapToDouble(c -> weight).toArray();
    }

    @Test
    void takesOtherGenesFromBothParentsWithoutADominantOne() {
        var neat = Neat.create(busy(FORWARD).build(), 3);
        var all = neat.newGenome();
        var a = only(all, 0, 1, 2, 3);
        var b = only(all, 2, 3, 4, 5);
        var children = new HashSet<Set<Integer>>();
        for (int i = 0; i < 500; i++) {
            var child = numbers(neat.crossover(a, b, Dominance.NEITHER));
            assertTrue(child.containsAll(Set.of(2, 3)));
            children.add(child);
        }
        // Each of the four other genes is there or not.
        assertEquals(16, children.size());
    }

    @Test
    void keepsAGeneDisabledInOneParentUsuallyDisabled() {
        var neat = Neat.create(Settings.builder(1, 1, FORWARD).build(), 4);
        var all = neat.newGenome();
        var enabled = genes(all, true, 1, 1);
        var disabled = genes(all, false, 1, 1);
        for (var parents : List.of(List.of(enabled, disabled), List.of(disabled, enabled),
                List.of(disabled, disabled), List.of(only(disabled, 0), only(enabled, 1)))) {
            int count = 0;
            for (int i = 0; i < 10_000; i++) {
                var child = neat.crossover(parents.get(0), parents.get(1), Dominance.FIRST);
                count += child.connections().getFirst().enabled() ? 0 : 1;
            }
            assertTrue(count > 7200 && count < 7800, "disabled " + count);
        }
        assertEquals(enabled, neat.crossover(enabled, enabled, Dominance.NEITHER));
    }

    @Test
    void followsTheKeepDisabledProbability() {
        for (double probability : new double[] {0, 1}) {
            var neat = Neat.create(Settings.builder(1, 1, FORWARD).keepDisabledProbability(probability).build(), 4);
            var all = neat.newGenome();
            var disabled = genes(all, false, 1, 1);
            var child = neat.crossover(disabled, genes(all, true, 1, 1), Dominance.NEITHER);
            assertTrue(child.connections().stream().allMatch(c -> c.enabled() == (probability == 0)));
        }
    }

    @Test
    void breedsAGenomeWithItself() {
        var neat = Neat.create(busy(FORWARD).enableConnectionProbability(0).build(), 5);
        for (Genome genome : population(neat, 10, 30)) {
            var child = neat.crossover(genome, genome, Dominance.NEITHER);
            assertEquals(genome.nodes(), child.nodes());
            assertEquals(numbers(genome), numbers(child));
            assertEquals(0, neat.distance(genome, child));
            neat.breed(genome, genome);
        }
    }

    @Test
    void breedsByCrossingAndThenMutating() {
        var settings = busy(MEMORY).build();
        var one = Neat.create(settings, 6);
        var two = Neat.create(settings, 6);
        var first = population(one, 2, 20);
        assertEquals(first, population(two, 2, 20));
        Genome a = first.get(0);
        Genome b = first.get(1);
        for (var dominance : Dominance.values()) {
            assertEquals(two.mutate(two.crossover(a, b, dominance)), one.breed(a, b, dominance));
        }
        assertEquals(two.breed(a, b, Dominance.NEITHER), one.breed(a, b));
    }

    @Test
    void changesNoParent() {
        for (var kind : List.of(FORWARD, MEMORY)) {
            var neat = Neat.create(busy(kind).build(), 7);
            var genomes = population(neat, 20, 30);
            var copies = genomes.stream().map(CrossoverTest::copy).toList();
            for (int i = 0; i < 200; i++) {
                Genome a = genomes.get(i % genomes.size());
                Genome b = genomes.get((i * 7 + 3) % genomes.size());
                Genome child = neat.breed(a, b);
                neat.mutate(child);
                neat.mutate(neat.crossover(a, b, Dominance.FIRST));
            }
            assertEquals(copies, genomes);
        }
    }

    @Test
    void neverFailsOrCreatesALoopWithoutMemory() {
        var neat = Neat.create(busy(FORWARD).addNodeProbability(0.2).addConnectionProbability(0.9)
                .removeConnectionProbability(0.3).build(), 8);
        var genomes = new ArrayList<>(population(neat, 30, 20));
        var random = new SeededRandom(8);
        for (int i = 0; i < 5000; i++) {
            Genome a = genomes.get(random.nextInt(genomes.size()));
            Genome b = genomes.get(random.nextInt(genomes.size()));
            var child = neat.crossover(a, b, Dominance.NEITHER);
            // Genome.of rejects loops.
            assertEquals(child, Genome.of(FORWARD, child.nodes(), child.connections()));
            var matching = numbers(a);
            matching.retainAll(numbers(b));
            assertTrue(numbers(child).containsAll(matching));
            genomes.set(random.nextInt(genomes.size()), neat.breed(a, b));
        }
    }

    /** Each parent has one of the two connections between two hidden nodes, which together would be a loop. */
    @Test
    void skipsTheGeneWithTheHigherNumberThatWouldCloseALoop() {
        var neat = Neat.create(Settings.builder(1, 1, FORWARD)
                .addNodeProbability(0.5)
                .addConnectionProbability(0.5)
                .build(), 9);
        var parents = opposedParents(neat);
        Genome a = parents.get(0);
        Genome b = parents.get(1);
        int one = a.connections().getFirst().innovation();
        int other = b.connections().getFirst().innovation();

        var counts = new HashMap<Set<Integer>, Integer>();
        for (int i = 0; i < 4000; i++) {
            counts.merge(numbers(neat.crossover(a, b, Dominance.NEITHER)), 1, Integer::sum);
        }
        // Each is inherited half of the time, and the higher one only without the lower one.
        assertEquals(Set.of(Set.of(), Set.of(one), Set.of(other)), counts.keySet());
        assertEquals(2000, counts.get(Set.of(Math.min(one, other))), 150);
        assertEquals(1000, counts.get(Set.of(Math.max(one, other))), 150);
    }

    /** {@return two genomes with the same two hidden nodes, one connected each way} */
    private static List<Genome> opposedParents(Neat neat) {
        var seen = new HashMap<List<Integer>, ConnectionGene>();
        var hidden = new HashMap<Integer, NodeGene>();
        for (int line = 0; line < 1000; line++) {
            Genome genome = neat.newGenome();
            for (int i = 0; i < 10; i++) {
                genome = neat.mutate(genome);
                for (NodeGene node : genome.nodes()) {
                    if (node.type() == NodeType.HIDDEN) {
                        hidden.put(node.id(), node);
                    }
                }
                for (ConnectionGene c : genome.connections()) {
                    ConnectionGene back = seen.get(List.of(c.target(), c.source()));
                    if (back != null && hidden.containsKey(c.source()) && hidden.containsKey(c.target())) {
                        var nodes = new ArrayList<>(neat.newGenome().nodes());
                        nodes.add(hidden.get(c.source()));
                        nodes.add(hidden.get(c.target()));
                        return List.of(Genome.of(FORWARD, nodes, List.of(c)), Genome.of(FORWARD, nodes, List.of(back)));
                    }
                    seen.put(List.of(c.source(), c.target()), c);
                }
            }
        }
        throw new AssertionError("no two hidden nodes were connected both ways");
    }

    @Test
    void rejectsNullDominanceAndParents() {
        var neat = Neat.create(busy(FORWARD).build(), 10);
        var genome = neat.newGenome();
        assertThrows(IllegalArgumentException.class, () -> neat.crossover(genome, genome, null));
        assertThrows(IllegalArgumentException.class, () -> neat.breed(genome, genome, null));
        assertThrows(IllegalArgumentException.class, () -> neat.crossover(null, genome, Dominance.FIRST));
        assertThrows(IllegalArgumentException.class, () -> neat.breed(genome, null));
    }

    @Test
    void rejectsGenomesOfAnotherRunThatStillRun() {
        var neat = Neat.create(Settings.builder(2, 1, FORWARD).build(), 11);
        var own = neat.newGenome();
        var first = own.connections().getFirst();
        var renumbered = new ArrayList<>(own.connections());
        renumbered.set(0, new ConnectionGene(99, first.source(), first.target(), first.weight(), true));
        var foreign = Genome.of(FORWARD, own.nodes(), renumbered);
        var nodes = new ArrayList<>(own.nodes());
        nodes.add(new NodeGene(4, NodeType.HIDDEN, Activation.TANH, new SplitOrigin(0, 0)));
        var unknownNode = Genome.of(FORWARD, nodes, own.connections());

        for (Genome stranger : List.of(foreign, unknownNode)) {
            for (List<Genome> pair : List.of(List.of(stranger, own), List.of(own, stranger))) {
                Genome a = pair.get(0);
                Genome b = pair.get(1);
                assertThrows(IllegalArgumentException.class, () -> neat.crossover(a, b, Dominance.NEITHER));
                assertThrows(IllegalArgumentException.class, () -> neat.breed(a, b));
                assertThrows(IllegalArgumentException.class, () -> neat.distance(a, b));
            }
            assertThrows(IllegalArgumentException.class, () -> neat.mutate(stranger));
            assertEquals(1, Brain.of(stranger).tick(new double[] {1, 1}).length);
        }
        // A genome that agrees with the history is welcome, wherever it came from.
        var twin = Neat.create(Settings.builder(2, 1, FORWARD).build(), 12).newGenome();
        assertEquals(ids(own), ids(neat.crossover(own, twin, Dominance.NEITHER)));
    }
}
