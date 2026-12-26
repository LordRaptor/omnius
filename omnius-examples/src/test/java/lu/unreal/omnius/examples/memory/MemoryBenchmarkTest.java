package lu.unreal.omnius.examples.memory;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MemoryBenchmarkTest {
    @Test
    void printsOneRowPerLevelAndVariant() {
        List<String> lines = table("--runs", "2", "--generations", "2").lines().toList();

        assertEquals(2 + 8, lines.size());
        assertEquals("| Task | Brain | Solved | Median generations |", lines.get(0));
        assertEquals("|---|---|---|---|", lines.get(1));
        assertEquals("| recall, short | without memory | 0 of 2 | 2.0 |", lines.get(2));
        assertEquals("| recall, short | memory | 0 of 2 | 2.0 |", lines.get(3));
        assertEquals("| counting, long | memory | 0 of 2 | 2.0 |", lines.get(9));
    }

    @Test
    void theTableIsTheSameEveryTime() {
        // Runs that are solved, after different numbers of generations.
        String[] options = {"--level", "short-recall", "--variant", "memory", "--runs", "3"};

        assertEquals(table(options), table(options));
    }

    @Test
    void countsTheSolvedRunsAndTakesTheMedian() {
        // The seed decides how a run ends, so that the table is known.
        MemoryBenchmark.Training training = (level, variant, seed, mostGenerations) ->
                new MemoryRun(level, variant, seed, seed < 7, seed < 7 ? (int) seed : mostGenerations, 0);

        assertEquals("| recall, long | memory | 2 of 3 | 6.0 |",
                lastRow(training, "--level", "long-recall", "--variant", "memory", "--seed", "5", "--runs", "3"));
        // The mean of the middle two of 4, 5, 6 and 300.
        assertEquals("| recall, long | memory | 3 of 4 | 5.5 |",
                lastRow(training, "--level", "long-recall", "--variant", "memory", "--seed", "4", "--runs", "4"));
    }

    @Test
    void writesDecimalsWithAPoint() {
        Locale before = Locale.getDefault();
        Locale.setDefault(Locale.GERMANY);
        try {
            String text = table("--level", "short-recall", "--runs", "1", "--generations", "1");

            assertTrue(text.contains("| 0 of 1 | 1.0 |"), text);
        } finally {
            Locale.setDefault(before);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "--sead 1, --sead",
        "--runs 0, --runs",
        "--generations 0, --generations",
        "--runs many, many",
        "--level nonsense, nonsense",
        "--variant keep, keep",
        "--seed x, x",
        "--seed, --seed",
    })
    void rejectsBadOptions(String options, String named) {
        var text = new ByteArrayOutputStream();
        MemoryBenchmark.Training training = (level, variant, seed, mostGenerations) -> {
            throw new AssertionError("training started");
        };

        var problem = assertThrows(IllegalArgumentException.class,
                () -> MemoryBenchmark.run(stream(text), training, options.split(" ")));

        assertTrue(problem.getMessage().contains(named), problem::getMessage);
        assertEquals(0, text.size());
    }

    @Test
    void aFailingRunFailsTheProgram() throws InterruptedException {
        // With one thread, the failing run would wait for the one that never ends.
        assumeTrue(Runtime.getRuntime().availableProcessors() > 1);
        var text = new ByteArrayOutputStream();
        var failure = new IllegalStateException("broken");
        var started = new CountDownLatch(1);
        var interrupted = new CountDownLatch(1);
        MemoryBenchmark.Training training = (level, variant, seed, mostGenerations) -> {
            try {
                if (seed == 1) {
                    started.countDown();
                    Thread.sleep(Duration.ofMinutes(1));
                } else {
                    started.await();
                }
            } catch (InterruptedException e) {
                interrupted.countDown();
            }
            throw failure;
        };

        var problem = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> assertThrows(IllegalStateException.class, () -> MemoryBenchmark.run(stream(text), training,
                        "--level", "short-recall", "--variant", "memory", "--runs", "2")));

        assertAll(
                () -> assertSame(failure, problem.getCause()),
                () -> assertTrue(problem.getMessage().contains("seed 2"), problem::getMessage),
                () -> assertEquals(0, text.size()));
        assertTrue(interrupted.await(10, TimeUnit.SECONDS), "the pool was not shut down");
    }

    private static String table(String... options) {
        var text = new ByteArrayOutputStream();
        MemoryBenchmark.run(stream(text), options);
        return text.toString(StandardCharsets.UTF_8);
    }

    private static String lastRow(MemoryBenchmark.Training training, String... options) {
        var text = new ByteArrayOutputStream();
        MemoryBenchmark.run(stream(text), training, options);
        return text.toString(StandardCharsets.UTF_8).lines().toList().getLast();
    }

    private static PrintStream stream(ByteArrayOutputStream text) {
        return new PrintStream(text, true, StandardCharsets.UTF_8);
    }
}
