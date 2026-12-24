package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SurvivalMainTest {
    @TempDir
    private Path folder;

    @Test
    void savesAndContinues() throws IOException {
        Path half = folder.resolve("half.json");
        Path resumed = folder.resolve("resumed.json");
        Path whole = folder.resolve("whole.json");
        run("--headless", "--seed", "5", "--ticks", "150", "--save", half.toString());
        run("--headless", "--ticks", "150", "--load", half.toString(), "--save", resumed.toString());
        String output = run("--headless", "--seed", "5", "--ticks", "300", "--save", whole.toString());

        assertEquals(Files.readString(whole), Files.readString(resumed));
        assertTrue(output.contains("tick     300:"), output);
    }

    @Test
    void replacesAnOlderFileAndLeavesNothingElseBehind() throws IOException {
        Path file = folder.resolve("world.json");
        Files.writeString(file, "old");
        run("--headless", "--ticks", "10", "--save", file.toString());
        assertEquals(10, World.fromJson(Files.readString(file)).statistics().tick());
        try (Stream<Path> files = Files.list(folder)) {
            assertEquals(List.of(file), files.toList());
        }
    }

    @Test
    void noticesBeforeTheFirstTickThatItCannotSave() {
        var output = new ByteArrayOutputStream();
        for (Path file : List.of(folder.resolve("missing").resolve("world.json"), folder)) {
            var problem = assertThrows(IllegalArgumentException.class, () -> SurvivalMain.run(
                    new PrintStream(output, true, StandardCharsets.UTF_8),
                    "--headless", "--ticks", "10", "--save", file.toString()));
            assertTrue(problem.getMessage().contains(file.toString()), problem::getMessage);
        }
        assertEquals("", output.toString(StandardCharsets.UTF_8));
    }

    @Test
    void noticesBeforeTheFirstTickThatTheFileIsReadOnly() throws IOException {
        Path file = folder.resolve("world.json");
        Files.writeString(file, "old");
        assertTrue(file.toFile().setReadOnly());
        try {
            // An administrator on Linux can write to it anyway.
            assumeFalse(Files.isWritable(file));
            var output = new ByteArrayOutputStream();
            var problem = assertThrows(IllegalArgumentException.class, () -> SurvivalMain.run(
                    new PrintStream(output, true, StandardCharsets.UTF_8),
                    "--headless", "--ticks", "10", "--save", file.toString()));
            assertTrue(problem.getMessage().contains(file.toString()), problem::getMessage);
            assertEquals("", output.toString(StandardCharsets.UTF_8));
            assertEquals("old", Files.readString(file));
        } finally {
            // Otherwise Windows can't delete the folder.
            assertTrue(file.toFile().setWritable(true));
        }
    }

    @Test
    void rejectsOptionsThatMakeNoSense() {
        assertRejected("--tiks", "--tiks", "5");
        assertRejected("--ticks", "--ticks");
        assertRejected("--seed", "--seed", "1", "--load", "world.json");
    }

    private static void assertRejected(String option, String... args) {
        var problem = assertThrows(IllegalArgumentException.class, () -> run(args));
        assertTrue(problem.getMessage().contains(option), problem::getMessage);
    }

    private static String run(String... args) throws IOException {
        var text = new ByteArrayOutputStream();
        SurvivalMain.run(new PrintStream(text, true, StandardCharsets.UTF_8), args);
        return text.toString(StandardCharsets.UTF_8);
    }
}
