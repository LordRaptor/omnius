package lu.unreal.omnius.examples.memory;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Measures how well evolved brains remember: trains every kind of brain on every task a number of times and prints a
 * table in Markdown with the number of solved runs and the median number of generations, where a run that isn't solved
 * counts with the most generations allowed. The runs train on all processors, and the same options always give the
 * same table.
 *
 * <p>Options: {@code --level <name>} and {@code --variant <name>} for only one task or kind of brain, such as
 * {@code short-recall} and {@code without-memory}, {@code --seed <first>} for other runs, {@code --runs <number>} and
 * {@code --generations <number>}, the most that a run trains.
 */
public final class MemoryBenchmark {
    private MemoryBenchmark() { }

    /**
     * Trains all runs and prints the table. The progress goes to the error output, so that the table can be
     * redirected.
     *
     * @param args the options
     */
    public static void main(String... args) {
        run(System.out, args);
    }

    static void run(PrintStream out, String... args) {
        run(out, MemoryRun::train, Runtime.getRuntime().availableProcessors(), args);
    }

    /** Does one run. */
    interface Training {
        MemoryRun train(Level level, Variant variant, long seed, int mostGenerations);
    }

    /** Trains on the given number of threads and prints the table. */
    static void run(PrintStream out, Training training, int threads, String... args) {
        Options options = Options.parse(args);
        List<MemoryRun> runs = trainAll(options, training, threads);

        out.println("| Task | Brain | Solved | Median generations |");
        out.println("|---|---|---|---|");
        for (Level level : options.levels()) {
            for (Variant variant : options.variants()) {
                List<MemoryRun> row = runs.stream()
                        .filter(run -> run.level() == level && run.variant() == variant)
                        .toList();
                out.printf(Locale.ROOT, "| %s | %s | %d of %d | %.1f |%n", level.label(), variant.label(),
                        row.stream().filter(MemoryRun::solved).count(), row.size(), medianGenerations(row));
            }
        }
    }

    /** Trains one run per thread. If a run fails, the others are given up. */
    private static List<MemoryRun> trainAll(Options options, Training training, int threads) {
        // Daemon threads, so that the runs that are still training don't keep a failed program alive.
        ExecutorService pool = Executors.newFixedThreadPool(threads,
                Thread.ofPlatform().daemon().factory());
        try {
            var finished = new ExecutorCompletionService<MemoryRun>(pool);
            int count = 0;
            for (Level level : options.levels()) {
                for (Variant variant : options.variants()) {
                    for (int i = 0; i < options.runs(); i++) {
                        long seed = options.firstSeed() + i;
                        finished.submit(() -> trainOne(training, level, variant, seed, options.mostGenerations()));
                        count++;
                    }
                }
            }
            var runs = new ArrayList<MemoryRun>(count);
            while (runs.size() < count) {
                // In the order in which they finish, so that a failure shows at once.
                Future<MemoryRun> next = finished.take();
                MemoryRun run = next.get();
                runs.add(run);
                System.err.printf("run %d of %d: %s, %s, seed %d: %s after %d generations%n", runs.size(), count,
                        run.level().label(), run.variant().label(), run.seed(),
                        run.solved() ? "solved" : "not solved", run.generations());
            }
            return runs;
        } catch (ExecutionException e) {
            throw (IllegalStateException) e.getCause();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while training", e);
        } finally {
            pool.shutdownNow();
        }
    }

    /** Does one run, and says which one it was if it fails. */
    private static MemoryRun trainOne(Training training, Level level, Variant variant, long seed,
            int mostGenerations) {
        try {
            return training.train(level, variant, seed, mostGenerations);
        } catch (Throwable e) {
            throw new IllegalStateException(
                    "the run of " + level.label() + ", " + variant.label() + ", seed " + seed + " failed", e);
        }
    }

    /** The median of an even number of runs is the mean of the middle two. */
    private static double medianGenerations(List<MemoryRun> runs) {
        int[] sorted = runs.stream().mapToInt(MemoryRun::generations).sorted().toArray();
        return (sorted[(sorted.length - 1) / 2] + sorted[sorted.length / 2]) / 2.0;
    }

    private record Options(List<Level> levels, List<Variant> variants, long firstSeed, int runs,
            int mostGenerations) {
        static Options parse(String[] args) {
            List<Level> levels = List.of(Level.values());
            List<Variant> variants = List.of(Variant.values());
            long firstSeed = 1;
            int runs = 10;
            int mostGenerations = 300;
            for (int i = 0; i < args.length; i += 2) {
                String option = args[i];
                if (!List.of("--level", "--variant", "--seed", "--runs", "--generations").contains(option)
                        || i + 1 == args.length) {
                    throw new IllegalArgumentException("unknown or incomplete option: " + option
                            + " (there are --level <name>, --variant <name>, --seed <first>, --runs <number>"
                            + " and --generations <number>)");
                }
                String value = args[i + 1];
                switch (option) {
                    case "--level" -> levels = List.of(named(Level.values(), option, value));
                    case "--variant" -> variants = List.of(named(Variant.values(), option, value));
                    case "--seed" -> firstSeed = number(option, value);
                    case "--runs" -> runs = count(option, value);
                    default -> mostGenerations = count(option, value);
                }
            }
            return new Options(levels, variants, firstSeed, runs, mostGenerations);
        }

        /** The constant with this name, written in lower case with hyphens, such as {@code short-recall}. */
        private static <E extends Enum<E>> E named(E[] constants, String option, String value) {
            var names = new ArrayList<String>();
            for (E constant : constants) {
                String name = constant.name().toLowerCase(Locale.ROOT).replace('_', '-');
                if (name.equals(value)) {
                    return constant;
                }
                names.add(name);
            }
            throw new IllegalArgumentException(
                    "unknown value of " + option + ": " + value + " (there are " + String.join(", ", names) + ")");
        }

        private static long number(String option, String value) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(option + " needs a whole number, not " + value, e);
            }
        }

        private static int count(String option, String value) {
            long number = number(option, value);
            if (number < 1 || number > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(
                        option + " must be from 1 to " + Integer.MAX_VALUE + ", not " + value);
            }
            return (int) number;
        }
    }
}
