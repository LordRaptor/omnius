package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import lu.unreal.omnius.neat.InitialConnections;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.Speciation;
import lu.unreal.omnius.species.SpeciationSettings;
import lu.unreal.omnius.species.Species;
import lu.unreal.omnius.training.GenerationReport;
import lu.unreal.omnius.training.SpeciesReport;
import lu.unreal.omnius.training.Trainer;
import org.junit.jupiter.api.Test;

/**
 * Loads files that an earlier version saved, and continues them. If loading fails, a change broke the files of
 * users: mend that, not the files. Results of continuing may change along with the way evolution works.
 *
 * <p>The genome, the brain, the species and the Neat come from one simulation, saved after its Neat forgot unused
 * numbers. The networks and the settings avoid functions whose last digit can differ between machines, so the
 * results are compared exactly.
 */
class SavedFilesTest {
    @Test
    void loadsAGenome() {
        assertEquals(Genome.of(BrainKind.withMemory(3),
                List.of(new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                        new NodeGene(1, NodeType.INPUT, Activation.IDENTITY, null),
                        new NodeGene(2, NodeType.BIAS, Activation.IDENTITY, null),
                        new NodeGene(3, NodeType.OUTPUT, Activation.IDENTITY, null),
                        new NodeGene(4, NodeType.OUTPUT, Activation.IDENTITY, null),
                        new NodeGene(8, NodeType.HIDDEN, Activation.IDENTITY, new SplitOrigin(4, 0)),
                        new NodeGene(9, NodeType.HIDDEN, Activation.IDENTITY, new SplitOrigin(12, 0))),
                List.of(new ConnectionGene(4, 2, 3, 0.5341218796571585, true),
                        new ConnectionGene(12, 2, 8, 1.4918360693759385, false),
                        new ConnectionGene(13, 8, 3, 1.0919758686506622, true),
                        new ConnectionGene(14, 3, 8, 1.3248147380284137, true),
                        new ConnectionGene(15, 2, 9, -1.2817535236098843, true),
                        new ConnectionGene(16, 9, 8, 0.5987792458313137, true),
                        new ConnectionGene(18, 8, 4, 0.8043154546771654, true))),
                Genome.fromJson(SavedFiles.read("genome")));
    }

    @Test
    void loadsAndContinuesAGenomeWithKeep() {
        String json = SavedFiles.read("v2", "genome");
        var genome = Genome.fromJson(json);
        assertEquals(List.of(0.0, 0.0, 0.0, 0.75, 0.0, 0.0, 0.9),
                genome.nodes().stream().map(NodeGene::keep).toList());
        assertEquals(json, genome.toJson());
        // Apart from that, it is the genome of version 1, so the state of that brain fits.
        var brain = Brain.fromJson(genome, SavedFiles.read("brain"));
        brain.tick(0.5, -1);
        assertArrayEquals(new double[] {0.5, -1.0, 1.0, -0.5239711110758769,
                -0.9908647307667295, -1.3348448523634668, -1.2817535236098843}, brain.nodeValues());
    }

    @Test
    void loadsAndContinuesABrain() {
        var brain = Brain.fromJson(Genome.fromJson(SavedFiles.read("genome")), SavedFiles.read("brain"));
        assertArrayEquals(new double[] {1, -1.5, 1, -0.2470047490469649, -0.575353574711266, -1.0947229401091843,
                -1.2817535236098843}, brain.nodeValues());
        assertArrayEquals(new double[] {-1.2606202022939255, -1.3219511851085932}, brain.tick(0.5, -1));
    }

    @Test
    void loadsANeat() {
        var neat = Neat.fromJson(SavedFiles.read("neat"));
        assertEquals(-7239812048651033577L, neat.seed());
        assertArrayEquals(new long[] {6290568420040578726L, 8825555300288061860L, 1477303202364064515L,
                6414515869032093790L}, neat.random().state());
        var settings = neat.settings();
        assertEquals(2, settings.inputs());
        assertEquals(2, settings.outputs());
        assertEquals(BrainKind.withMemory(3), settings.brainKind());
        assertEquals(InitialConnections.NONE, settings.initialConnections());
        assertEquals(List.of(Activation.RELU, Activation.IDENTITY), settings.hiddenActivations());
        assertEquals(Activation.IDENTITY, settings.outputActivation());
        assertEquals(0.7, settings.mutateWeightsProbability());
        assertEquals(1, settings.replaceWeightProbability());
        assertEquals(0.35, settings.addNodeProbability());
        assertEquals(0.6, settings.addConnectionProbability());
        assertEquals(0.05, settings.removeConnectionProbability());
        assertEquals(0.15, settings.changeActivationProbability());
        assertEquals(0.02, settings.enableConnectionProbability());
        assertEquals(0.25, settings.weightNudge());
        assertEquals(1.5, settings.weightLimit());
        assertEquals(0.8, settings.keepDisabledProbability());
        assertEquals(1.25, settings.excessCoefficient());
        assertEquals(0.75, settings.disjointCoefficient());
        assertEquals(0.5, settings.weightCoefficient());
        assertEquals(10, settings.smallGenomeSize());
        assertEquals(2.5, settings.compatibilityThreshold());
    }

