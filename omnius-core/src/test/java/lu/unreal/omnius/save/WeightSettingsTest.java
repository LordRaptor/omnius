package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.neat.InitialConnections;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.training.Trainer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** How a Neat saves {@code mutateWeightShare} and {@code newWeightRange}, which came with version 4 of its format. */
class WeightSettingsTest {
    private static Settings.Builder settings() {
        return Settings.builder(2, 1, BrainKind.withMemory()).initialConnections(InitialConnections.NONE)
                .randomInitialConnections(2);
    }

    private static String saved(Settings.Builder settings) {
        return Neat.create(settings.build(), 7).toJson();
    }

    @Test
    void savesThemOnlyIfOneIsNotTheDefault() {
        String usual = saved(settings());
        assertEquals(usual, saved(settings().mutateWeightShare(1).newWeightRange(2)));
        assertTrue(usual.startsWith("{\"format\":\"omnius-neat\",\"version\":2,"), usual);
        assertFalse(usual.contains("mutateWeightShare") || usual.contains("newWeightRange"), usual);
        for (var changed : new Settings.Builder[] {settings().mutateWeightShare(0.5), settings().newWeightRange(3)}) {
            String json = saved(changed);
            assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":4,"), json);
            assertTrue(json.contains("\"changeKeepProbability\":0.0,\"keepLimit\":0.99,"), json);
            assertEquals(json, Neat.fromJson(json).toJson());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"mutateWeightShare\":0.5,", "\"newWeightRange\":3.0,"})
    void version4NeedsThem(String field) {
        String json = saved(settings().mutateWeightShare(0.5).newWeightRange(3));
        assertTrue(json.contains(field), json);
        var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(json.replace(field, "")));
        assertTrue(failure.getMessage().contains(field.split("\"")[1]), failure.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3})
    void theyMeanNothingInOlderVersions(int version) {
        String json = saved(settings().mutateWeightShare(0.5).newWeightRange(3))
                .replaceFirst("\"version\":4", "\"version\":" + version);
        var loaded = Neat.fromJson(json).settings();
        assertEquals(1, loaded.mutateWeightShare());
        assertEquals(2, loaded.newWeightRange());
    }

    @Test
    void loadsAndContinuesATrainerOfVersion4() {
        String json = SavedFiles.read("v2.4.0", "trainer");
        assertTrue(json.contains("\"format\":\"omnius-neat\",\"version\":4,"), json);
        var trainer = Trainer.fromJson(json);
        assertEquals(0.25, trainer.neat().settings().mutateWeightShare());
        assertEquals(4, trainer.neat().settings().newWeightRange());
        assertEquals(json, trainer.toJson());
        trainer.evolve((genome, random) -> random.nextDouble());
        assertEquals(12, trainer.genomes().size());
    }
}
