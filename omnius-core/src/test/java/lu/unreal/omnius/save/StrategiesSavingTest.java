package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.neat.Strategies;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** How a Neat saves averaging and strategies of the caller, which came with version 5 of its format. */
class StrategiesSavingTest {
    private static final Strategies MUTATION = Strategies.standard().withMutation(genome -> {
        genome.standard();
        if (genome.random().nextBoolean()) {
            genome.addRandomNode();
        }
    });
    private static final Strategies CROSSOVER = Strategies.standard().withCrossover(
            (first, second, dominance, context) -> context.random().nextBoolean() ? first
                    : context.standard(first, second, dominance));

    private static Settings.Builder settings() {
        return Settings.builder(2, 1, BrainKind.withMemory());
    }

    private static void assertVersion(int version, String json) {
        assertTrue(json.startsWith("{\"format\":\"omnius-neat\",\"version\":" + version + ","), json);
    }

    @Test
    void savesVersion5OnlyIfItIsNeeded() {
        String usual = Neat.create(settings().build(), 7).toJson();
        assertVersion(1, usual);
        assertEquals(usual, Neat.create(settings().averageWeightsProbability(0).build(), 7, Strategies.standard())
                .toJson());
        String average = Neat.create(settings().averageWeightsProbability(0.4).build(), 7).toJson();
        assertVersion(5, average);
        assertTrue(average.contains("\"averageWeightsProbability\":0.4"), average);
        assertTrue(average.contains("\"customMutation\":false,\"customCrossover\":false"), average);
        assertEquals(0.4, Neat.fromJson(average).settings().averageWeightsProbability());
        assertEquals(average, Neat.fromJson(average).toJson());

        String mutation = Neat.create(settings().build(), 7, MUTATION).toJson();
        assertVersion(5, mutation);
        assertTrue(mutation.contains("\"customMutation\":true,\"customCrossover\":false"), mutation);
        assertTrue(mutation.contains("\"mutateWeightShare\":1.0,\"newWeightRange\":2.0"), mutation);
        assertEquals(mutation, Neat.fromJson(mutation, MUTATION).toJson());
        String crossover = Neat.create(settings().build(), 7, CROSSOVER).toJson();
        assertTrue(crossover.contains("\"customMutation\":false,\"customCrossover\":true"), crossover);
        // What is passed counts, also if that is nothing special.
        assertEquals(usual, Neat.fromJson(mutation, Strategies.standard()).toJson());
        assertEquals(mutation, Neat.fromJson(usual, MUTATION).toJson());
    }

