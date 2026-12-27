package lu.unreal.omnius.species;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class BehaviourDistanceTest {
    /** With this, the distance of two genomes made by {@link #weighing} is the difference of their weights. */
    private static final Settings SETTINGS = Settings.builder(1, 1, BrainKind.withoutMemory())
            .weightCoefficient(1)
            .compatibilityThreshold(1)
            .build();

    private final Neat neat = Neat.create(SETTINGS, 1);
    private final Genome base = neat.newGenome();
    /** The genomes that {@link #sign} was asked about. */
    private final List<Genome> asked = new ArrayList<>();

    private Genome weighing(double weight) {
        return Genome.of(base.brainKind(), base.nodes(), base.connections().stream()
                .map(c -> new ConnectionGene(c.innovation(), c.source(), c.target(), weight, true))
                .toList());
    }

    private List<Genome> population(double... weights) {
        return Arrays.stream(weights).mapToObj(this::weighing).toList();
    }

    private static double weight(Genome genome) {
        return genome.connections().getFirst().weight();
    }

    /** A behaviour that turns over at 0, however small the difference of the genomes is. */
    private double[] sign(Genome genome) {
        asked.add(genome);
        return new double[] {weight(genome) < 0 ? 0 : 1, 7};
    }

    private Speciation speciation(SpeciationSettings settings, Behaviour behaviour, double weight) {
        return Speciation.create(neat, settings, BehaviourDistance.of(behaviour, weight));
    }

    private Speciation fixed(Behaviour behaviour, double weight) {
        return speciation(SpeciationSettings.fixed(), behaviour, weight);
    }

    @Test
    void separatesSimilarGenomesThatBehaveDifferently() {
        var genomes = population(-0.1, 0.1, -0.2, 0.2);
        assertArrayEquals(new int[] {0, 0, 0, 0},
                Speciation.create(neat, SpeciationSettings.fixed()).assign(genomes));
        assertArrayEquals(new int[] {0, 1, 0, 1}, fixed(this::sign, 2).assign(genomes));
    }

    @Test
    void addsTheMeanAbsoluteDifferenceTimesTheWeight() {
        // The signatures differ by 1 and 0, so by 0.5 on average. The genomes differ by 0.25.
        var a = weighing(-0.125);
        var b = weighing(0.125);
        assertFalse(fixed(this::sign, 1.5).compatible(a, b), "0.25 + 0.75 is not below 1");
        assertTrue(fixed(this::sign, 1.49).compatible(a, b));
        assertTrue(fixed(this::sign, 1.49).compatible(b, a));
        assertArrayEquals(new int[] {0, 1}, fixed(this::sign, 1.5).assign(List.of(a, b)));
        assertArrayEquals(new int[] {0, 0}, fixed(this::sign, 1.49).assign(List.of(a, b)));
        assertTrue(neat.compatible(a, b));
    }

    @Test
    void asksOncePerGenomeAndAssignment() {
        var speciation = fixed(this::sign, 2);
        Genome twice = weighing(5);
        var genomes = List.of(weighing(-0.1), weighing(0.1), twice, twice, weighing(5));
        speciation.assign(genomes);
        assertEquals(List.of(genomes.get(0), genomes.get(1), twice), asked, "each once, in the order of the list");
        assertEquals(3, speciation.species().size());

        // The representatives are genomes of the list again, so they cost nothing more.
        asked.clear();
        speciation.assign(genomes);
        assertEquals(3, asked.size());

        // Those that aren't in the list are asked about after it, by species.
        asked.clear();
        var representatives = speciation.species().stream().map(Species::representative).toList();
        speciation.assign(population(-0.2));
        assertEquals(weighing(-0.2), asked.getFirst());
        assertEquals(representatives, asked.subList(1, asked.size()));
    }

    @Test
    void comparesRepresentativesByTheirBehaviourOfNow() {
        // The question changes between two assignments, as recorded inputs do. An old answer would match neither.
        double[] question = {1};
        var speciation = fixed(genome -> new double[] {weight(genome) * question[0]}, 1);
        var genomes = population(-0.2, 0.2);
        question[0] = 10;
        assertArrayEquals(new int[] {0, 1}, speciation.assign(genomes));
        question[0] = -1000;
        assertArrayEquals(new int[] {0, 1}, speciation.assign(genomes));
    }

    @Test
    void movesTheThresholdByTheCombinedDistance() {
        var speciation = speciation(new SpeciationSettings(1, 0.5, 0.25), this::sign, 4);
        var genomes = population(-0.125, 0.125);
        // Their distance is 0.25 + 2, so they become one species above that.
        for (double threshold : new double[] {1.5, 2, 2.5}) {
            assertFalse(speciation.compatible(genomes.get(0), genomes.get(1)));
            speciation.assign(genomes);
            assertEquals(2, speciation.species().size());
            assertEquals(threshold, speciation.threshold());
        }
        assertTrue(speciation.compatible(genomes.get(0), genomes.get(1)));
        speciation.assign(genomes);
        assertEquals(1, speciation.species().size());
        assertEquals(2.5, speciation.threshold());
    }

    @Test
    void separatesByBehaviourAtTheMinimumThreshold() {
        var speciation = speciation(new SpeciationSettings(3, 1, 0.5), this::sign, 1);
        var genomes = population(-0.01, 0.01);
        assertArrayEquals(new int[] {0, 0}, speciation.assign(genomes));
        assertEquals(0.5, speciation.threshold());
        speciation.assign(genomes);
        assertEquals(2, speciation.species().size());
    }

    @Test
    void doesNotAskWithoutAWeight() {
        for (BehaviourDistance off : List.of(BehaviourDistance.none(),
                BehaviourDistance.of(this::sign, 0), BehaviourDistance.of(this::sign, -0.0))) {
            assertEquals(0, off.weight());
            var speciation = Speciation.create(neat, SpeciationSettings.fixed(), off);
            assertArrayEquals(new int[] {0, 0}, speciation.assign(population(-0.1, 0.1)));
            assertTrue(speciation.compatible(weighing(-0.1), weighing(0.1)));
        }
        assertEquals(List.of(), asked);
    }

    @Test
    void enduresHugeWeightsAndValues() {
        // The products are too large for a double, but equal behaviour still has the distance 0.
        var speciation = fixed(genome -> new double[] {weight(genome) < 0 ? -Double.MAX_VALUE : Double.MAX_VALUE,
                Double.MAX_VALUE}, Double.MAX_VALUE);
        assertArrayEquals(new int[] {0, 1, 0, 1}, speciation.assign(population(-0.1, 0.1, -0.2, 0.2)));
        assertArrayEquals(new int[] {0, 1}, speciation.assign(population(-0.1, 0.1)));
    }

    @Test
    void doesNotKeepTheArrayOfTheFunction() {
        double[] reused = new double[2];
        var speciation = fixed(genome -> {
            System.arraycopy(sign(genome), 0, reused, 0, 2);
            return reused;
        }, 2);
        assertArrayEquals(new int[] {0, 1}, speciation.assign(population(-0.1, 0.1)));
        assertFalse(speciation.compatible(weighing(-0.1), weighing(0.1)));
    }

    @Test
    void asksNothingForAnEmptyList() {
        var speciation = fixed(this::sign, 2);
        speciation.assign(population(0));
        asked.clear();
        assertArrayEquals(new int[0], speciation.assign(List.of()));
        assertEquals(List.of(), asked);
    }

    @Test
    void comparesWithoutAskingIfTheGenomesAreTooFarApart() {
        var speciation = fixed(this::sign, 2);
        assertFalse(speciation.compatible(weighing(0), weighing(5)));
        assertEquals(List.of(), asked);
        assertTrue(speciation.compatible(weighing(0), weighing(0.5)));
        assertEquals(2, asked.size());
    }

    @Test
    void changesNothingIfASignatureIsBad() {
        assertBad(null, "null");
        assertBad(new double[0], "empty");
        assertBad(new double[] {1, Double.NaN}, "NaN");
        assertBad(new double[] {Double.POSITIVE_INFINITY, 1}, "Infinity");
        assertBad(new double[] {1, 2, 3}, "3");
    }

    /** Has the function give this for one genome, which is first in the list, and then a representative. */
    private void assertBad(double[] signature, String messagePart) {
        double[] weightOfBad = {Double.NaN};
        var speciation = speciation(SpeciationSettings.towards(5),
                genome -> weight(genome) == weightOfBad[0] ? signature : sign(genome), 2);
        speciation.assign(population(-0.1, 0.1));

        weightOfBad[0] = 0.3;
        var failure = assertUnchanged(IllegalArgumentException.class, speciation, population(-0.2, 0.3));
        assertTrue(failure.getMessage().contains("genome 1"), failure.getMessage());
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());

        weightOfBad[0] = 0.1;
        failure = assertUnchanged(IllegalArgumentException.class, speciation, population(-0.2, 0.3));
        assertTrue(failure.getMessage().contains("representative of species 1"), failure.getMessage());

        assertThrows(IllegalArgumentException.class, () -> speciation.compatible(weighing(0.2), weighing(0.1)));
    }

    @Test
    void passesOnAnExceptionOfTheFunctionAndChangesNothing() {
        var failure = new ArithmeticException();
        boolean[] fails = {false};
        var speciation = speciation(SpeciationSettings.towards(5), genome -> {
            if (fails[0] && weight(genome) == 0.3) {
                throw failure;
            }
            return sign(genome);
        }, 2);
        speciation.assign(population(-0.1, 0.1));
        fails[0] = true;
        assertSame(failure, assertUnchanged(ArithmeticException.class, speciation, population(-0.2, 9, 0.3)));
        assertSame(failure, assertThrows(ArithmeticException.class,
                () -> speciation.compatible(weighing(0.3), weighing(0.3))));
    }

    private <T extends Throwable> T assertUnchanged(Class<T> type, Speciation speciation, List<Genome> genomes) {
        String before = speciation.toJson();
        String neatBefore = neat.toJson();
        T failure = assertThrows(type, () -> speciation.assign(genomes));
        assertEquals(before, speciation.toJson());
        assertEquals(neatBefore, neat.toJson());
        return failure;
    }

    @Test
    void acceptsAnotherLengthInTheNextAssignment() {
        int[] length = {1};
        var speciation = fixed(genome -> {
            double[] signature = new double[length[0]];
            Arrays.fill(signature, weight(genome) < 0 ? 0 : 1);
            return signature;
        }, 2);
        assertArrayEquals(new int[] {0, 1}, speciation.assign(population(-0.1, 0.1)));
        length[0] = 5;
        assertArrayEquals(new int[] {1, 0}, speciation.assign(population(0.1, -0.1)));
    }

    @Test
    void checksItsArguments() {
        for (double weight : new double[] {-0.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            var failure = assertThrows(IllegalArgumentException.class, () -> BehaviourDistance.of(this::sign, weight));
            assertTrue(failure.getMessage().endsWith(": " + weight), failure.getMessage());
        }
        assertThrows(IllegalArgumentException.class, () -> BehaviourDistance.of(null, 0));
        assertThrows(IllegalArgumentException.class,
                () -> Speciation.create(neat, SpeciationSettings.fixed(), null));
        String saved = fixed(this::sign, 1).toJson();
        assertThrows(IllegalArgumentException.class, () -> Speciation.fromJson(neat, saved, null));
        assertEquals(2.5, BehaviourDistance.of(this::sign, 2.5).weight());
    }

    @Test
    void continuesExactlyAfterLoading() {
        var lively = Settings.builder(2, 2, BrainKind.withoutMemory()).outputActivation(Activation.TANH)
                .addNodeProbability(0.4).addConnectionProbability(0.5).build();
        Behaviour behaviour = genome -> new double[] {genome.nodes().size() % 3, weight(genome)};
        var distance = BehaviourDistance.of(behaviour, 1.5);
        var neat = Neat.create(lively, 3);
        var speciation = Speciation.create(neat, SpeciationSettings.towards(4), distance);
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < 20; i++) {
            genomes.add(neat.newGenome());
        }
        for (int i = 0; i < 5; i++) {
            genomes.replaceAll(neat::mutate);
            speciation.assign(genomes);
        }
        var loadedNeat = Neat.fromJson(neat.toJson());
        var loaded = Speciation.fromJson(loadedNeat, speciation.toJson(), distance);
        assertEquals(speciation.toJson(), loaded.toJson());
        var loadedGenomes = new ArrayList<>(genomes);
        for (int i = 0; i < 5; i++) {
            genomes.replaceAll(neat::mutate);
            loadedGenomes.replaceAll(loadedNeat::mutate);
            assertArrayEquals(speciation.assign(genomes), loaded.assign(loadedGenomes));
            assertEquals(speciation.toJson(), loaded.toJson());
        }
    }

    @Test
    void savesTheWeightOnlyIfThereIsOne() {
        String without = Speciation.create(neat, SpeciationSettings.fixed()).toJson();
        assertTrue(without.startsWith("{\"format\":\"omnius-speciation\",\"version\":1,"), without);
        assertFalse(without.contains("behaviour"), without);
        assertEquals(without, fixed(this::sign, 0).toJson());

        String with = fixed(this::sign, 2.5).toJson();
        assertEquals(without.replace("\"version\":1", "\"version\":2")
                .replace("},\"threshold\"", "},\"behaviourWeight\":2.5,\"threshold\""), with);
    }

    @Test
    void needsTheFunctionAgain() {
        var speciation = fixed(this::sign, 2.5);
        speciation.assign(population(-0.1, 0.1));
        String saved = speciation.toJson();
        var failure = assertThrows(SaveFormatException.class, () -> Speciation.fromJson(neat, saved));
        assertTrue(failure.getMessage().contains("2.5"), failure.getMessage());
        assertTrue(failure.getMessage().contains("behaviour distance"), failure.getMessage());

        // Loading asks nothing, as recorded inputs may not be there yet.
        asked.clear();
        var loaded = Speciation.fromJson(neat, saved, BehaviourDistance.of(this::sign, 2.5));
        assertEquals(List.of(), asked);
        assertEquals(saved, loaded.toJson());
        assertArrayEquals(new int[] {1, 0}, loaded.assign(population(0.1, -0.1)));
    }

    @Test
    void takesWhatIsPassedWhenLoading() {
        var genomes = population(-0.1, 0.1);
        var with = fixed(this::sign, 2.5);
        with.assign(genomes);

        var other = Speciation.fromJson(neat, with.toJson(), BehaviourDistance.of(this::sign, 1));
        assertTrue(other.compatible(genomes.get(0), genomes.get(1)));
        assertTrue(other.toJson().contains("\"behaviourWeight\":1.0"), other.toJson());

        var dropped = Speciation.fromJson(neat, with.toJson(), BehaviourDistance.none());
        assertTrue(dropped.toJson().contains("\"version\":1,"), dropped.toJson());
        assertArrayEquals(new int[] {0, 0}, dropped.assign(genomes));

        var without = Speciation.create(neat, SpeciationSettings.fixed());
        without.assign(genomes);
        var added = Speciation.fromJson(neat, without.toJson(), BehaviourDistance.of(this::sign, 2.5));
        assertEquals(2, Arrays.stream(added.assign(genomes)).distinct().count());
    }

    @Test
    void checksTheSavedWeightEvenIfItIsReplaced() {
        String saved = fixed(this::sign, 2.5).toJson();
        for (String wrong : List.of("0", "-1", "null", "\"x\"")) {
            String damaged = saved.replace("\"behaviourWeight\":2.5", "\"behaviourWeight\":" + wrong);
            for (var given : List.of(BehaviourDistance.of(this::sign, 1), BehaviourDistance.none())) {
                var failure = assertThrows(SaveFormatException.class, () -> Speciation.fromJson(neat, damaged, given));
                assertTrue(failure.getMessage().contains("behaviourWeight"), failure.getMessage());
            }
        }
        assertThrows(SaveFormatException.class, () -> Speciation.fromJson(neat,
                saved.replace("\"behaviourWeight\":2.5,", ""), BehaviourDistance.of(this::sign, 1)));
        // Version 1 doesn't know the field, so it means nothing there.
        String old = saved.replace("\"version\":2", "\"version\":1");
        assertTrue(Speciation.fromJson(neat, old).toJson().contains("\"version\":1"));
    }
}
