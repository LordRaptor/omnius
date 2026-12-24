package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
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
