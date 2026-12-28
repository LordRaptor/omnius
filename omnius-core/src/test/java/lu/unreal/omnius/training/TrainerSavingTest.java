package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;
import lu.unreal.omnius.species.SpeciationSettings;
import org.junit.jupiter.api.Test;

class TrainerSavingTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withoutMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.3)
            .compatibilityThreshold(1.5)
            .build();
    private static final Selection WORST = (scores, random) -> scores.length - 1;

    private static Trainer trainer(TrainerSettings.Builder settings) {
        return Trainer.create(Neat.create(LIVELY, 6), settings.build());
    }

    /** Low limits, so that the counters matter soon. */
    private static TrainerSettings.Builder settings() {
        return TrainerSettings.builder().populationSize(40).speciesStagnationLimit(3).populationStagnationLimit(4)
                .speciation(SpeciationSettings.towards(5));
    }

    private static double noisyScore(Genome genome, RandomGenerator random) {
        return Brain.of(genome).tick(1, -1)[0] + genome.connections().size() * 0.01 + random.nextGaussian();
    }

    private static List<GenerationReport> evolve(Trainer trainer, int generations) {
        var reports = new ArrayList<GenerationReport>();
        for (int i = 0; i < generations; i++) {
            reports.add(trainer.evolve(TrainerSavingTest::noisyScore));
        }
        return reports;
    }

    private static void assertRejected(String saved, String pattern, String replacement, String messagePart) {
        String changed = saved.replaceFirst(pattern, replacement);
        assertFalse(changed.equals(saved), pattern);
        var failure = assertThrows(SaveFormatException.class, () -> Trainer.fromJson(changed));
        assertTrue(failure.getMessage().contains("omnius-trainer"), failure.getMessage());
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    @Test
    void continuesAsIfItHadNeverStopped() {
        for (Selection selection : List.of(Selections.topShare(0.3), Selections.tournament(3),
                Selections.proportional())) {
            var straight = trainer(settings().selection(selection));
            var stopped = trainer(settings().selection(selection));
            var expected = evolve(straight, 10);
            var actual = evolve(stopped, 5);
            var loaded = Trainer.fromJson(stopped.toJson());
            assertEquals(stopped.best(), loaded.best());
            assertEquals(stopped.bestScore(), loaded.bestScore());
            actual.addAll(evolve(loaded, 5));

            assertEquals(expected, actual);
            assertEquals(straight.genomes(), loaded.genomes());
            assertEquals(10, loaded.generation());
            assertEquals(straight.toJson(), loaded.toJson());
        }
    }

    @Test
    void canStopAfterEveryGeneration() {
        var straight = trainer(settings());
        var stopped = trainer(settings());
        for (int i = 0; i < 25; i++) {
            stopped = Trainer.fromJson(stopped.toJson());
            assertEquals(evolve(straight, 1), evolve(stopped, 1));
        }
        assertEquals(straight.best(), stopped.best());
    }

    @Test
    void savesBeforeTheFirstGeneration() {
        var loaded = Trainer.fromJson(trainer(settings()).toJson());
        assertEquals(0, loaded.generation());
        assertThrows(IllegalStateException.class, loaded::best);
        assertThrows(IllegalStateException.class, loaded::bestScore);
        assertEquals(evolve(trainer(settings()), 3), evolve(loaded, 3));
    }

    @Test
    void keepsEverySetting() {
        var saved = TrainerSettings.builder().populationSize(7).selection(Selections.tournament(4)).parallel(false)
                .eliteMinimumSpeciesSize(3).mutationOnlyProbability(0.11).interspeciesProbability(0.12)
                .speciesStagnationLimit(5).populationStagnationLimit(6)
                .speciation(new SpeciationSettings(2, 0.13, 0.14));
        String json = trainer(saved).toJson();
        assertTrue(json.contains("\"settings\":{\"populationSize\":7,"
                + "\"selection\":{\"type\":\"TOURNAMENT\",\"size\":4},\"parallel\":false,\"eliteMinimumSpeciesSize\":3,"
                + "\"mutationOnlyProbability\":0.11,\"interspeciesProbability\":0.12,\"speciesStagnationLimit\":5,"
                + "\"populationStagnationLimit\":6}"), json);
        assertTrue(json.contains("\"settings\":{\"targetSpecies\":2,\"thresholdStep\":0.13,\"minimumThreshold\":0.14}"),
                json);
        assertEquals(json, Trainer.fromJson(json).toJson());
    }

    @Test
    void savesTheNumberOfElitesOnlyIfItIsNotTheDefault() {
        String usual = trainer(settings().elitesPerSpecies(1)).toJson();
        assertEquals(trainer(settings()).toJson(), usual);
        assertTrue(usual.startsWith("{\"format\":\"omnius-trainer\",\"version\":1,"));
        assertFalse(usual.contains("elitesPerSpecies"));
        for (int elites : new int[] {0, 3}) {
            var straight = trainer(settings().elitesPerSpecies(elites));
            var stopped = trainer(settings().elitesPerSpecies(elites));
            evolve(straight, 10);
            evolve(stopped, 5);
            String json = stopped.toJson();
            assertTrue(json.startsWith("{\"format\":\"omnius-trainer\",\"version\":2,"));
            assertTrue(json.contains("\"parallel\":true,\"elitesPerSpecies\":" + elites + ",\"eliteMinimum"));
            var loaded = Trainer.fromJson(json);
            evolve(loaded, 5);
            assertEquals(straight.toJson(), loaded.toJson());
        }
    }

    @Test
    void readsTheNumberOfElitesOnlyFromVersion2() {
        String json = trainer(settings().elitesPerSpecies(3)).toJson();
        assertRejected(json, "\"elitesPerSpecies\":3,", "", "elitesPerSpecies");
        assertRejected(json, "\"elitesPerSpecies\":3", "\"elitesPerSpecies\":-1", "elitesPerSpecies");
        // In version 1, the field means nothing.
        assertEquals(trainer(settings()).toJson(),
                Trainer.fromJson(json.replaceFirst("\"version\":2", "\"version\":1")).toJson());
    }

    @Test
    void savesTheNamesOfBuiltInSelections() {
        // Files contain these names. If one changes, old files can't be read any more.
        assertTrue(trainer(settings().selection(Selections.topShare(0.5))).toJson()
                .contains("\"selection\":{\"type\":\"TOP_SHARE\",\"share\":0.5}"));
        assertTrue(trainer(settings().selection(Selections.tournament(2))).toJson()
                .contains("\"selection\":{\"type\":\"TOURNAMENT\",\"size\":2}"));
        assertTrue(trainer(settings().selection(Selections.proportional())).toJson()
                .contains("\"selection\":{\"type\":\"PROPORTIONAL\"}"));
        assertTrue(trainer(settings().selection(WORST)).toJson().contains("\"selection\":{\"type\":\"CUSTOM\"}"));
    }

    @Test
    void needsACustomSelectionAgain() {
        var straight = trainer(settings().selection(WORST));
        var stopped = trainer(settings().selection(WORST));
        evolve(straight, 5);
        evolve(stopped, 5);
        String saved = stopped.toJson();

        var failure = assertThrows(SaveFormatException.class, () -> Trainer.fromJson(saved));
        assertTrue(failure.getMessage().contains("Trainer.fromJson(json, selection)"), failure.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Trainer.fromJson(saved, null));
        assertEquals(evolve(straight, 5), evolve(Trainer.fromJson(saved, WORST), 5));
    }

    @Test
    void canReplaceABuiltInSelection() {
        var custom = trainer(settings().selection(WORST));
        var builtIn = trainer(settings());
        assertEquals(evolve(custom, 3), evolve(Trainer.fromJson(builtIn.toJson(), WORST), 3));
    }

    @Test
    void rejectsInconsistentDocuments() {
        var trainer = trainer(settings());
        evolve(trainer, 5);
        String saved = trainer.toJson();
        assertRejected(saved, "\"populationSize\":40", "\"populationSize\":41", "40 genomes");
        assertRejected(saved, "\"generation\":5", "\"generation\":-1", "generation");
        assertRejected(saved, "\"generation\":5", "\"generation\":0", "best");
        assertRejected(saved, "\"generationsWithoutImprovement\":\\d+", "\"generationsWithoutImprovement\":-1",
                "generationsWithoutImprovement");
        assertRejected(saved, "\"speciesProgress\":\\[\\{\"species\":\\d+", "\"speciesProgress\":[{\"species\":99",
                "speciesProgress");
        assertRejected(saved, "\"speciesProgress\":\\[.*?\\]", "\"speciesProgress\":[]", "speciesProgress");
        assertRejected(saved, "\"bestScore\":[-\\d.E]+", "\"bestScore\":-1e9", "bestScore");
        assertRejected(saved, "\"type\":\"TOP_SHARE\",\"share\":0.2", "\"type\":\"TOP_SHARE\",\"share\":2", "share");
        assertRejected(saved, "\"type\":\"TOP_SHARE\"", "\"type\":\"LUCKY\"", "LUCKY");
        assertRejected(saved, "\"addNodeProbability\":0.3", "\"addNodeProbability\":3",
                "neat: invalid omnius-neat document");

        String fresh = trainer(settings()).toJson();
        assertRejected(fresh, "\"generation\":0", "\"generation\":1", "best");
    }

    @Test
    void rejectsGenomesOfAnotherRun() {
        var trainer = trainer(settings());
        evolve(trainer, 5);
        String saved = trainer.toJson();
        String other = Neat.create(LIVELY, 6).toJson();
        var failure = assertThrows(SaveFormatException.class,
                () -> Trainer.fromJson(saved.replace(trainer.neat().toJson(), other)));
        assertTrue(failure.getMessage().contains("has forgotten"), failure.getMessage());

        String fresh = trainer(settings()).toJson();
        String unnumbered = Neat.create(LIVELY, 6).toJson();
        assertRejected(fresh.replace(trainer(settings()).neat().toJson(), unnumbered), "^", " ", "genomes[0]");
    }

    @Test
    void doesNotSaveWhatCouldNotBeContinued() {
        var forgetful = trainer(settings());
        evolve(forgetful, 5);
        forgetful.neat().forgetExcept(List.of());
        assertThrows(IllegalStateException.class, forgetful::toJson);

        var fresh = trainer(settings());
        fresh.neat().forgetExcept(List.of());
        assertThrows(IllegalStateException.class, fresh::toJson);

        var broken = trainer(settings().selection((scores, random) -> -1));
        assertThrows(IllegalArgumentException.class, () -> evolve(broken, 1));
        var failure = assertThrows(IllegalStateException.class, broken::toJson);
        assertTrue(failure.getMessage().contains("selection"), failure.getMessage());
    }

    @Test
    void doesNotContinueAfterTheSelectionFailedOnce() {
        var calls = new AtomicInteger();
        var trainer = trainer(settings().selection((scores, random) -> {
            if (calls.getAndIncrement() == 0) {
                throw new ArithmeticException();
            }
            return 0;
        }));
        assertThrows(ArithmeticException.class, () -> evolve(trainer, 1));

        // A second try would count the same generation twice.
        var scored = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> trainer.evolve((genome, random) -> scored.incrementAndGet()));
        assertThrows(IllegalStateException.class, () -> trainer.evolveTogether((genomes, random) -> {
            scored.incrementAndGet();
            return new double[genomes.size()];
        }));
        assertEquals(0, scored.get());
        assertThrows(IllegalStateException.class, trainer::toJson);
        assertEquals(0, trainer.generation());
    }

    @Test
    void rejectsCountersThatCouldNotGoOn() {
        var trainer = trainer(settings());
        evolve(trainer, 5);
        String saved = trainer.toJson();
        assertRejected(saved, "\"generation\":5", "\"generation\":2147483647", "generation");
        assertRejected(saved, "\"generationsWithoutImprovement\":\\d+", "\"generationsWithoutImprovement\":2147483647",
                "generationsWithoutImprovement");
        assertRejected(saved, "(\"speciesProgress\":\\[\\{.*?\"generationsWithoutImprovement\":)\\d+", "$12147483647",
                "generationsWithoutImprovement of species");
    }

    @Test
    void rejectsSpeciesSizesThatDoNotAddUp() {
        var trainer = trainer(settings());
        evolve(trainer, 5);
        assertRejected(trainer.toJson(), "\"size\":\\d+", "\"size\":100", "populationSize");
        assertRejected(trainer.toJson(), "\"size\":\\d+", "\"size\":2147483647", "populationSize");
    }

    @Test
    void checksTheSavedSelectionEvenIfItIsReplaced() {
        String saved = trainer(settings()).toJson();
        for (String damaged : List.of(saved.replaceFirst("\"selection\":\\{.*?\\},", ""),
                saved.replaceFirst("\"selection\":\\{.*?\\}", "\"selection\":null"),
                saved.replace("TOP_SHARE", "LUCKY"), saved.replace("\"share\":0.2", "\"share\":2"))) {
            assertFalse(damaged.equals(saved));
            var failure = assertThrows(SaveFormatException.class, () -> Trainer.fromJson(damaged, WORST), damaged);
            assertTrue(failure.getMessage().contains("omnius-trainer"), failure.getMessage());
        }
    }

    @Test
    void canBeSavedAfterScoringFailed() {
        var trainer = trainer(settings());
        evolve(trainer, 2);
        String before = trainer.toJson();
        assertThrows(ArithmeticException.class, () -> trainer.evolve((genome, random) -> {
            throw new ArithmeticException();
        }));
        assertThrows(IllegalArgumentException.class, () -> trainer.evolve((genome, random) -> Double.NaN));
        assertEquals(before, trainer.toJson());
    }
}