    @Test
    void needsTheStrategiesAgain() {
        for (var strategies : new Strategies[] {MUTATION, CROSSOVER}) {
            String kind = strategies == MUTATION ? "mutation" : "crossover";
            var neat = Neat.create(settings().build(), 7, strategies);
            var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(neat.toJson()));
            assertTrue(failure.getMessage().contains(kind + " strategy of its own"), failure.getMessage());
            String trainer = Trainer.create(neat, TrainerSettings.builder().populationSize(5).build()).toJson();
            failure = assertThrows(SaveFormatException.class, () -> Trainer.fromJson(trainer));
            assertTrue(failure.getMessage().contains("Trainer.fromJson(json, selection, behaviour, strategies)"),
                    failure.getMessage());
            assertThrows(SaveFormatException.class,
                    () -> Trainer.fromJson(trainer, null, BehaviourDistance.none()));
            Trainer.fromJson(trainer, null, BehaviourDistance.none(), strategies);
            assertThrows(IllegalArgumentException.class,
                    () -> Trainer.fromJson(trainer, null, BehaviourDistance.none(), null));
            assertThrows(IllegalArgumentException.class, () -> Trainer.fromJson(trainer, null, null, strategies));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"averageWeightsProbability\":0.4,", "\"customMutation\":false,",
            "\"customCrossover\":false,"})
    void version5NeedsItsFields(String field) {
        String json = Neat.create(settings().averageWeightsProbability(0.4).build(), 7).toJson();
        assertTrue(json.contains(field), json);
        var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(json.replace(field, "")));
        assertTrue(failure.getMessage().contains(field.split("\"")[1]), failure.getMessage());
        // Also if strategies are passed.
        assertThrows(SaveFormatException.class, () -> Neat.fromJson(json.replace(field, ""), MUTATION));
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4})
    void theyMeanNothingInOlderVersions(int version) {
        String json = Neat.create(settings().averageWeightsProbability(0.4).build(), 7, MUTATION).toJson()
                .replaceFirst("\"version\":5", "\"version\":" + version);
        assertEquals(0, Neat.fromJson(json).settings().averageWeightsProbability());
    }

    @Test
    void aTrainerContinuesAsIfItHadNeverStopped() {
        for (var strategies : new Strategies[] {MUTATION, CROSSOVER}) {
            var settings = TrainerSettings.builder().populationSize(30).build();
            var straight = Trainer.create(Neat.create(settings().averageWeightsProbability(0.5).build(), 3, strategies),
                    settings);
            var usual = Trainer.create(Neat.create(settings().averageWeightsProbability(0.5).build(), 3), settings);
            var stopped = Trainer.fromJson(straight.toJson(), null, BehaviourDistance.none(), strategies);
            for (int i = 0; i < 8; i++) {
                straight.evolve((genome, random) -> score(genome) + random.nextDouble());
                usual.evolve((genome, random) -> score(genome) + random.nextDouble());
                stopped.evolve((genome, random) -> score(genome) + random.nextDouble());
                stopped = Trainer.fromJson(stopped.toJson(), null, BehaviourDistance.none(), strategies);
                assertEquals(straight.genomes(), stopped.genomes());
            }
            assertEquals(straight.toJson(), stopped.toJson());
            assertFalse(usual.genomes().equals(straight.genomes()), "the trainer must use the strategies");
        }
    }

    private static double score(Genome genome) {
        return genome.connections().size() * 0.1;
    }

    @Test
    void aTrainerCantBeUsedAfterAStrategyFailed() {
        var failing = Strategies.standard().withMutation(genome -> {
            throw new IllegalCallerException("failed");
        });
        var trainer = Trainer.create(Neat.create(settings().build(), 3, failing),
                TrainerSettings.builder().populationSize(10).build());
        assertThrows(IllegalCallerException.class, () -> trainer.evolve((genome, random) -> 1));
        var failure = assertThrows(IllegalStateException.class, trainer::toJson);
        assertTrue(failure.getMessage().contains("mutation failed"), failure.getMessage());
        assertThrows(IllegalStateException.class, () -> trainer.evolve((genome, random) -> 1));
    }

    @Test
    void aTrainerCantBeUsedAfterAnInvalidChild() {
        var trainer = Trainer.create(Neat.create(settings().build(), 3,
                Strategies.standard().withCrossover((first, second, dominance, context) -> null)),
                TrainerSettings.builder().populationSize(10).mutationOnlyProbability(0).build());
        var failure = assertThrows(IllegalArgumentException.class, () -> trainer.evolve((genome, random) -> 1));
        assertTrue(failure.getMessage().contains("the child of the crossover strategy"), failure.getMessage());
        assertThrows(IllegalStateException.class, trainer::toJson);
    }

    @Test
    void aTrainerCanPruneWeakConnections() {
        var pruning = Strategies.standard().withMutation(genome -> {
            genome.standard();
            for (var connection : genome.connections()) {
                if (Math.abs(connection.weight()) < 0.2) {
                    genome.removeConnection(connection.innovation());
                }
            }
        });
        var trainer = Trainer.create(Neat.create(settings().addNodeProbability(0.3).build(), 3, pruning),
                TrainerSettings.builder().populationSize(50).build());
        for (int i = 0; i < 40; i++) {
            trainer.evolve((genome, random) -> random.nextDouble());
        }
        assertEquals(40, trainer.generation());
    }

    @Test
    void loadsAndContinuesATrainerOfVersion5() {
        String json = SavedFiles.read("v2.5.0", "trainer");
        assertTrue(json.contains("\"format\":\"omnius-neat\",\"version\":5,"), json);
        var trainer = Trainer.fromJson(json);
        assertEquals(0.5, trainer.neat().settings().averageWeightsProbability());
        assertEquals(json, trainer.toJson());
        trainer.evolve((genome, random) -> random.nextDouble());
        assertEquals(12, trainer.genomes().size());
    }
}
