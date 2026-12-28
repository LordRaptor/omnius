package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Consumer;
import java.util.function.ToDoubleFunction;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.species.SpeciationSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class TrainerTest {
    /** Changes a lot, so that runs that differ anywhere soon differ everywhere. */
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withoutMemory())
            .addNodeProbability(0.3)
            .addConnectionProbability(0.3)
            .build();
    /** Children of one parent equal it, and every different genome is a species of its own. */
    private static final Settings CLONING = Settings.builder(2, 1, BrainKind.withoutMemory())
            .mutateWeightsProbability(0)
            .addNodeProbability(0)
            .addConnectionProbability(0)
            .enableConnectionProbability(0)
            .compatibilityThreshold(1e-9)
            .build();
    /** All genomes are one species. */
    private static final Settings ONE_SPECIES = LIVELY.toBuilder().compatibilityThreshold(1e9).build();
    /** Children always differ from their parents. */
    private static final Settings RESTLESS = ONE_SPECIES.toBuilder().mutateWeightsProbability(1).build();

    private static Trainer trainer(Settings settings, TrainerSettings.Builder trainerSettings) {
        return Trainer.create(Neat.create(settings, 1), trainerSettings.build());
    }

    private static TrainerSettings.Builder size(int populationSize) {
        return TrainerSettings.builder().populationSize(populationSize);
    }

    /** Four species of one genome each, whose children are exact copies. */
    private static Trainer cloning(int speciesLimit, int populationLimit) {
        return trainer(CLONING, size(4).mutationOnlyProbability(1).speciesStagnationLimit(speciesLimit)
                .populationStagnationLimit(populationLimit));
    }

    private static GroupScorer scores(double... scores) {
        return (genomes, random) -> scores;
    }

    /** Has a score for each genome that depends on its genes and on chance. */
    private static double noisyScore(Genome genome, RandomGenerator random) {
        return Brain.of(genome).tick(1, -1)[0] + genome.connections().size() * 0.1 + random.nextGaussian();
    }

    /** Runs a generation and returns which genomes of it the next one consists of, by position. */
    private static List<Integer> parents(Trainer trainer, double... scores) {
        List<Genome> before = trainer.genomes();
        trainer.evolveTogether(scores(scores));
        return trainer.genomes().stream().map(before::indexOf).toList();
    }

    @Test
    void startsWithNewGenomes() {
        Trainer trainer = trainer(LIVELY, size(5));
        Neat neat = Neat.create(LIVELY, 1);
        for (Genome genome : trainer.genomes()) {
            assertEquals(neat.newGenome(), genome);
        }
        assertEquals(5, trainer.genomes().size());
        assertEquals(0, trainer.generation());
        assertThrows(IllegalStateException.class, trainer::best);
        assertThrows(IllegalStateException.class, trainer::bestScore);
    }

    @Test
    void startsWithGivenGenomes() {
        var neat = Neat.create(RESTLESS, 1);
        List<Genome> given = List.of(neat.newGenome(), neat.newGenome(), neat.newGenome());
        String before = neat.toJson();
        Trainer trainer = Trainer.create(neat, size(3).build(), given);
        assertEquals(given, trainer.genomes());
        assertEquals(before, neat.toJson());
        assertEquals(0, trainer.generation());
        assertThrows(IllegalStateException.class, trainer::best);
        trainer.evolve(TrainerTest::noisyScore);
        assertEquals(1, trainer.generation());
    }

    @Test
    void fillsUpWithMutatedCopiesOfTheGivenGenomesInTurn() {
        var neat = Neat.create(RESTLESS, 1);
        List<Genome> given = List.of(neat.newGenome(), neat.newGenome());
        var same = Neat.fromJson(neat.toJson());
        var expected = new ArrayList<>(given);
        for (int parent : new int[] {0, 1, 0}) {
            expected.add(same.mutate(given.get(parent)));
        }
        assertEquals(expected, Trainer.create(neat, size(5).build(), given).genomes());
        assertEquals(5, new HashSet<>(expected).size());
    }

    @Test
    void continuesWithTheGenomesOfAnotherTrainerAndOtherSettings() {
        Trainer earlier = trainer(LIVELY, size(20));
        for (int i = 0; i < 10; i++) {
            earlier.evolve(TrainerTest::noisyScore);
        }
        Trainer all = Trainer.create(earlier.neat(), size(30).elitesPerSpecies(0).build(), earlier.genomes());
        assertEquals(earlier.genomes(), all.genomes().subList(0, 20));
        Trainer champion = Trainer.create(earlier.neat(), size(30).build(), List.of(earlier.best()));
        assertEquals(earlier.best(), champion.genomes().getFirst());
        for (Trainer trainer : List.of(all, champion)) {
            String saved = trainer.toJson();
            trainer.evolve(TrainerTest::noisyScore);
            assertEquals(30, trainer.genomes().size());
            Trainer loaded = Trainer.fromJson(saved);
            loaded.evolve(TrainerTest::noisyScore);
            assertEquals(trainer.toJson(), loaded.toJson());
        }
    }

    @Test
    void rejectsGenomesItCannotStartWith() {
        var neat = Neat.create(LIVELY, 1);
        Genome good = neat.newGenome();
        var two = size(2).build();
        String before = neat.toJson();
        assertRejected("genomes must not be null", () -> Trainer.create(neat, two, null));
        assertRejected("1 to 2 genomes", () -> Trainer.create(neat, two, List.of()));
        assertRejected("at most: 3", () -> Trainer.create(neat, two, List.of(good, good, good)));
        assertRejected("genomes[1] must not be null", () -> Trainer.create(neat, two, Arrays.asList(good, null)));
        var other = Neat.create(Settings.builder(3, 1, BrainKind.withoutMemory()).build(), 1);
        assertRejected("genomes[1] was rejected", () -> Trainer.create(neat, two, List.of(good, other.newGenome())));
        assertRejected("neat must not be null", () -> Trainer.create(null, two, List.of(good)));
        assertRejected("settings must not be null", () -> Trainer.create(neat, null, List.of(good)));
        var tooHigh = size(2).speciation(new SpeciationSettings(5, 0.1, 100)).build();
        assertRejected("minimumThreshold", () -> Trainer.create(neat, tooHigh, List.of(good)));
        // Nothing was drawn or numbered.
        assertEquals(before, neat.toJson());
    }

    @Test
    void reportsTheScoredGenerationAndMovesOn() {
        Trainer trainer = trainer(ONE_SPECIES, size(4));
        List<Genome> first = trainer.genomes();
        GenerationReport report = trainer.evolveTogether(scores(1, 4, 4, -1));

        assertEquals(new GenerationReport(0, first, List.of(1.0, 4.0, 4.0, -1.0),
                List.of(new SpeciesReport(0, 4, 4, 2, 0)), first.get(1), 4, 2), report);
        assertSame(first.get(1), report.best());
        assertEquals(1, trainer.generation());
        assertNotEquals(first, trainer.genomes());
        assertThrows(UnsupportedOperationException.class, () -> trainer.genomes().clear());

        List<Genome> second = trainer.genomes();
        report = trainer.evolveTogether(scores(0, 0, 3, 1));
        assertEquals(1, report.generation());
        assertEquals(second, report.genomes());
        assertSame(second.get(2), report.best());
        assertEquals(3, report.bestScore());
        assertSame(first.get(1), trainer.best());
        assertEquals(4, trainer.bestScore());
    }

    @Test
    void reportsTheSpeciesById() {
        Trainer trainer = cloning(0, 0);
        assertEquals(List.of(0, 0, 0, 1), parents(trainer, 3, 1, 0, 0));
        GenerationReport report = trainer.evolveTogether(scores(2, 4, 3, 5));
        assertEquals(List.of(new SpeciesReport(0, 3, 4, 3, 0), new SpeciesReport(1, 1, 5, 5, 0)), report.species());
    }

    @Test
    void scoresTheSameInParallelAndInSequence() {
        Trainer parallel = trainer(LIVELY, size(60).parallel(true));
        Trainer sequential = trainer(LIVELY, size(60).parallel(false));
        for (int i = 0; i < 20; i++) {
            assertEquals(sequential.evolve(TrainerTest::noisyScore), parallel.evolve(TrainerTest::noisyScore));
        }
        assertEquals(sequential.genomes(), parallel.genomes());
        assertEquals(sequential.best(), parallel.best());
    }

    @Test
    void givesEveryGenomeItsOwnGenerator() {
        Trainer trainer = trainer(LIVELY, size(5));
        for (int generation = 0; generation < 3; generation++) {
            List<Double> scores = trainer.evolve((genome, random) -> random.nextDouble()).scores();
            for (int i = 0; i < 5; i++) {
                assertEquals(SeededRandom.derived(1, generation, i).nextDouble(), scores.get(i));
            }
        }
    }

    @Test
    void scoresAWholeGenerationTogether() {
        Trainer trainer = trainer(LIVELY, size(5));
        for (int generation = 0; generation < 3; generation++) {
            List<Genome> expected = trainer.genomes();
            double number = SeededRandom.derived(1, generation).nextDouble();
            var calls = new ArrayList<List<Genome>>();
            trainer.evolveTogether((genomes, random) -> {
                calls.add(genomes);
                assertEquals(number, random.nextDouble());
                return new double[] {1, 2, 3, 4, 5};
            });
            assertEquals(List.of(expected), calls);
        }
    }

    @Test
    void keepsTheExactSizeWithAnyScores() {
        List<ToDoubleFunction<RandomGenerator>> kinds = List.of(random -> 0, random -> 7, random -> -7,
                random -> -random.nextDouble() - 1, RandomGenerator::nextGaussian,
                random -> random.nextBoolean() ? Double.MAX_VALUE : -Double.MAX_VALUE, random -> Double.MAX_VALUE,
                random -> random.nextBoolean() ? Double.MIN_VALUE : 0);
        Settings manySpecies = LIVELY.toBuilder().compatibilityThreshold(1).build();
        for (int size : new int[] {1, 2, 3, 50}) {
            for (int kind = 0; kind < kinds.size(); kind++) {
                ToDoubleFunction<RandomGenerator> score = kinds.get(kind);
                Trainer trainer = trainer(manySpecies, size(size));
                for (int i = 0; i < 30; i++) {
                    GenerationReport report = trainer.evolve((genome, random) -> score.applyAsDouble(random));
                    String run = "size " + size + ", kind " + kind + ", generation " + i;
                    assertEquals(size, trainer.genomes().size(), run);
                    assertTrue(Double.isFinite(report.averageScore()), run);
                    assertEquals(size, report.species().stream().mapToInt(SpeciesReport::size).sum(), run);
                }
            }
        }
    }

    @Test
    void failedScoringChangesNothing() {
        var problem = new IllegalStateException("the game crashed");
        List<Consumer<Trainer>> failures = List.of(
                trainer -> assertSame(problem, assertThrows(IllegalStateException.class,
                        () -> trainer.evolve((genome, random) -> {
                            throw problem;
                        }))),
                trainer -> assertSame(problem, assertThrows(IllegalStateException.class,
                        () -> trainer.evolveTogether((genomes, random) -> {
                            throw problem;
                        }))),
                trainer -> assertThrows(StackOverflowError.class, () -> trainer.evolve((genome, random) -> {
                    throw new StackOverflowError();
                })),
                trainer -> assertBadScore("NaN", trainer, Double.NaN),
                trainer -> assertBadScore("Infinity", trainer, Double.POSITIVE_INFINITY),
                trainer -> assertBadScore("-Infinity", trainer, Double.NEGATIVE_INFINITY),
                trainer -> assertRejected("9", () -> trainer.evolveTogether(scores(new double[9]))),
                trainer -> assertRejected("11", () -> trainer.evolveTogether(scores(new double[11]))),
                trainer -> assertRejected("null", () -> trainer.evolveTogether(scores((double[]) null))),
                trainer -> assertRejected("null", () -> trainer.evolve(null)),
                trainer -> assertRejected("null", () -> trainer.evolveTogether(null)));
        for (boolean parallel : new boolean[] {true, false}) {
            Trainer failing = trainer(LIVELY, size(10).parallel(parallel));
            Trainer smooth = trainer(LIVELY, size(10).parallel(parallel));
            failures.getFirst().accept(failing);
            assertThrows(IllegalStateException.class, failing::best);
            for (Consumer<Trainer> failure : failures) {
                failure.accept(failing);
                assertEquals(smooth.generation(), failing.generation());
                assertEquals(smooth.genomes(), failing.genomes());
                assertEquals(smooth.evolve(TrainerTest::noisyScore), failing.evolve(TrainerTest::noisyScore));
                assertEquals(smooth.best(), failing.best());
            }
        }
    }

    private static void assertBadScore(String value, Trainer trainer, double score) {
        Genome last = trainer.genomes().getLast();
        assertRejected(value, () -> trainer.evolve((genome, random) -> genome == last ? score : 1));
        double[] scores = new double[10];
        scores[9] = score;
        assertRejected(value, () -> trainer.evolveTogether(scores(scores)));
    }

    private static void assertRejected(String value, Runnable call) {
        var e = assertThrows(IllegalArgumentException.class, call::run);
        assertTrue(e.getMessage().contains(value), e.getMessage());
    }

    @Test
    void passesOnTheFailureOfTheFirstGenome() {
        Trainer trainer = trainer(LIVELY, size(100));
        List<Genome> genomes = trainer.genomes();
        for (int i = 0; i < 50; i++) {
            var e = assertThrows(IllegalStateException.class, () -> trainer.evolve((genome, random) -> {
                int position = genomes.indexOf(genome);
                if (position % 10 == 3) {
                    throw new IllegalStateException("genome " + position);
                }
                return 0;
            }));
            assertEquals("genome 3", e.getMessage());
        }
    }

    @Test
    void waitsForAllScorersIfOneThrowsAnUndeclaredCheckedException() {
        for (boolean parallel : new boolean[] {true, false}) {
            Trainer trainer = trainer(LIVELY, size(50).parallel(parallel));
            Genome first = trainer.genomes().getFirst();
            var problem = new IOException("the game file is missing");
            var running = new AtomicInteger();
            var e = assertThrows(UndeclaredThrowableException.class, () -> trainer.evolve((genome, random) -> {
                if (genome == first) {
                    throw TrainerTest.<RuntimeException>undeclared(problem);
                }
                running.incrementAndGet();
                LockSupport.parkNanos(20_000_000);
                running.decrementAndGet();
                return 0;
            }));
            assertEquals(0, running.get());
            assertSame(problem, e.getCause());
            assertEquals(0, trainer.generation());
        }
    }

    /** Throws any exception without declaring it, as other JVM languages can. */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T undeclared(Throwable exception) throws T {
        throw (T) exception;
    }

    @Test
    void dividesOffspringInProportionToTheAverageAboveTheLowestScore() {
        assertEquals(List.of(0, 0, 0, 1), parents(cloning(0, 0), 3, 1, 0, 0));
        assertEquals(List.of(0, 0, 0, 1), parents(cloning(0, 0), -1, -3, -4, -4));
        // 4/3 for each of three species: the lowest id gets the place left over.
        assertEquals(List.of(0, 0, 1, 2), parents(cloning(0, 0), 1, 1, 1, 0));
        // 0.94, 1.88 and 1.18: the places left over go to the largest remainders.
        assertEquals(List.of(0, 1, 1, 2), parents(cloning(0, 0), 5, 9, 6, 1));
        assertEquals(List.of(0, 1, 1, 2), parents(cloning(0, 0), 6, 9, 5, 1));
        assertEquals(List.of(0, 1, 2, 3), parents(cloning(0, 0), -2, -2, -2, -2));

        // The size of a species doesn't matter, only its average: 2 and 6 above the lowest.
        Trainer trainer = cloning(0, 0);
        assertEquals(List.of(0, 0, 0, 1), parents(trainer, 3, 1, 0, 0));
        assertEquals(List.of(0, 3, 3, 3), parents(trainer, 0, 3, 3, 6));
    }

    @Test
    void equalRemaindersGoToTheLowestIdDespiteRoundingErrors() {
        Trainer trainer = trainer(CLONING, size(12).mutationOnlyProbability(1));
        // Exactly 4.5 and 7.5 places, but 3.0 / 8 * 12 and the like may come out a little lower or higher.
        assertEquals(List.of(0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1, 1),
                parents(trainer, 3, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
    }

    @Test
    void theChampionOfALargeEnoughSpeciesSurvivesUnchanged() {
        Trainer large = trainer(RESTLESS, size(6));
        for (int i = 0; i < 10; i++) {
            Genome champion = large.genomes().get(4);
            large.evolveTogether(scores(1, 2, 3, 0, 9, 9));
            assertEquals(1, large.genomes().stream().filter(genome -> genome == champion).count());
        }
        Trainer small = trainer(RESTLESS, size(5));
        List<Genome> before = small.genomes();
        small.evolveTogether(scores(1, 2, 3, 0, 9));
        assertTrue(small.genomes().stream().noneMatch(before::contains));
    }

    @Test
    void asManyOfTheBestSurviveAsAreSet() {
        // The scores 9, 9, 7, 3, 2 and 0; the first of the equal ones counts as better.
        List<Integer> bestFirst = List.of(1, 4, 3, 5, 0, 2);
        for (int elites : new int[] {0, 1, 2, 3, 6, 7, Integer.MAX_VALUE}) {
            Trainer trainer = trainer(RESTLESS, size(6).elitesPerSpecies(elites));
            int kept = Math.min(elites, 6);
            assertEquals(bestFirst.subList(0, kept),
                    parents(trainer, 2, 9, 0, 7, 9, 3).stream().filter(position -> position >= 0).toList());
            assertEquals(6, trainer.genomes().size());
        }
    }

    @Test
    void noneSurviveInASpeciesThatIsTooSmall() {
        Trainer trainer = trainer(RESTLESS, size(5).elitesPerSpecies(3));
        assertEquals(List.of(-1, -1, -1, -1, -1), parents(trainer, 1, 2, 3, 0, 9));
    }

    @Test
    void noMoreSurviveThanTheSpeciesHasPlaces() {
        // The averages above the lowest score are 1 and 3, so the first species gets 3 of 12 places and the second 9.
        Trainer trainer = trainer(CLONING, size(12).mutationOnlyProbability(1).elitesPerSpecies(4));
        assertEquals(List.of(0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 1, 1), parents(trainer, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        List<Genome> before = trainer.genomes();
        trainer.evolveTogether(scores(0, 2, 0, 2, 0, 2, 3, 3, 3, 3, 3, 3));
        List<Genome> after = trainer.genomes();
        assertEquals(12, after.size());
        for (int i = 0; i < 3; i++) {
            assertSame(before.get(2 * i + 1), after.get(i));
        }
        for (int i = 0; i < 4; i++) {
            assertSame(before.get(6 + i), after.get(3 + i));
        }
        assertEquals(before.get(6), after.get(11));
    }

    @Test
    void aSpeciesCanHaveMorePlacesThanMembersToKeep() {
        // The second species has one member and gets all 12 places.
        Trainer trainer = trainer(CLONING, size(12).mutationOnlyProbability(1).elitesPerSpecies(5)
                .eliteMinimumSpeciesSize(1));
        List<Genome> before = trainer.genomes();
        assertEquals(Collections.nCopies(12, 1), parents(trainer, 0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        assertEquals(1, trainer.genomes().stream().filter(genome -> genome == before.get(1)).count());
    }

    @Test
    void negativeZeroIsTheSameAsZero() {
        Trainer trainer = trainer(ONE_SPECIES, size(6));
        Genome first = trainer.genomes().getFirst();
        GenerationReport report = trainer.evolveTogether(scores(-0.0, 0, 0, 0, 0, 0));
        assertEquals(List.of(0.0, 0.0, 0.0, 0.0, 0.0, 0.0), report.scores());
        assertTrue(trainer.genomes().stream().anyMatch(genome -> genome == first));
    }

    @Test
    void someChildrenHaveOnlyOneParent() {
        for (double share : new double[] {0, 0.25, 1}) {
            var parents = new AtomicInteger();
            Trainer trainer = trainer(ONE_SPECIES, size(2000).eliteMinimumSpeciesSize(2001)
                    .mutationOnlyProbability(share)
                    .selection((scores, random) -> {
                        parents.incrementAndGet();
                        return 0;
                    }));
            trainer.evolve((genome, random) -> 0);
            assertEquals(4000 - 2000 * share, parents.get(), share == 0.25 ? 100 : 0);
        }
    }

    @Test
    void speciesMateWithEachOtherOnlyIfAllowed() {
        for (double probability : new double[] {0, 1}) {
            Trainer trainer = trainer(CLONING, size(4).mutationOnlyProbability(0).interspeciesProbability(probability));
            assertEquals(List.of(0, 0, 0, 1), parents(trainer, 3, 1, 0, 0));
            List<Genome> before = trainer.genomes();
            // Both species get two places. A lone member can't choose a mate, so only the first can mix.
            trainer.evolveTogether(scores(1, 1, 1, 1));
            assertEquals(probability == 0, before.containsAll(trainer.genomes()));
        }
    }

    @Test
    void theParentWithTheHigherScoreDominates() {
        for (boolean betterFirst : new boolean[] {true, false}) {
            for (int seed = 0; seed < 20; seed++) {
                Trainer trainer = crossing(seed, betterFirst);
                Set<Integer> better = genes(trainer.genomes().get(1));
                trainer.evolveTogether(scores(1, 2));
                for (Genome child : trainer.genomes()) {
                    // All genes of the better parent, none of the other one, and the two of the new node.
                    assertTrue(genes(child).containsAll(better));
                    assertEquals(better.size() + 2, child.connections().size());
                }
            }
        }
    }

    @Test
    void parentsWithEqualScoresPassOnTheirGenesAlike() {
        int mixed = 0;
        for (int seed = 0; seed < 20; seed++) {
            Trainer trainer = crossing(seed, true);
            Set<Integer> first = genes(trainer.genomes().get(0));
            Set<Integer> second = genes(trainer.genomes().get(1));
            trainer.evolveTogether(scores(2, 2));
            for (Genome child : trainer.genomes()) {
                if (!genes(child).containsAll(first) && !genes(child).containsAll(second)) {
                    mixed++;
                }
            }
        }
        // If one parent dominated, every child would have all of its genes.
        assertTrue(mixed > 0);
    }

    @Test
    void theHigherScoreAlsoDominatesBetweenSpecies() {
        // Genomes are of one species if they have the same genes. Half of the children get a new node.
        Settings byGenes = LIVELY.toBuilder().addNodeProbability(0.5).addConnectionProbability(0)
                .weightCoefficient(0).compatibilityThreshold(0.5).build();
        var chosenFrom = new ArrayList<double[]>();
        Trainer trainer = trainer(byGenes, size(40).mutationOnlyProbability(0).interspeciesProbability(1)
                .eliteMinimumSpeciesSize(41).selection((scores, random) -> {
                    chosenFrom.add(scores.clone());
                    return 0;
                }));
        trainer.evolve((genome, random) -> 0);
        chosenFrom.clear();

        // Each species has a score of its own, which tells below what a parent's genes were.
        var species = new ArrayList<Set<Integer>>();
        trainer.genomes().stream().map(TrainerTest::genes).distinct().forEach(species::add);
        assertTrue(species.size() > 2);
        trainer.evolve((genome, random) -> species.indexOf(genes(genome)));
        int next = 0;
        for (Genome child : trainer.genomes()) {
            double[] home = chosenFrom.get(next++);
            double dominant = home.length == 1 ? home[0] : Math.max(home[0], chosenFrom.get(next++)[0]);
            Set<Integer> expected = species.get((int) dominant);
            assertTrue(genes(child).containsAll(expected));
            int added = child.connections().size() - expected.size();
            assertTrue(added == 0 || added == 2, "added " + added);
        }
        assertEquals(chosenFrom.size(), next);
    }

    /**
     * Two genomes of one species with different hidden nodes. All their children have both as parents, the better
     * one first or second, and get another node.
     */
    private static Trainer crossing(long seed, boolean betterFirst) {
        Settings growing = ONE_SPECIES.toBuilder().addNodeProbability(1).addConnectionProbability(0).build();
        var calls = new AtomicInteger();
        Trainer trainer = Trainer.create(Neat.create(growing, seed), size(2).mutationOnlyProbability(0)
                .selection((scores, random) -> calls.getAndIncrement() % 2 == 0 == betterFirst ? 0 : 1)
                .build());
        trainer.evolveTogether(scores(1, 1));
        return trainer;
    }

    private static Set<Integer> genes(Genome genome) {
        return genome.connections().stream().map(ConnectionGene::innovation).collect(Collectors.toSet());
    }

    @Test
    void stagnationCountsFromTheBestScoreEver() {
        Trainer trainer = trainer(ONE_SPECIES, size(3));
        double[] best = {5, 3, 4, 5, 6, 6, 7};
        int[] expected = {0, 1, 2, 3, 0, 1, 0};
        for (int i = 0; i < best.length; i++) {
            GenerationReport report = trainer.evolveTogether(scores(best[i], 0, 0));
            assertEquals(expected[i], report.species().getFirst().generationsWithoutImprovement());
        }
        assertEquals(7, trainer.bestScore());
    }

    @Test
    void stagnantSpeciesStopBreedingExceptTheOneWithTheBestScore() {
        Trainer trainer = cloning(1, 0);
        assertEquals(List.of(0, 1, 1, 2), parents(trainer, 5, 9, 6, 1));
        // The one that holds the best score continues, although it is now the worst.
        assertEquals(List.of(1, 1, 1, 1), parents(trainer, 5, 1, 1, 5));
    }

    @Test
    void ofSeveralSpeciesWithTheBestScoreOnlyTheFirstIsSpared() {
        Trainer trainer = cloning(1, 0);
        assertEquals(List.of(0, 0, 1, 2), parents(trainer, 9, 9, 6, 1));
        assertEquals(List.of(0, 0, 0, 0), parents(trainer, 5, 5, 7, 1));
    }

    @Test
    void ifAllSpeciesAreStagnantTheCurrentlyBestOneBreeds() {
        Trainer trainer = cloning(2, 0);
        assertEquals(List.of(0, 1, 1, 2), parents(trainer, 5, 9, 6, 1));
        // The one that holds the best score dies out.
        assertEquals(List.of(0, 0, 3, 3), parents(trainer, 5, 1, 1, 5));
        assertEquals(List.of(2, 2, 2, 2), parents(trainer, 4, 3, 5, 5));
    }

    @Test
    void stagnationCanBeTurnedOff() {
        Trainer trainer = cloning(0, 0);
        for (int i = 0; i < 50; i++) {
            assertEquals(List.of(0, 1, 2, 3), parents(trainer, 1, 1, 1, 1));
        }
    }

    @Test
    void aStagnantPopulationContinuesWithItsTwoBestSpecies() {
        Trainer trainer = cloning(0, 2);
        assertEquals(List.of(0, 1, 2, 3), parents(trainer, 1, 1, 1, 1));
        assertEquals(List.of(0, 1, 2, 3), parents(trainer, 1, 1, 1, 1));
        assertEquals(List.of(1, 1, 3, 3), parents(trainer, 0.8, 0.9, 0.7, 0.9));
    }

    @Test
    void populationStagnationStartsOverAfterwards() {
        // Every child founds a species, but keeps the weight of its first connection as a sign of its ancestor.
        Settings splitting = Settings.builder(10, 1, BrainKind.withoutMemory())
                .mutateWeightsProbability(0)
                .addNodeProbability(1)
                .addConnectionProbability(0)
                .enableConnectionProbability(0)
                .compatibilityThreshold(1e-9)
                .build();
        Trainer trainer = trainer(splitting, size(4).mutationOnlyProbability(1).populationStagnationLimit(2));
        for (int expected : new int[] {4, 4, 2, 2, 1}) {
            GenerationReport report = trainer.evolveTogether(scores(1, 1, 1, 1));
            assertEquals(4, report.species().size());
            var weights = new HashSet<Double>();
            trainer.genomes().forEach(genome -> weights.add(genome.connections().getFirst().weight()));
            assertEquals(expected, weights.size());
        }
    }

    @Test
    void aSelectionSeesTheScoresBestFirst() {
        var seen = new ArrayList<double[]>();
        Trainer trainer = trainer(ONE_SPECIES, size(4).selection((scores, random) -> {
            seen.add(scores.clone());
            return 0;
        }));
        trainer.evolveTogether(scores(2, 4, -1, 3));
        assertFalse(seen.isEmpty());
        seen.forEach(scores -> assertEquals("[4.0, 3.0, 2.0, -1.0]", Arrays.toString(scores)));
    }

    @Test
    void rejectsASelectionThatReturnsNoMember() {
        for (int position : new int[] {-1, 4}) {
            Trainer trainer = trainer(ONE_SPECIES, size(4).selection((scores, random) -> position));
            assertRejected(String.valueOf(position), () -> trainer.evolveTogether(scores(1, 2, 3, 4)));
        }
    }

    /** Both ways of scoring must fail before they call the scorer or draw from the random generator. */
    private static void assertFailsBeforeScoring(Trainer trainer, String named) {
        var calls = new AtomicInteger();
        List<Genome> genomes = trainer.genomes();
        int generation = trainer.generation();
        long[] randomState = trainer.neat().random().state();
        for (Executable evolve : List.<Executable>of(
                () -> trainer.evolve((genome, random) -> calls.incrementAndGet()),
                () -> trainer.evolveTogether((all, random) -> {
                    calls.incrementAndGet();
                    return new double[all.size()];
                }))) {
            var failure = assertThrows(IllegalStateException.class, evolve);
            assertTrue(failure.getMessage().contains("forgetExcept"), failure.getMessage());
            assertTrue(failure.getMessage().contains(named), failure.getMessage());
        }
        assertEquals(0, calls.get());
        assertSame(genomes, trainer.genomes());
        assertEquals(generation, trainer.generation());
        assertArrayEquals(randomState, trainer.neat().random().state());
    }

    @Test
    void doesNotScoreAGenerationWhoseGenomesTheNeatForgot() {
        Trainer trainer = trainer(LIVELY, size(10));
        trainer.neat().forgetExcept(List.of());
        assertFailsBeforeScoring(trainer, "genomes[0]");
    }

    @Test
    void doesNotScoreAGenerationAfterTheNeatForgotARepresentative() {
        // Every genome is a species of its own, and every child splits one of eleven connections.
        Settings splitting = Settings.builder(10, 1, BrainKind.withoutMemory())
                .mutateWeightsProbability(0)
                .addNodeProbability(1)
                .addConnectionProbability(0)
                .enableConnectionProbability(0)
                .compatibilityThreshold(1e-9)
                .build();
        Trainer trainer = trainer(splitting, size(4).mutationOnlyProbability(1));
        trainer.evolveTogether(scores(1, 1, 1, 1));
        // The last genome represents its species, but has no children.
        trainer.evolveTogether(scores(1, 1, 1, 0));
        trainer.neat().forgetExcept(trainer.genomes());
        assertFailsBeforeScoring(trainer, "representative of species");
    }

    @Test
    void rejectsMissingArguments() {
        assertRejected("neat", () -> Trainer.create(null, TrainerSettings.builder().build()));
        assertRejected("settings", () -> Trainer.create(Neat.create(LIVELY, 1), null));
    }
}
