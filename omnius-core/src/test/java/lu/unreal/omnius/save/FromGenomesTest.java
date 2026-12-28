package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import lu.unreal.omnius.neat.Dominance;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.neat.Strategies;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import org.junit.jupiter.api.Test;

/** A Neat that takes over the numbers of genomes, because the one that made them is lost. */
class FromGenomesTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withMemory()).addNodeProbability(0.4)
            .addConnectionProbability(0.4).removeConnectionProbability(0.3).build();
    /** Splits the connection from the first input to the output, and removes it. */
    private static final Strategies LOSING = Strategies.standard().withMutation(genome -> {
        genome.splitConnection(0, Activation.TANH);
        genome.removeConnection(0);
    });

    /** {@return genomes of one lost Neat, among them some without the connections that were split} */
    private static List<Genome> old() {
        var neat = Neat.create(LIVELY, 1);
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < 6; i++) {
            Genome genome = neat.newGenome();
            for (int j = 0; j < 25; j++) {
                genome = neat.mutate(genome);
            }
            genomes.add(genome);
        }
        return genomes;
    }

    private static Genome withoutItsSplit() {
        var neat = Neat.create(LIVELY, 1, LOSING);
        return neat.mutate(neat.newGenome());
    }

    private static int highest(List<Genome> genomes) {
        return genomes.stream().flatMap(genome -> genome.connections().stream()).mapToInt(ConnectionGene::innovation)
                .max().orElseThrow();
    }

    @Test
    void mutatesBreedsAndComparesThem() {
        var genomes = old();
        var original = Neat.create(LIVELY, 2);
        assertThrows(IllegalArgumentException.class, () -> original.mutate(genomes.get(0)));

        var neat = Neat.create(LIVELY, 2, genomes);
        var population = new ArrayList<>(genomes);
        for (int i = 0; i < 500; i++) {
            Genome child = neat.breed(population.get(i % 6), population.get((i + 1) % 6), Dominance.values()[i % 3]);
            neat.distance(child, genomes.get(i % 6));
            population.set(i % 6, child);
        }
        // Of the same seed and genomes comes the same.
        assertEquals(Neat.create(LIVELY, 2, genomes).mutate(genomes.get(3)),
                Neat.create(LIVELY, 2, genomes).mutate(genomes.get(3)));
    }

    @Test
    void givesKnownChangesTheirNumbersAndNewOnesHigherNumbers() {
        var genomes = old();
        var neat = Neat.create(LIVELY, 2, genomes);
        var known = new ArrayList<ConnectionGene>();
        genomes.forEach(genome -> known.addAll(genome.connections()));
        int highest = highest(genomes);
        int highestNode = genomes.stream().flatMap(genome -> genome.nodes().stream()).mapToInt(NodeGene::id).max()
                .orElseThrow();
        for (int i = 0; i < 200; i++) {
            Genome child = neat.mutate(genomes.get(i % 6));
            for (ConnectionGene gene : child.connections()) {
                boolean old = known.stream().anyMatch(other -> other.source() == gene.source()
                        && other.target() == gene.target() && other.innovation() == gene.innovation());
                assertTrue(old || gene.innovation() > highest, gene.toString());
            }
            for (NodeGene node : child.nodes()) {
                assertTrue(node.id() > highestNode || genomes.stream().anyMatch(genome -> genome.nodes().stream()
                        .anyMatch(other -> other.id() == node.id()
                                && (node.origin() == null || node.origin().equals(other.origin())))));
            }
        }
    }

    @Test
    void neverGivesTheNumberOfALostConnectionAgain() {
        Genome genome = withoutItsSplit();
        assertEquals(0, genome.nodes().getLast().origin().connection());
        // The same change as the lost one gets a new number, so splitting it gives another node.
        var neat = Neat.create(LIVELY, 2, List.of(genome), Strategies.standard().withMutation(editor -> {
            int number = editor.addConnection(0, 3, 1);
            assertEquals(5, number);
            assertEquals(5, editor.splitConnection(number, Activation.TANH));
        }));
        assertEquals(2, neat.mutate(genome).nodes().stream().filter(node -> node.type() == NodeType.HIDDEN).count());

        // Also if the lost one had the highest number of all.
        var nodes = genome.nodes();
        var direct = Genome.of(genome.brainKind(), nodes.subList(0, 4), genome.connections().subList(0, 1));
        var origin = new SplitOrigin(40, 0);
        var high = Genome.of(genome.brainKind(), List.of(nodes.get(0), nodes.get(1), nodes.get(2), nodes.get(3),
                new NodeGene(9, NodeType.HIDDEN, Activation.TANH, origin)), direct.connections());
        Genome next = Neat.create(LIVELY, 2, List.of(high)).newGenome();
        assertEquals(List.of(1, 41, 42), next.connections().stream().map(ConnectionGene::innovation).sorted().toList());
    }

    @Test
    void savesVersion6OnlyForLostConnections() {
        var complete = Neat.create(LIVELY, 1).newGenome();
        String usual = Neat.create(LIVELY, 2, List.of(complete)).toJson();
        assertTrue(usual.startsWith("{\"format\":\"omnius-neat\",\"version\":1,"), usual);
        assertEquals(Neat.create(LIVELY, 2).toJson(), Neat.create(LIVELY, 2, List.of()).toJson());

        Genome genome = withoutItsSplit();
        var neat = Neat.create(LIVELY, 2, List.of(genome));
        String json = neat.toJson();
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":6,"), json);
        var loaded = Neat.fromJson(json);
        assertEquals(json, loaded.toJson());
        assertEquals(neat.mutate(genome), loaded.mutate(genome));
        for (int version = 1; version < 6; version++) {
            String older = json.replaceFirst("\"version\":6", "\"version\":" + version);
            var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(older));
            assertTrue(failure.getMessage().contains("missing in the history"), failure.getMessage());
        }
        String tooHigh = json.replaceFirst("\"origin\":\\{\"connection\":0", "\"origin\":{\"connection\":5");
        assertFalse(tooHigh.equals(json));
        var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(tooHigh));
        assertTrue(failure.getMessage().contains("not below nextInnovation"), failure.getMessage());

        // Strategies of the caller are still noted.
        String custom = Neat.create(LIVELY, 2, List.of(genome), LOSING).toJson();
        assertThrows(SaveFormatException.class, () -> Neat.fromJson(custom));
        assertEquals(custom, Neat.fromJson(custom, LOSING).toJson());

        // Without the node, an older version is enough again.
        neat.forgetExcept(List.of());
        assertTrue(neat.toJson().startsWith("{\"format\":\"omnius-neat\",\"version\":1,"));
    }

    @Test
    void canForgetTheOthers() {
        var genomes = new ArrayList<>(old());
        var neat = Neat.create(LIVELY, 2, genomes);
        neat.forgetExcept(genomes.subList(0, 2));
        neat.breed(genomes.get(0), genomes.get(1));
        assertThrows(IllegalArgumentException.class, () -> {
            for (Genome genome : genomes) {
                neat.mutate(genome);
            }
        });
        var loaded = Neat.fromJson(neat.toJson());
        assertEquals(neat.mutate(genomes.get(0)), loaded.mutate(genomes.get(0)));
    }

    @Test
    void canForgetOthersThanOneWithALostConnection() {
        Genome genome = withoutItsSplit();
        var neat = Neat.create(LIVELY, 2, List.of(genome));
        neat.mutate(genome);
        neat.forgetExcept(List.of(genome));
        String json = neat.toJson();
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":6,"), json);
        assertEquals(neat.mutate(genome), Neat.fromJson(json).mutate(genome));
        neat.breed(genome, genome);
    }

    @Test
    void acceptsAGenomeThatWasRenumberedForMoreInputs() {
        for (Genome genome : old()) {
            var nodes = new ArrayList<NodeGene>();
            nodes.addAll(genome.nodes().subList(0, 2));
            nodes.add(new NodeGene(2, NodeType.INPUT, Activation.IDENTITY, null));
            for (NodeGene node : genome.nodes().subList(2, genome.nodes().size())) {
                nodes.add(new NodeGene(node.id() + 1, node.type(), node.activation(), node.origin(), node.keep()));
            }
            var connections = genome.connections().stream().map(gene -> new ConnectionGene(gene.innovation(),
                    gene.source() < 2 ? gene.source() : gene.source() + 1, gene.target() + 1, gene.weight(),
                    gene.enabled())).toList();
            var wider = Genome.of(genome.brainKind(), nodes, connections);
            var neat = Neat.create(Settings.builder(3, 1, BrainKind.withMemory()).addConnectionProbability(1).build(), 2,
                    List.of(wider));
            Genome child = neat.breed(wider, neat.mutate(wider));
            assertEquals(3, child.inputs());
            var loaded = Neat.fromJson(neat.toJson());
            assertEquals(neat.mutate(child), loaded.mutate(child));
        }
    }

    @Test
    void trainsWithThem() {
        var genomes = old();
        var trainer = Trainer.create(Neat.create(LIVELY, 2, genomes),
                TrainerSettings.builder().populationSize(30).build(), genomes);
        for (int i = 0; i < 10; i++) {
            trainer.evolve((genome, random) -> random.nextDouble());
            trainer = Trainer.fromJson(trainer.toJson());
        }
        assertEquals(10, trainer.generation());
    }

    @Test
    void rejectsGenomesThatContradictEachOther() {
        Genome genome = Neat.create(LIVELY, 1).newGenome();
        var genes = genome.connections();
        // Numbers 0 and 1 for each other's connections.
        var swapped = changed(genome, new ConnectionGene(1, 0, 3, 1, true), new ConnectionGene(0, 1, 3, 1, true));
        // The same connection with another number.
        var renumbered = changed(genome, new ConnectionGene(7, 0, 3, 1, true));
        // The same number for another connection.
        var reused = changed(genome, new ConnectionGene(0, 3, 3, 1, true));
        for (Genome other : List.of(swapped, renumbered, reused)) {
            assertContradiction(genome, other);
        }
        assertEquals(3, genes.size());

        Genome split = withoutItsSplit();
        NodeGene node = split.nodes().getLast();
        var otherOrigin = new NodeGene(node.id(), node.type(), node.activation(),
                new SplitOrigin(0, 1));
        var otherId = new NodeGene(8, node.type(), node.activation(), node.origin());
        for (NodeGene other : List.of(otherOrigin, otherId)) {
            var nodes = new ArrayList<>(split.nodes().subList(0, 4));
            nodes.add(other);
            assertContradiction(split, Genome.of(split.brainKind(), nodes, List.of()));
        }
    }

    private static Genome changed(Genome genome, ConnectionGene... connections) {
        return Genome.of(genome.brainKind(), genome.nodes(), Arrays.asList(connections));
    }

    private static void assertContradiction(Genome first, Genome second) {
        var failure = assertThrows(IllegalArgumentException.class,
                () -> Neat.create(LIVELY, 2, List.of(first, first, second)));
        assertTrue(failure.getMessage().contains("genome 2 uses a number differently"), failure.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Neat.create(LIVELY, 2, List.of(second, first)));
        // On its own, each is fine.
        Neat.create(LIVELY, 2, List.of(second)).mutate(second);
    }

    @Test
    void rejectsGenomesOfAnotherShape() {
        for (var other : List.of(Settings.builder(3, 1, BrainKind.withMemory()), Settings.builder(2, 2,
                BrainKind.withMemory()), Settings.builder(2, 1, BrainKind.withoutMemory()))) {
            Genome genome = Neat.create(other.build(), 1).newGenome();
            var failure = assertThrows(IllegalArgumentException.class,
                    () -> Neat.create(LIVELY, 2, List.of(genome)));
            assertTrue(failure.getMessage().startsWith("genome 0 has"), failure.getMessage());
        }
        Genome genome = Neat.create(LIVELY, 1).newGenome();
        var tooHigh = changed(genome, new ConnectionGene(Integer.MAX_VALUE, 0, 3, 1, true));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(LIVELY, 2, List.of(tooHigh)));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(LIVELY, 2, Arrays.asList(genome, null)));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(LIVELY, 2, (List<Genome>) null));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(null, 2, List.of()));
        assertThrows(IllegalArgumentException.class, () -> Neat.create(LIVELY, 2, List.of(), null));
    }

    @Test
    void loadsAndContinuesANeatOfVersion6() {
        String json = SavedFiles.read("v2.6.0", "neat");
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":6,"), json);
        var neat = Neat.fromJson(json);
        assertEquals(json, neat.toJson());
        Genome genome = Genome.fromJson(SavedFiles.read("v2.6.0", "genome"));
        neat.breed(genome, neat.newGenome());
    }
}
