package lu.unreal.omnius.viewer.javafx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import lu.unreal.omnius.brain.Brain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses a view before JavaFX starts and after it ends, in a program of its own. */
class BeforeStartTest {
    @TempDir
    private Path folder;

    @Test
    void aViewWorksBeforeJavaFxStartsAndAfterItEnds() throws IOException, InterruptedException {
        Path output = folder.resolve("output.txt");
        Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Dglass.platform=headless", "-Dprism.order=sw", "--enable-native-access=ALL-UNNAMED",
                "-cp", System.getProperty("java.class.path"), Program.class.getName())
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertTrue(process.waitFor(1, TimeUnit.MINUTES), "the program doesn't end");
            assertEquals(0, process.exitValue(), Files.readString(output));
        } finally {
            process.destroyForcibly().waitFor();
        }
    }

    static final class Program {
        private Program() { }

        public static void main(String[] args) {
            Brain brain = Brain.of(Networks.single(1, true));
            var view = new GenomeView();
            brain.tick(2);
            view.showBrain(brain);
            view.setInputLabels(java.util.List.of("food"));
            FxThread.run(() -> {
                var image = new Scene(view, 400, 300).snapshot(null);
                var colour = image.getPixelReader()
                        .getColor((int) view.placement().x()[0], (int) view.placement().y()[0]);
                if (colour.getBlue() < colour.getRed() + 0.2) {
                    throw new IllegalStateException("the brain is not shown: " + colour);
                }
            });
            // Updates still have to get through after those that JavaFX couldn't take.
            brain.tick(-2);
            view.showBrain(brain);
            FxThread.run(() -> {
                var colour = view.getScene().snapshot(null).getPixelReader()
                        .getColor((int) view.placement().x()[0], (int) view.placement().y()[0]);
                if (colour.getRed() < colour.getBlue() + 0.2) {
                    throw new IllegalStateException("the brain is not updated: " + colour);
                }
            });
            Platform.exit();
            for (int i = 0; i < 1000; i++) {
                view.showBrain(brain);
            }
        }
    }
}
