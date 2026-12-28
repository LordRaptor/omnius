package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.UnaryOperator;
import lu.unreal.omnius.species.SpeciationSettings;
import org.junit.jupiter.api.Test;

class TrainerSettingsTest {
    @Test
    void hasTheDocumentedDefaults() {
        TrainerSettings settings = TrainerSettings.builder().build();
        assertEquals(150, settings.populationSize());
        assertEquals(Selections.topShare(0.2), settings.selection());
        assertTrue(settings.parallel());
        assertEquals(1, settings.elitesPerSpecies());
        assertEquals(6, settings.eliteMinimumSpeciesSize());
        assertEquals(0.25, settings.mutationOnlyProbability());
        assertEquals(0.001, settings.interspeciesProbability());
        assertEquals(15, settings.speciesStagnationLimit());
        assertEquals(20, settings.populationStagnationLimit());
        assertEquals(SpeciationSettings.fixed(), settings.speciation());
    }

    @Test
    void keepsTheGivenValues() {
        Selection selection = Selections.tournament(3);
        TrainerSettings settings = TrainerSettings.builder()
                .populationSize(1)
                .selection(selection)
                .parallel(false)
                .elitesPerSpecies(0)
                .eliteMinimumSpeciesSize(1)
                .mutationOnlyProbability(1)
                .interspeciesProbability(0)
                .speciesStagnationLimit(0)
                .populationStagnationLimit(7)
                .speciation(SpeciationSettings.towards(5))
                .build();
        assertEquals(1, settings.populationSize());
        assertSame(selection, settings.selection());
        assertFalse(settings.parallel());
        assertEquals(0, settings.elitesPerSpecies());
        assertEquals(1, settings.eliteMinimumSpeciesSize());
        assertEquals(1, settings.mutationOnlyProbability());
        assertEquals(0, settings.interspeciesProbability());
        assertEquals(0, settings.speciesStagnationLimit());
        assertEquals(7, settings.populationStagnationLimit());
        assertEquals(SpeciationSettings.towards(5), settings.speciation());
    }

    @Test
    void rejectsInvalidValuesByName() {
        assertRejected("populationSize", "0", builder -> builder.populationSize(0));
        assertRejected("selection", "null", builder -> builder.selection(null));
        assertRejected("elitesPerSpecies", "-1", builder -> builder.elitesPerSpecies(-1));
        assertRejected("eliteMinimumSpeciesSize", "0", builder -> builder.eliteMinimumSpeciesSize(0));
        assertRejected("mutationOnlyProbability", "1.5", builder -> builder.mutationOnlyProbability(1.5));
        assertRejected("mutationOnlyProbability", "NaN", builder -> builder.mutationOnlyProbability(Double.NaN));
        assertRejected("interspeciesProbability", "-0.1", builder -> builder.interspeciesProbability(-0.1));
        assertRejected("speciesStagnationLimit", "-1", builder -> builder.speciesStagnationLimit(-1));
        assertRejected("populationStagnationLimit", "-2", builder -> builder.populationStagnationLimit(-2));
        assertRejected("speciation", "null", builder -> builder.speciation(null));
    }

    private static void assertRejected(String name, String value, UnaryOperator<TrainerSettings.Builder> change) {
        var builder = change.apply(TrainerSettings.builder());
        var e = assertThrows(IllegalArgumentException.class, builder::build);
        assertTrue(e.getMessage().startsWith(name) && e.getMessage().endsWith(": " + value), e.getMessage());
    }
}
