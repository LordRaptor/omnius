package lu.unreal.omnius.examples.behaviour;

import java.io.PrintStream;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;
import java.util.stream.DoubleStream;
import java.util.stream.LongStream;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.SpeciationSettings;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;

/**
 * Measures how long two equally good strategies live side by side, with and without a {@link BehaviourDistance}, and
 * prints a table in Markdown.
 *
 * <p>A player sees five situations and answers each with a number from -1, "stand still", to 1, "move". What counts is how
 * far the mean of its answers is from 0, plus some luck. So always standing and always moving are equally good, and
 * anything between is worse.
 *
 * <p>Three numbers are the options: the first seed, 1 if not given, the number of runs, 10 if not given, and the weight of
 * the behaviour distance, 3 if not given.
 */
public final class TwoStrategies {
    /** Two sensors, between -1 and 1. */
    private static final double[][] SITUATIONS = {{0, 0}, {-0.5, 0.5}, {0.5, -0.5}, {0.5, 0.5}, {-0.5, -0.5}};
    /** How much luck there is in a score, which is between 0 and 1 without it. */
    private static final double LUCK = 0.1;
    /** A strategy is alive if at least this share of the generation plays it. */
    private static final double ALIVE = 0.1;

    private TwoStrategies() { }

    /** How species are treated, apart from the behaviour distance. */
    record Setup(String label, SpeciationSettings speciation, int speciesLimit, int populationLimit) {
        static final List<Setup> ALL = List.of(
                new Setup("fixed threshold, default limits", SpeciationSettings.fixed(), 15, 20),
                new Setup("fixed threshold, no limits", SpeciationSettings.fixed(), 0, 0),
                new Setup("4 species wanted, default limits", SpeciationSettings.towards(4), 15, 20),
                new Setup("4 species wanted, no limits", SpeciationSettings.towards(4), 0, 0),
                // These show which of the settings matter.
                new Setup("fixed threshold, only the limit for species", SpeciationSettings.fixed(), 15, 0),
                new Setup("fixed threshold, only the limit for the population", SpeciationSettings.fixed(), 0, 20),
                new Setup("8 species wanted, no limits", SpeciationSettings.towards(8), 0, 0));
    }

    /**
     * Trains all runs on one thread and prints the table.
     *
     * @param args the options
     */
    public static void main(String... args) {
        run(System.out, args.length > 0 ? Long.parseLong(args[0]) : 1, args.length > 1 ? Integer.parseInt(args[1]) : 10,
                args.length > 2 ? Double.parseDouble(args[2]) : 3, 200);
    }

    static void run(PrintStream out, long firstSeed, int runs, double weight, int generations) {
        var behaviour = BehaviourDistance.of(TwoStrategies::answers, weight);
        out.println("| Setup | Median without | Median with | Longer with | Shorter with | To the end without | To the end with |");
        out.println("|---|---|---|---|---|---|---|");
        for (Setup setup : Setup.ALL) {
            int[] without = lasted(setup, BehaviourDistance.none(), firstSeed, runs, generations);
            int[] with = lasted(setup, behaviour, firstSeed, runs, generations);
            int longer = 0;
            int shorter = 0;
            for (int i = 0; i < runs; i++) {
                longer += with[i] > without[i] ? 1 : 0;
                shorter += with[i] < without[i] ? 1 : 0;
            }
            out.printf(Locale.ROOT, "| %s | %.1f | %.1f | %d of %d | %d of %d | %d | %d |%n", setup.label, median(without),
                    median(with), longer, runs, shorter, runs, toTheEnd(without, generations), toTheEnd(with, generations));
        }
    }

    private static int[] lasted(Setup setup, BehaviourDistance behaviour, long firstSeed, int runs,
            int generations) {
        return LongStream.range(firstSeed, firstSeed + runs).mapToInt(seed -> lasted(setup, behaviour, seed, generations))
                .toArray();
    }

    /** {@return the number of the first generation in which a strategy is no longer alive, or the number of all} */
    private static int lasted(Setup setup, BehaviourDistance behaviour, long seed, int generations) {
        Settings settings = Settings.builder(2, 1, BrainKind.withoutMemory()).outputActivation(Activation.TANH).build();
        Trainer trainer = Trainer.create(Neat.create(settings, seed), TrainerSettings.builder().parallel(false)
                .speciesStagnationLimit(setup.speciesLimit).populationStagnationLimit(setup.populationLimit)
                .speciation(setup.speciation).behaviour(behaviour).build());
        for (int generation = 0; generation < generations; generation++) {
            if (!bothAlive(trainer.genomes())) {
                return generation;
            }
            trainer.evolve(TwoStrategies::score);
        }
        return generations;
    }

    private static boolean bothAlive(List<Genome> genomes) {
        double[] means = genomes.stream().mapToDouble(TwoStrategies::mean).toArray();
        double needed = ALIVE * means.length;
        return DoubleStream.of(means).filter(mean -> mean <= -0.5).count() >= needed
                && DoubleStream.of(means).filter(mean -> mean >= 0.5).count() >= needed;
    }

    static double score(Genome genome, RandomGenerator random) {
        return Math.abs(mean(genome)) + LUCK * random.nextGaussian();
    }

    private static double mean(Genome genome) {
        return DoubleStream.of(answers(genome)).average().orElseThrow();
    }

    /** What a genome answers in each situation. This is also its behaviour signature. */
    static double[] answers(Genome genome) {
        Brain brain = Brain.of(genome);
        return Arrays.stream(SITUATIONS).mapToDouble(situation -> brain.tick(situation)[0]).toArray();
    }

    private static double median(int[] values) {
        int[] sorted = Arrays.stream(values).sorted().toArray();
        return (sorted[(sorted.length - 1) / 2] + sorted[sorted.length / 2]) / 2.0;
    }

    private static long toTheEnd(int[] lasted, int generations) {
        return Arrays.stream(lasted).filter(value -> value == generations).count();
    }
}
