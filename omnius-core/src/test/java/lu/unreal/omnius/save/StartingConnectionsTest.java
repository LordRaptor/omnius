package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.InitialConnections;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.species.SpeciationSettings;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import org.junit.jupiter.api.Test;

/**
 * Checks that random initial connections change nothing for whoever doesn't use them. The files in {@code v1.2.0} are
 * what that version of the library, which didn't have them, made of the same settings and seed. Like those in
 * {@code v1}, they must never change; if evolution itself changes on purpose, this comparison has done its work.
 */
class StartingConnectionsTest {
    @Test
    void runsWithoutRandomConnectionsAreAsInVersion120() {
        for (var connections : InitialConnections.values()) {
            String name = connections == InitialConnections.ALL ? "all" : "none";
            assertEquals(SavedFiles.read("v1.2.0", name), train(settings(connections).build(), 6).toJson(), name);
        }
    }

    @Test
    void randomConnectionsNeedVersion2() {
        var settings = settings(InitialConnections.NONE).randomInitialConnections(2).build();
        String json = Neat.create(settings, 7).toJson();
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":2,"), json);
        assertEquals(2, Neat.fromJson(json).settings().randomInitialConnections());
        assertThrows(SaveFormatException.class,
                () -> Neat.fromJson(json.replace("\"randomInitialConnections\":2,", "")));
        // Version 1 ignored the field, so it means nothing there.
        assertEquals(0, Neat.fromJson(json.replaceFirst("\"version\":2", "\"version\":1")).settings()
                .randomInitialConnections());
    }

    @Test
    void loadsAndContinuesATrainerWithRandomConnections() {
        var trainer = Trainer.fromJson(SavedFiles.read("v2", "trainer"));
        assertEquals(2, trainer.neat().settings().randomInitialConnections());
        assertEquals(3, trainer.generation());
        var settings = settings(InitialConnections.NONE).randomInitialConnections(2).build();
        assertEquals(train(settings, 3).toJson(), trainer.toJson());
        for (int i = 0; i < 3; i++) {
            trainer.evolve((genome, _) -> score(genome));
        }
        assertEquals(train(settings, 6).toJson(), trainer.toJson());
    }

    private static Settings.Builder settings(InitialConnections connections) {
        return Settings.builder(2, 2, BrainKind.withoutMemory())
                .initialConnections(connections)
                .outputActivation(Activation.IDENTITY)
                .hiddenActivations(List.of(Activation.RELU))
                .addConnectionProbability(0.5)
                .addNodeProbability(0.3);
    }

    private static Trainer train(Settings settings, int generations) {
        var trainer = Trainer.create(Neat.create(settings, 7), TrainerSettings.builder().populationSize(6)
                .speciation(SpeciationSettings.towards(2)).parallel(false).build());
        for (int i = 0; i < generations; i++) {
            trainer.evolve((genome, _) -> score(genome));
        }
        return trainer;
    }

    private static double score(Genome genome) {
        return genome.connections().stream().mapToDouble(ConnectionGene::weight).sum();
    }
}
