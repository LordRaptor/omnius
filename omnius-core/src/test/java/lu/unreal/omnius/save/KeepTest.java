package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.InitialConnections;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.species.Speciation;
import lu.unreal.omnius.species.SpeciationSettings;
import lu.unreal.omnius.training.Scorer;
import lu.unreal.omnius.training.Selections;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Checks that {@code keep} changes nothing for whoever doesn't use it, and how a Neat that changes it is saved. The files
 * in {@code v1.3.0} are what that version of the library, which didn't have it, made of the same settings and seeds. Like
 * those in {@code v1}, they must never change; if evolution itself changes on purpose, this comparison has done its work.
 */
class KeepTest {
    @Test
    void runsWithoutKeepAreAsInVersion130() {
        var memory = settings(BrainKind.withMemory()).build();
        assertEquals(SavedFiles.read("v1.3.0", "memory"), train(memory, KeepTest::score, 6).toJson());
        // With equal scores, neither parent dominates.
        assertEquals(SavedFiles.read("v1.3.0", "ties"), train(memory, (_, _) -> 1, 6).toJson());
        var random = settings(BrainKind.withoutMemory()).initialConnections(InitialConnections.NONE)
                .randomInitialConnections(2).build();
        assertEquals(SavedFiles.read("v1.3.0", "random"), train(random, KeepTest::score, 6).toJson());
    }

    @Test
    void aBrainWithoutKeepIsAsInVersion130() {
        var brain = Brain.of(genomeOfTheBrain());
        for (int i = 0; i < 50; i++) {
            brain.tick(i % 3 - 1, i % 7 * 0.25);
        }
        assertEquals(SavedFiles.read("v1.3.0", "brain"), brain.stateToJson());
    }

    @ParameterizedTest
    @CsvSource({"v1, genome", "v1, neat", "v1, speciation", "v1, trainer", "v1.2.0, all", "v1.2.0, none",
            "v1.3.0, memory", "v1.3.0, ties", "v1.3.0, random", "v2, genome", "v2, trainer", "v1, brain",
            "v1.3.0, brain"})
    void savesOldFilesAsTheyWere(String folder, String name) {
        String json = SavedFiles.read(folder, name);
        assertEquals(json, switch (name) {
            case "genome" -> Genome.fromJson(json).toJson();
            // A brain document doesn't say which genome it belongs to.
            case "brain" -> Brain.fromJson(folder.equals("v1")
                    ? Genome.fromJson(SavedFiles.read(folder, "genome"))
                    : genomeOfTheBrain(), json).stateToJson();
            case "neat" -> Neat.fromJson(json).toJson();
            case "speciation" -> Speciation.fromJson(Neat.fromJson(SavedFiles.read(folder, "neat")), json).toJson();
            default -> Trainer.fromJson(json).toJson();
        });
    }

    @Test
    void loadsAndContinuesATrainerWithKeep() {
        String json = SavedFiles.read("v3", "trainer");
        assertTrue(json.contains("\"keep\":"), json);
        var settings = settings(BrainKind.withMemory()).changeKeepProbability(0.5).keepLimit(0.95).build();
        assertEquals(json, train(settings, KeepTest::score, 3).toJson());

        var trainer = Trainer.fromJson(json);
        assertEquals(json, trainer.toJson());
        for (int i = 0; i < 3; i++) {
            trainer.evolve(KeepTest::score);
        }
        assertEquals(train(settings, KeepTest::score, 6).toJson(), trainer.toJson());
    }

    @Test
    void usesTheOldestVersionThatHasTheSettings() {
        assertVersion(1, settings(BrainKind.withMemory()));
        assertVersion(2, withRandomConnections());
        assertVersion(3, settings(BrainKind.withMemory()).changeKeepProbability(0.1));
        assertVersion(3, settings(BrainKind.withMemory()).keepLimit(0.5));
        assertVersion(3, settings(BrainKind.withoutMemory()).keepLimit(0.5));
        assertVersion(3, withRandomConnections().changeKeepProbability(0.1));
    }

    /** {@return the genome of the brain in {@code v1.3.0}, which has no file of its own} */
    private static Genome genomeOfTheBrain() {
        // Small weights keep the values far from their limit.
        var neat = Neat.create(settings(BrainKind.withMemory(2)).weightLimit(0.75).build(), 7);
        Genome genome = neat.newGenome();
        for (int i = 0; i < 30; i++) {
            genome = neat.mutate(genome);
        }
        return genome;
    }

    private static void assertVersion(int version, Settings.Builder builder) {
        var settings = builder.build();
        String json = Neat.create(settings, 7).toJson();
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":" + version + ","), json);
        assertEquals(version >= 2, json.contains("\"randomInitialConnections\":" + settings.randomInitialConnections()
                + ","), json);
        assertEquals(version >= 3, json.contains("\"changeKeepProbability\":"), json);
        assertEquals(version >= 3, json.contains("\"keepLimit\":"), json);

        var loaded = Neat.fromJson(json).settings();
        assertEquals(settings.randomInitialConnections(), loaded.randomInitialConnections());
        assertEquals(settings.changeKeepProbability(), loaded.changeKeepProbability());
        assertEquals(settings.keepLimit(), loaded.keepLimit());
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"randomInitialConnections\":2,", "\"changeKeepProbability\":0.1,", "\"keepLimit\":0.5,"})
    void version3NeedsAllItsSettings(String field) {
        String json = withKeepSettings();
        assertTrue(json.contains(field), json);
        var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(json.replace(field, "")));
        assertTrue(failure.getMessage().contains(field.split("\"")[1]), failure.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2})
    void theSettingsOfKeepMeanNothingInOlderVersions(int version) {
        String json = withKeepSettings().replaceFirst("\"version\":3", "\"version\":" + version);
        var settings = Neat.fromJson(json).settings();
        assertEquals(0, settings.changeKeepProbability());
        assertEquals(0.99, settings.keepLimit());
        assertEquals(version == 1 ? 0 : 2, settings.randomInitialConnections());
    }

    private static String withKeepSettings() {
        return Neat.create(withRandomConnections().changeKeepProbability(0.1).keepLimit(0.5).build(), 7).toJson();
    }

    private static Settings.Builder withRandomConnections() {
        return settings(BrainKind.withMemory()).initialConnections(InitialConnections.NONE).randomInitialConnections(2);
    }

    private static Settings.Builder settings(BrainKind kind) {
        return Settings.builder(2, 2, kind)
                .outputActivation(Activation.IDENTITY)
                .hiddenActivations(List.of(Activation.RELU, Activation.IDENTITY))
                .addConnectionProbability(0.5)
                .addNodeProbability(0.3)
                .changeActivationProbability(0.3)
                // High enough that species have several members, so that different parents meet.
                .compatibilityThreshold(10);
    }

    private static Trainer train(Settings settings, Scorer scorer, int generations) {
        // Any member of a species can become a parent, so that different parents meet.
        var trainer = Trainer.create(Neat.create(settings, 7), TrainerSettings.builder().populationSize(8)
                .selection(Selections.topShare(1)).speciation(SpeciationSettings.towards(2)).parallel(false).build());
        for (int i = 0; i < generations; i++) {
            trainer.evolve(scorer);
        }
        return trainer;
    }

    private static double score(Genome genome, RandomGenerator random) {
        return genome.connections().stream().mapToDouble(ConnectionGene::weight).sum();
    }
}
