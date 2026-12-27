package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.SpeciationSettings;
import org.junit.jupiter.api.Test;

class TrainerBehaviourTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.3)
            .compatibilityThreshold(1.5)
            .build();
    private static final BehaviourDistance BEHAVIOUR = BehaviourDistance.of(TrainerBehaviourTest::reactions, 2);
    private static final Selection WORST = (scores, random) -> scores.length - 1;

    private static double[] reactions(Genome genome) {
        Brain brain = Brain.of(genome);
        double[] outputs = new double[6];
        for (int i = 0; i < outputs.length; i++) {
            outputs[i] = brain.tick(i % 2, i - 3)[0];
        }
        return outputs;
    }

    private static TrainerSettings.Builder settings() {
        return TrainerSettings.builder().populationSize(40).speciesStagnationLimit(3).populationStagnationLimit(4)
                .speciation(SpeciationSettings.towards(5)).behaviour(BEHAVIOUR);
    }

    private static Trainer trainer(TrainerSettings.Builder settings) {
        return Trainer.create(Neat.create(LIVELY, 6), settings.build());
    }

    private static double noisyScore(Genome genome, RandomGenerator random) {
        return Brain.of(genome).tick(1, -1)[0] + genome.connections().size() * 0.01 + random.nextGaussian();
    }

    private static List<GenerationReport> evolve(Trainer trainer, int generations) {
        var reports = new ArrayList<GenerationReport>();
        for (int i = 0; i < generations; i++) {
            reports.add(trainer.evolve(TrainerBehaviourTest::noisyScore));
        }
        return reports;
    }

    @Test
    void countsWhenTheTrainerAssignsSpecies() {
        assertNotEquals(evolve(trainer(settings().behaviour(BehaviourDistance.none())), 5),
                evolve(trainer(settings()), 5));
    }

    @Test
    void isOffByDefault() {
        assertSame(BehaviourDistance.none(), TrainerSettings.builder().build().behaviour());
        assertSame(BEHAVIOUR, settings().build().behaviour());
        var failure = assertThrows(IllegalArgumentException.class, () -> settings().behaviour(null).build());
        assertTrue(failure.getMessage().startsWith("behaviour "), failure.getMessage());
    }

    @Test
    void givesTheSameInParallelAndInSequence() {
        var parallel = trainer(settings().parallel(true));
        var sequential = trainer(settings().parallel(false));
        assertEquals(evolve(sequential, 12), evolve(parallel, 12));
        assertEquals(sequential.genomes(), parallel.genomes());
    }

    @Test
    void asksOnTheCallingThreadAfterScoring() {
        var scored = Collections.synchronizedSet(new HashSet<Genome>());
        var threads = new HashSet<Thread>();
        var before = new HashSet<Boolean>();
        var trainer = trainer(settings().behaviour(BehaviourDistance.of(genome -> {
            threads.add(Thread.currentThread());
            before.add(scored.size() < 40);
            return reactions(genome);
        }, 2)));
        trainer.evolve((genome, random) -> {
            scored.add(genome);
            return 1;
        });
        assertEquals(Set.of(Thread.currentThread()), threads);
        assertEquals(Set.of(false), before);
    }

    @Test
    void canStopAfterEveryGeneration() {
        var straight = trainer(settings());
        var stopped = trainer(settings());
        for (int i = 0; i < 12; i++) {
            stopped = Trainer.fromJson(stopped.toJson(), null, BEHAVIOUR);
            assertEquals(evolve(straight, 1), evolve(stopped, 1));
        }
        assertEquals(straight.toJson(), stopped.toJson());
    }

    @Test
    void needsTheBehaviourAgain() {
        var trainer = trainer(settings());
        evolve(trainer, 3);
        String saved = trainer.toJson();
        for (var failure : List.of(
                assertThrows(SaveFormatException.class, () -> Trainer.fromJson(saved)),
                assertThrows(SaveFormatException.class, () -> Trainer.fromJson(saved, WORST)))) {
            assertTrue(failure.getMessage().contains("behaviour distance"), failure.getMessage());
            assertTrue(failure.getMessage().contains("Trainer.fromJson(json, selection, behaviour)"),
                    failure.getMessage());
        }
        assertThrows(IllegalArgumentException.class, () -> Trainer.fromJson(saved, null, null));
        assertFalse(Trainer.fromJson(saved, null, BehaviourDistance.none()).toJson().contains("behaviourWeight"));
    }

    @Test
    void takesASelectionToo() {
        var straight = trainer(settings().selection(WORST));
        var stopped = trainer(settings().selection(WORST));
        evolve(straight, 3);
        evolve(stopped, 3);
        String saved = stopped.toJson();
        var failure = assertThrows(SaveFormatException.class, () -> Trainer.fromJson(saved, null, BEHAVIOUR));
        assertTrue(failure.getMessage().contains("selection"), failure.getMessage());
        assertEquals(evolve(straight, 3), evolve(Trainer.fromJson(saved, WORST, BEHAVIOUR), 3));
    }

    @Test
    void startsToCountInATrainerThatWasSavedWithoutIt() {
        var without = trainer(settings().behaviour(BehaviourDistance.none()));
        evolve(without, 3);
        var loaded = Trainer.fromJson(without.toJson(), null, BEHAVIOUR);
        assertNotEquals(evolve(without, 3), evolve(loaded, 3));
        assertTrue(loaded.toJson().contains("\"behaviourWeight\":2.0"));
    }

    @Test
    void canRepeatAGenerationAfterTheBehaviourFailed() {
        boolean[] fails = {false};
        var straight = trainer(settings());
        var failing = trainer(settings().behaviour(BehaviourDistance.of(genome -> {
            if (fails[0]) {
                throw new ArithmeticException();
            }
            return reactions(genome);
        }, 2)));
        evolve(straight, 3);
        evolve(failing, 3);
        String before = failing.toJson();
        fails[0] = true;
        assertThrows(ArithmeticException.class, () -> evolve(failing, 1));
        assertEquals(before, failing.toJson());
        fails[0] = false;
        assertEquals(evolve(straight, 3), evolve(failing, 3));
    }
}
