package lu.unreal.omnius.examples.survival;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * Runs the survival world, in a window or without one.
 *
 * <ul>
 * <li>{@code --headless}: don't open a window; run the ticks, print the numbers and stop
 * <li>{@code --ticks <number>}: how many ticks to run without a window, 10000 unless given; with a window, how many to
 * run before it opens, 0 unless given
 * <li>{@code --seed <number>}: start another world; 1 unless given
 * <li>{@code --load <file>}: continue a saved world instead of starting one
 * <li>{@code --save <file>}: save the world at the end, which is when the window is closed
 * </ul>
 */
public final class SurvivalMain {
    private static final int REPORTS = 10;

    private SurvivalMain() { }

    /**
     * Runs the world.
     *
     * @param args the options
     * @throws IOException if a file can't be read or written
     */
    public static void main(String... args) throws IOException {
        run(System.out, args);
    }

    static void run(PrintStream out, String... args) throws IOException {
        boolean headless = false;
        Long ticks = null;
        Long seed = null;
        Path load = null;
        Path save = null;
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (option.equals("--headless")) {
                headless = true;
                continue;
            }
            if (i + 1 == args.length) {
                throw new IllegalArgumentException("unknown or incomplete option: " + option);
            }
            String value = args[++i];
            switch (option) {
                case "--ticks" -> ticks = Long.valueOf(value);
                case "--seed" -> seed = Long.valueOf(value);
                case "--load" -> load = Path.of(value);
                case "--save" -> save = Path.of(value);
                default -> throw new IllegalArgumentException("unknown option: " + option);
            }
        }
        if (seed != null && load != null) {
            throw new IllegalArgumentException("--seed is for new worlds; a loaded one continues with its own");
        }

        if (save != null) {
            checkCanSave(save);
        }

        World world = load != null ? World.fromJson(Files.readString(load))
                : new World(WorldSettings.defaults(), seed == null ? 1 : seed);
        advance(world, ticks != null ? ticks : headless ? 10_000 : 0, out);
        if (headless) {
            save(world, save);
        } else {
            Path file = save;
            SurvivalWindow.open(world, () -> save(world, file));
        }
    }

    private static void advance(World world, long ticks, PrintStream out) {
        long interval = Math.max(1, ticks / REPORTS);
        for (long i = 1; i <= ticks; i++) {
            world.tick();
            if (i % interval == 0) {
                SurvivalStatistics now = world.statistics();
                out.printf("tick %7d: %4d creatures, %6d births, %6d deaths, %3d newcomers, generation %4d, "
                        + "%4.1f connections%n", now.tick(), now.population(), now.births(), now.deaths(),
                        now.newcomers(), now.deepestGeneration(), now.averageConnections());
            }
        }
    }

    /** Finds out now rather than after hours of running. */
    private static void checkCanSave(Path file) {
        try {
            if (Files.isDirectory(file)) {
                throw new IOException("it is a folder");
            }
            // Windows would refuse to replace it, but only at the end.
            if (Files.exists(file) && !Files.isWritable(file)) {
                throw new IOException("it is read-only");
            }
            Files.delete(temporaryFileFor(file));
        } catch (IOException e) {
            throw new IllegalArgumentException("--save can't write to " + file + ": " + e, e);
        }
    }

    /**
     * Writes to another file first and then gives it the right name. If anything goes wrong while writing, an older
     * file, which may be the only copy of the world, is still there.
     */
    private static void save(World world, Path file) {
        if (file == null) {
            return;
        }
        try {
            Path temporary = temporaryFileFor(file);
            try {
                Files.writeString(temporary, world.toJson(), StandardOpenOption.SYNC);
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("the world was not saved to " + file, e);
        }
    }

    /** Creates an empty file in the same folder, as only then it can be renamed in one step. */
    private static Path temporaryFileFor(Path file) throws IOException {
        return Files.createTempFile(file.toAbsolutePath().getParent(), file.getFileName().toString(), ".tmp");
    }
}