    @Test
    void loadsAndContinuesASimulation() {
        var neat = Neat.fromJson(SavedFiles.read("neat"));
        var genome = Genome.fromJson(SavedFiles.read("genome"));
        var speciation = Speciation.fromJson(neat, SavedFiles.read("speciation"));
        assertEquals(new SpeciationSettings(3, 0.125, 0.5), speciation.settings());
        assertEquals(3, speciation.threshold());
        assertEquals(List.of(7, 9, 12, 13), speciation.species().stream().map(Species::id).toList());
        assertEquals(List.of(1, 1, 1, 3), speciation.species().stream().map(Species::size).toList());

        // Its new structure continues the numbers of the history.
        var child = neat.mutate(neat.breed(genome, speciation.species().getFirst().representative()));
        assertEquals(List.of(4, 7, 12, 13, 15, 17, 20, 21, 23, 24, 25, 26),
                child.connections().stream().map(ConnectionGene::innovation).toList());
        assertEquals(new NodeGene(12, NodeType.HIDDEN, Activation.IDENTITY, new SplitOrigin(21, 0)),
                child.nodes().getLast());
        assertEquals(1.4168832271820064, child.connections().getFirst().weight());
        assertArrayEquals(new int[] {7, 14, 9}, speciation.assign(List.of(child, neat.newGenome(), genome)));
        assertEquals(3, speciation.threshold());
        assertEquals(-3074212535355190986L, neat.random().nextLong());
    }

    @Test
    void loadsAndContinuesATrainer() {
        var trainer = Trainer.fromJson(SavedFiles.read("trainer"));
        assertEquals(7, trainer.generation());
        assertEquals(12, trainer.genomes().size());
        assertEquals(2, trainer.bestScore());
        assertEquals(List.of(0, 1, 2, 3, 4, 5, 6, 7, 13),
                trainer.best().connections().stream().map(ConnectionGene::innovation).toList());

        List<GenerationReport> reports = List.of(trainer.evolve(SavedFilesTest::score),
                trainer.evolve(SavedFilesTest::score), trainer.evolve(SavedFilesTest::score),
                trainer.evolve(SavedFilesTest::score), trainer.evolve(SavedFilesTest::score));
        assertEquals(List.of(-0.4300095613506856, -0.9572345477977117, -2.0841447742232484, -0.4381545157829781,
                0.1511607885953231), reports.stream().map(GenerationReport::averageScore).toList());
        // The first and the third species still count from before the file was saved.
        assertEquals(List.of(
                new SpeciesReport(1, 1, 0.5065245636127695, 0.5065245636127695, 3),
                new SpeciesReport(2, 2, 1.419498786880946, 0.5106704461031228, 0),
                new SpeciesReport(3, 2, 2, 1.8063528371397028, 4)), reports.getFirst().species().subList(0, 3));
        assertEquals(2.0487581008563533, trainer.bestScore());
        assertEquals(4215873217547650601L, trainer.neat().random().nextLong());
    }

    @Test
    void loadsAndContinuesATrainerWithTwoElites() {
        String json = SavedFiles.read("v2.3.0", "trainer");
        var trainer = Trainer.fromJson(json);
        assertEquals(json.strip(), trainer.toJson());
        List<Genome> before = trainer.genomes();
        GenerationReport report = trainer.evolve(SavedFilesTest::score);
        // Apart from the elites, it is the trainer of version 1.
        assertEquals(-0.4300095613506856, report.averageScore());
        // Both members of the second species survive. Two others have only one place, and the third species stagnated.
        assertEquals(List.of(7, 1, 9, 11), trainer.genomes().stream()
                .map(genome -> IntStream.range(0, 12).filter(i -> before.get(i) == genome).findFirst().orElse(-1))
                .filter(position -> position >= 0).toList());
    }

    @Test
    void rejectsAFileOfAnotherKind() {
        assertThrows(SaveFormatException.class, () -> Genome.fromJson(SavedFiles.read("brain")));
        assertThrows(SaveFormatException.class, () -> Neat.fromJson(SavedFiles.read("trainer")));
        assertThrows(SaveFormatException.class, () -> Trainer.fromJson(SavedFiles.read("neat")));
        var neat = Neat.fromJson(SavedFiles.read("neat"));
        assertThrows(SaveFormatException.class, () -> Speciation.fromJson(neat, SavedFiles.read("genome")));
        var genome = Genome.fromJson(SavedFiles.read("genome"));
        assertThrows(SaveFormatException.class, () -> Brain.fromJson(genome, SavedFiles.read("speciation")));
    }

    /** How close a network is to XOR. */
    private static double score(Genome genome, RandomGenerator random) {
        var brain = Brain.of(genome);
        return 4 - Math.abs(brain.tick(0, 0)[0]) - Math.abs(brain.tick(0, 1)[0] - 1)
                - Math.abs(brain.tick(1, 0)[0] - 1) - Math.abs(brain.tick(1, 1)[0]);
    }

    @Test
    void readsASpeciationWithABehaviourDistance() {
        var neat = Neat.fromJson(SavedFiles.read("neat"));
        String json = SavedFiles.read("v2", "speciation");
        var speciation = Speciation.fromJson(neat, json,
                BehaviourDistance.of(genome -> new double[] {genome.connections().size()}, 1.5));
        assertEquals(new SpeciationSettings(3, 0.125, 0.5), speciation.settings());
        assertEquals(3, speciation.threshold());
        assertEquals(List.of(7, 9, 12, 13), speciation.species().stream().map(Species::id).toList());
        assertEquals(List.of(1, 1, 1, 3), speciation.species().stream().map(Species::size).toList());
        assertEquals(json.strip(), speciation.toJson());
    }
}
