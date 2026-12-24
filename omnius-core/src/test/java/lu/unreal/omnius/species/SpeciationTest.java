package lu.unreal.omnius.species;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import org.junit.jupiter.api.Test;

class SpeciationTest {
    /** With this, the distance of two genomes made by {@link #weighing} is the difference of their weights. */
    private static final Settings SETTINGS = Settings.builder(3, 1, BrainKind.withoutMemory())
            .weightCoefficient(1)
            .compatibilityThreshold(1)
            .build();

    private final Neat neat = Neat.create(SETTINGS, 1);
    private final Genome base = neat.newGenome();

    private Genome weighing(double weight) {
        return Genome.of(base.brainKind(), base.nodes(), base.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), weight, true))
                .toList());
    }

    private List<Genome> population(double... weights) {
        return Arrays.stream(weights).mapToObj(this::weighing).toList();
    }

    private Speciation fixed() {
        return Speciation.create(neat, SpeciationSettings.fixed());
    }

    private static List<Integer> ids(Speciation speciation) {
        return speciation.species().stream().map(Species::id).toList();
    }

    private static List<Integer> sizes(Speciation speciation) {
        return speciation.species().stream().map(Species::size).toList();
    }

    @Test
    void groupsSimilarGenomesAndSeparatesDifferentOnes() {
        var speciation = fixed();
        var genomes = population(0, 0.5, 5, 5.5, 0.25);

        assertArrayEquals(new int[] {0, 0, 1, 1, 0}, speciation.assign(genomes));

        assertEquals(List.of(0, 1), ids(speciation));
        assertEquals(List.of(3, 2), sizes(speciation));
        assertTrue(genomes.subList(2, 4).contains(speciation.species().get(1).representative()));
    }

    @Test
    void joinsTheFirstSpeciesWithinTheThreshold() {
        // The third is as close to both founders; the second is not below the threshold of the first.
        assertArrayEquals(new int[] {0, 1, 0}, fixed().assign(population(0, 1, 0.5)));
    }

    @Test
    void keepsIdsAcrossCallsAndNeverReusesThem() {
        var speciation = fixed();
        assertArrayEquals(new int[] {0, 1}, speciation.assign(population(0, 5)));
        assertArrayEquals(new int[] {1, 0}, speciation.assign(population(5.5, 0.5)));
        assertArrayEquals(new int[] {1}, speciation.assign(population(5)));
        assertEquals(List.of(1), ids(speciation));
        assertArrayEquals(new int[] {2, 1}, speciation.assign(population(0, 5)));
        assertEquals(List.of(1, 2), ids(speciation));
    }

    @Test
    void picksARandomMemberAsRepresentative() {
        var genomes = population(0, 0.5);
        var picked = new HashSet<Genome>();
        var speciation = fixed();
        for (int i = 0; i < 50; i++) {
            speciation.assign(genomes);
            picked.add(speciation.species().getFirst().representative());
        }
        assertEquals(new HashSet<>(genomes), picked);
    }

    @Test
    void countsAGenomeListedTwiceTwice() {
        var speciation = fixed();
        var genome = weighing(0);

        assertArrayEquals(new int[] {0, 0}, speciation.assign(List.of(genome, genome)));

        assertEquals(List.of(new Species(0, genome, 2)), speciation.species());
    }

    @Test
    void removesAllSpeciesForAnEmptyListButKeepsTheThreshold() {
        var speciation = Speciation.create(neat, SpeciationSettings.towards(3));
        speciation.assign(population(0));
        double threshold = speciation.threshold();

        assertArrayEquals(new int[0], speciation.assign(List.of()));

        assertEquals(List.of(), speciation.species());
        assertEquals(threshold, speciation.threshold());
        assertArrayEquals(new int[] {1}, speciation.assign(population(0)));
    }

    @Test
    void changesNothingIfAGenomeIsRejected() {
        var speciation = Speciation.create(neat, SpeciationSettings.towards(5));
        var stranger = Neat.create(Settings.builder(2, 1, BrainKind.withoutMemory()).build(), 1).newGenome();
        assertThrows(IllegalArgumentException.class, () -> speciation.assign(List.of(stranger)));
        speciation.assign(population(0, 5));
        var species = speciation.species();
        double threshold = speciation.threshold();
        long[] state = neat.random().state();

        var failure = assertThrows(IllegalArgumentException.class,
                () -> speciation.assign(List.of(weighing(9), stranger)));
        assertTrue(failure.getMessage().startsWith("genome 1 "), failure.getMessage());
        assertThrows(IllegalArgumentException.class, () -> speciation.assign(Arrays.asList(weighing(9), null)));
        assertThrows(IllegalArgumentException.class, () -> speciation.assign(null));

        assertEquals(species, speciation.species());
        assertEquals(threshold, speciation.threshold());
        assertArrayEquals(state, neat.random().state());
        assertArrayEquals(new int[] {2}, speciation.assign(population(9)));
    }

    @Test
    void needsTheNeatToRememberTheRepresentatives() {
        var speciation = fixed();
        var other = neat.mutate(base);
        while (other.connections().size() == base.connections().size()) {
            other = neat.mutate(other);
        }
        speciation.assign(List.of(other));

        neat.forgetExcept(List.of(base));

        var failure = assertThrows(IllegalArgumentException.class, () -> speciation.assign(List.of(base)));
        assertTrue(failure.getMessage().startsWith("representative of species 0 "), failure.getMessage());
        assertEquals(List.of(0), ids(speciation));
    }

    @Test
    void movesTheThresholdUpWhileThereAreTooManySpecies() {
        var speciation = Speciation.create(neat, SpeciationSettings.towards(1));
        var genomes = population(0, 1.5);

        speciation.assign(genomes);
        assertEquals(1.3, speciation.threshold(), 1e-12);
        speciation.assign(genomes);
        assertEquals(1.6, speciation.threshold(), 1e-12);
        // Now they fit into one species, which is the target, so the threshold stays.
        speciation.assign(genomes);
        assertEquals(1, speciation.species().size());
        assertEquals(1.6, speciation.threshold(), 1e-12);
    }

    @Test
    void movesTheThresholdDownToTheMinimumWhileThereAreTooFewSpecies() {
        var speciation = Speciation.create(neat, new SpeciationSettings(3, 0.3, 0.3));
        var genomes = population(0);

        for (double expected : new double[] {0.7, 0.4, 0.3, 0.3}) {
            speciation.assign(genomes);
            assertEquals(expected, speciation.threshold(), 1e-12);
        }
    }

    @Test
    void keepsAFixedThreshold() {
        var speciation = fixed();
        speciation.assign(population(0, 5, 10));
        speciation.assign(population(0));
        assertEquals(1, speciation.threshold());
    }

    @Test
    void comparesWithItsOwnThresholdWithoutAffectingTheNeat() {
        var speciation = Speciation.create(neat, SpeciationSettings.towards(1));
        var a = weighing(0);
        var b = weighing(1.1);
        assertFalse(speciation.compatible(a, b));

        speciation.assign(List.of(a, b));

        assertTrue(speciation.compatible(a, b));
        assertFalse(neat.compatible(a, b));
    }

    @Test
    void givesTheSameIdsForTheSameSeed() {
        var settings = Settings.builder(3, 2, BrainKind.withoutMemory())
                .addNodeProbability(0.4)
                .addConnectionProbability(0.6)
                .compatibilityThreshold(1.5)
                .build();

        assertEquals(history(settings), history(settings));
    }

    /** The results of a few generations of a population that drifts. */
    private static List<Object> history(Settings settings) {
        var neat = Neat.create(settings, 7);
        var speciation = Speciation.create(neat, SpeciationSettings.towards(4));
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < 40; i++) {
            genomes.add(neat.newGenome());
        }
        var results = new ArrayList<Object>();
        for (int generation = 0; generation < 20; generation++) {
            genomes.replaceAll(neat::mutate);
            results.add(Arrays.stream(speciation.assign(genomes)).boxed().toList());
            results.add(speciation.species());
            results.add(speciation.threshold());
        }
        return results;
    }

    @Test
    void rejectsAMinimumAboveTheThresholdOnlyWithATarget() {
        var above = new SpeciationSettings(2, 0.3, 2);
        assertThrows(IllegalArgumentException.class, () -> Speciation.create(neat, above));
        assertEquals(1, Speciation.create(neat, new SpeciationSettings(0, 0.3, 2)).threshold());
    }

    @Test
    void rejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> Speciation.create(null, SpeciationSettings.fixed()));
        assertThrows(IllegalArgumentException.class, () -> Speciation.create(neat, null));
        assertThrows(IllegalArgumentException.class, () -> new SpeciationSettings(-1, 0.3, 0.3));
        assertThrows(IllegalArgumentException.class, () -> new SpeciationSettings(1, -0.3, 0.3));
        assertThrows(IllegalArgumentException.class, () -> new SpeciationSettings(1, Double.NaN, 0.3));
        assertThrows(IllegalArgumentException.class, () -> new SpeciationSettings(1, 0.3, -0.3));
        assertThrows(IllegalArgumentException.class,
                () -> new SpeciationSettings(1, 0.3, Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> new Species(-1, base, 1));
        assertThrows(IllegalArgumentException.class, () -> new Species(0, null, 1));
        assertThrows(IllegalArgumentException.class, () -> new Species(0, base, 0));
    }

    @Test
    void namesTheUsualSettings() {
        assertEquals(new SpeciationSettings(0, 0, 0), SpeciationSettings.fixed());
        assertEquals(new SpeciationSettings(8, 0.3, 0.3), SpeciationSettings.towards(8));
    }
}
