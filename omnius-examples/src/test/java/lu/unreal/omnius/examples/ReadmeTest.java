package lu.unreal.omnius.examples;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;

/**
 * Compiles the Java examples of the README, without warnings, and runs those that don't open a window.
 *
 * <p>An example that starts with a comment with a file name is a whole program. The others are parts of one, which
 * {@link #complete} adds the rest to.
 */
class ReadmeTest {
    private static final Pattern EXAMPLE = Pattern.compile("```java\\R(?:// (\\w+)\\.java\\R)?(.*?)```", Pattern.DOTALL);

    @TempDir
    private Path folder;

    @TestFactory
    List<DynamicTest> examplesWork() throws IOException {
        // Gradle runs the tests in the folder of the module.
        String readme = Files.readString(Path.of("..", "README.md"));
        var tests = new ArrayList<DynamicTest>();
        for (MatchResult example : EXAMPLE.matcher(readme).results().toList()) {
            boolean whole = example.group(1) != null;
            String name = whole ? example.group(1) : "Example" + (tests.size() + 1);
            String code = whole ? example.group(2) : complete(name, example.group(2));
            tests.add(DynamicTest.dynamicTest(name, () -> {
                compile(name, code);
                if (!code.contains("GenomeWindow.open") && !code.contains("extends Application")) {
                    run(name);
                }
            }));
        }
        long expected = readme.lines().filter(line -> line.startsWith("```java")).count();
        assertTrue(expected > 0, "the README has no examples");
        assertEquals(expected, tests.size(), "some examples were not recognised");
        return tests;
    }

    /** Adds the imports and variables that the README takes for granted. */
    private static String complete(String name, String code) {
        return """
                import com.google.gson.*;
                import java.nio.file.*;
                import java.util.*;
                import lu.unreal.omnius.brain.*;
                import lu.unreal.omnius.genome.*;
                import lu.unreal.omnius.neat.*;
                import lu.unreal.omnius.ppo.*;
                import lu.unreal.omnius.species.*;
                import lu.unreal.omnius.training.*;
                import lu.unreal.omnius.viewer.*;

                class %s {
                    Neat neat = Neat.create(Settings.builder(2, 1, BrainKind.withMemory()).build(), 1);
                    List<Genome> living = List.of(neat.newGenome(), neat.newGenome());
                    Brain brain = Brain.of(living.get(0));
                    List<Brain> brains = List.of(brain);
                    Speciation speciation = Speciation.create(neat, SpeciationSettings.fixed());
                    Trainer trainer = Trainer.create(neat, TrainerSettings.builder().build());
                    Ppo ppo = Ppo.create(PpoSettings.builder(2, ActionSpace.choices(3, 2), 4).build(), 1);
                    double[] observation = {0.5, -0.5};

                    void main() throws Exception {
                        speciation.assign(living);
                %s
                    }
                }
                """.formatted(name, code);
    }

    private void compile(String name, String code) throws IOException {
        Path source = Files.writeString(folder.resolve(name + ".java"), code);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        var messages = new StringWriter();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, null)) {
            List<String> options = List.of("-Xlint:all", "-Werror", "-proc:none", "-d", folder.toString(),
                    "-cp", System.getProperty("java.class.path"));
            boolean compiled = compiler.getTask(messages, files, null, options, null,
                    files.getJavaFileObjects(source)).call();
            assertTrue(compiled, messages::toString);
        }
    }

    /** Runs a program on its own, so that the files it writes end up in the temporary folder. */
    private void run(String name) throws IOException, InterruptedException {
        Path output = folder.resolve(name + ".txt");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-cp", folder + File.pathSeparator + System.getProperty("java.class.path"), name)
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .redirectOutput(output.toFile())
                .start();
        try {
            assertTrue(process.waitFor(1, TimeUnit.MINUTES), () -> name + " didn't end within a minute");
            assertEquals(0, process.exitValue(), Files.readString(output));
        } finally {
            // Does nothing if it has ended.
            process.destroyForcibly().waitFor();
        }
    }
}
