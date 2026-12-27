package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.species.Speciation;
import lu.unreal.omnius.species.SpeciationSettings;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;
import org.junit.jupiter.api.Test;

/**
 * Checks that the behaviour distance changes nothing for whoever doesn't use it. The files in {@code v2.0.0} are what
 * that version of the library, which didn't have it, made of the same settings and seeds. Like those in {@code v1},
 * they must never change; if evolution itself changes on purpose, this comparison has done its work.
 */
class WithoutBehaviourTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withoutMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.3)
            .compatibilityThreshold(1.5)
            .build();

    @Test
    void trainingIsAsInVersion200() {
        assertEquals(SavedFiles.read("v2.0.0", "trainer"), train(trainer(), 10).toJson());
    }

    @Test
    void aLoadedTrainerGoesOnAsInVersion200() {
        assertEquals(SavedFiles.read("v2.0.0", "trainer-later"),
                train(Trainer.fromJson(SavedFiles.read("v2.0.0", "trainer")), 5).toJson());
    }

    @Test
    void speciesAreAsInVersion200() {
        var neat = Neat.create(LIVELY, 7);
        assertEquals(SavedFiles.read("v2.0.0", "species"),
                species(neat, Speciation.create(neat, SpeciationSettings.towards(4))));
    }

    private static Trainer trainer() {
        // Several threads, low limits and more than one species, so that every part of a generation matters.
        return Trainer.create(Neat.create(LIVELY, 7), TrainerSettings.builder().populationSize(30)
                .speciesStagnationLimit(3).populationStagnationLimit(4)
                .speciation(SpeciationSettings.towards(4)).build());
    }

    private static Trainer train(Trainer trainer, int generations) {
        for (int i = 0; i < generations; i++) {
            trainer.evolve(WithoutBehaviourTest::noisyScore);
        }
        return trainer;
    }

    private static double noisyScore(Genome genome, RandomGenerator random) {
        return Brain.of(genome).tick(1, -1)[0] + genome.connections().size() * 0.01 + random.nextGaussian();
    }

    /** {@return the species ids of a drifting population and the threshold, for each generation, and the saved end} */
    private static String species(Neat neat, Speciation speciation) {
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < 25; i++) {
            genomes.add(neat.newGenome());
        }
        List<String> generations = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            genomes.replaceAll(neat::mutate);
            generations.add("{\"ids\":" + Arrays.toString(speciation.assign(genomes)) + ",\"threshold\":"
                    + speciation.threshold() + "}");
        }
        return "{\"generations\":" + generations + ",\"speciation\":" + speciation.toJson() + ",\"neat\":"
                + neat.toJson() + "}";
    }
}
