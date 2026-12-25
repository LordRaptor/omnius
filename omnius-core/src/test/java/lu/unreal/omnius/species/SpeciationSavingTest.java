package lu.unreal.omnius.species;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class SpeciationSavingTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.4)
            .compatibilityThreshold(1)
            .build();

    /** A simulation without generations: creatures with brains live on, and now and then one is replaced. */
    private static final class World {
        private final Neat neat;
        private final Speciation speciation;
        private final List<Brain> brains;

        World(Neat neat, Speciation speciation, List<Brain> brains) {
            this.neat = neat;
            this.speciation = speciation;
            this.brains = brains;
        }

        static World create(long seed) {
            var neat = Neat.create(LIVELY, seed);
            var brains = new ArrayList<Brain>();
            for (int i = 0; i < 12; i++) {
                brains.add(Brain.of(neat.newGenome()));
            }
            return new World(neat, Speciation.create(neat, SpeciationSettings.towards(3)), brains);
        }

        /** Loads everything from text only. */
        World savedAndLoaded() {
            var loadedNeat = Neat.fromJson(neat.toJson());
            var loadedBrains = new ArrayList<Brain>();
            for (Brain brain : brains) {
                loadedBrains.add(Brain.fromJson(Genome.fromJson(brain.genome().toJson()), brain.stateToJson()));
            }
            return new World(loadedNeat, Speciation.fromJson(loadedNeat, speciation.toJson()), loadedBrains);
        }

        /** {@return everything that can be seen of this step} */
        List<Object> step() {
            var seen = new ArrayList<>();
            for (Brain brain : brains) {
                seen.add(brain.tick(neat.random().nextDouble(), 1)[0]);
            }
            for (int i = 0; i < 3; i++) {
                Genome first = brains.get(neat.random().nextInt(brains.size())).genome();
                Genome second = brains.get(neat.random().nextInt(brains.size())).genome();
                brains.set(neat.random().nextInt(brains.size()), Brain.of(neat.breed(first, second)));
            }
            for (int id : speciation.assign(brains.stream().map(Brain::genome).toList())) {
                seen.add(id);
            }
            seen.add(speciation.species());
            seen.add(speciation.threshold());
            return seen;
        }
    }

    private final Neat neat = Neat.create(LIVELY.toBuilder().compatibilityThreshold(0.5).build(), 5);

    private Speciation grouped(SpeciationSettings settings) {
        var speciation = Speciation.create(neat, settings);
        speciation.assign(List.of(neat.newGenome(), neat.newGenome(), neat.newGenome(), neat.newGenome()));
        assertTrue(speciation.species().size() > 1);
        return speciation;
    }

    private void assertRejected(Speciation original, String pattern, String replacement, String messagePart) {
        String saved = original.toJson();
        String changed = saved.replaceFirst(pattern, replacement);
        assertTrue(!changed.equals(saved), pattern + " in " + saved);
        var failure = assertThrows(SaveFormatException.class, () -> Speciation.fromJson(neat, changed));
        assertTrue(failure.getMessage().contains("omnius-speciation"), failure.getMessage());
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    @Test
    void aSimulationContinuesAsIfItHadNeverStopped() {
        var world = World.create(8);
        for (int i = 0; i < 30; i++) {
            world.step();
        }
        var loaded = world.savedAndLoaded();
        for (int i = 0; i < 30; i++) {
            assertEquals(world.step(), loaded.step());
        }
    }

    @Test
    void keepsSettingsThresholdSpeciesAndTheNextId() {
        var settings = new SpeciationSettings(1, 0.125, 0.25);
        var speciation = grouped(settings);
        var loaded = Speciation.fromJson(neat, speciation.toJson());
        assertEquals(settings, loaded.settings());
        assertEquals(0.625, loaded.threshold());
        assertEquals(speciation.species(), loaded.species());

        // The last species dies, and its id is still not used again.
        int species = speciation.species().size();
        Genome first = speciation.species().getFirst().representative();
        assertArrayEquals(new int[] {0}, speciation.assign(List.of(first)));
        loaded = Speciation.fromJson(neat, speciation.toJson());
        assertEquals(1, loaded.species().size());
        loaded.assign(List.of());
        assertArrayEquals(new int[] {species}, loaded.assign(List.of(first)));
    }

    @Test
    void savesAnUnusedOne() {
        var neat = Neat.create(LIVELY, 1);
        var loaded = Speciation.fromJson(neat, Speciation.create(neat, SpeciationSettings.fixed()).toJson());
        assertEquals(List.of(), loaded.species());
        assertEquals(1, loaded.threshold());
        assertArrayEquals(new int[] {0}, loaded.assign(List.of(neat.newGenome())));
    }

    @Test
    void rejectsInconsistentDocuments() {
        var speciation = grouped(SpeciationSettings.towards(1));
        assertRejected(speciation, "\"id\":1,\"size\"", "\"id\":0,\"size\"", "ascending");
        assertRejected(speciation, "\"nextSpeciesId\":\\d+", "\"nextSpeciesId\":1", "nextSpeciesId");
        assertRejected(speciation, "\"nextSpeciesId\":\\d+", "\"nextSpeciesId\":-1", "nextSpeciesId");
        assertRejected(speciation, "\"size\":\\d+", "\"size\":0", "size");
        assertRejected(speciation, "\"threshold\":[\\d.]+", "\"threshold\":0.1", "minimumThreshold");
        assertRejected(speciation, "\"threshold\":[\\d.]+", "\"threshold\":-1", "threshold");
        assertRejected(speciation, "\"thresholdStep\":[\\d.]+", "\"thresholdStep\":-1", "thresholdStep");
        assertRejected(speciation, "\"id\":2,\"type\":\"BIAS\"", "\"id\":2,\"type\":\"INPUT\"",
                "species[0].representative: invalid omnius-genome document");
    }

    @Test
    void rejectsAFixedThresholdThatDiffersFromTheOneOfTheNeat() {
        assertRejected(grouped(SpeciationSettings.fixed()), "\"threshold\":[\\d.]+", "\"threshold\":0.75",
                "compatibilityThreshold");
    }

    @Test
    void neverRunsOutOfSpeciesIdsUnnoticed() {
        var speciation = grouped(SpeciationSettings.fixed());
        String saved = speciation.toJson();
        assertRejected(speciation, "\"nextSpeciesId\":\\d+", "\"nextSpeciesId\":2147483647", "nextSpeciesId");

        // One more id can be given, and what is saved then can be loaded.
        var last = Speciation.fromJson(neat,
                saved.replaceFirst("\"nextSpeciesId\":\\d+", "\"nextSpeciesId\":2147483645"));
        Genome genome = speciation.species().getFirst().representative();
        Genome other = speciation.species().get(1).representative();
        last.assign(List.of());
        assertArrayEquals(new int[] {2147483645}, last.assign(List.of(genome)));
        String full = last.toJson();
        long[] state = neat.random().state();
        assertThrows(IllegalStateException.class, () -> last.assign(List.of(other, genome)));
        assertEquals(full, last.toJson());
        assertArrayEquals(state, neat.random().state());
        assertEquals(full, Speciation.fromJson(neat, full).toJson());
        assertArrayEquals(new int[] {2147483645}, last.assign(List.of(genome)));
    }

    @Test
    void rejectsGenomesOfAnotherRun() {
        var speciation = grouped(SpeciationSettings.fixed());
        var stranger = Neat.create(Settings.builder(3, 1, BrainKind.withMemory())
                .compatibilityThreshold(0.5).build(), 1);
        var failure = assertThrows(SaveFormatException.class,
                () -> Speciation.fromJson(stranger, speciation.toJson()));
        assertTrue(failure.getMessage().contains("representative of species 0"), failure.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Speciation.fromJson(null, speciation.toJson()));
        assertThrows(IllegalArgumentException.class, () -> Speciation.fromJson(stranger, null));
    }

    @Test
    void doesNotSaveWhatCouldNotBeLoaded() {
        var speciation = grouped(SpeciationSettings.fixed());
        neat.forgetExcept(List.of());
        var failure = assertThrows(IllegalStateException.class, speciation::toJson);
        assertTrue(failure.getMessage().contains("representative of species 0"), failure.getMessage());
    }
}
