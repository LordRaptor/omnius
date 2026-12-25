package lu.unreal.omnius.viewer.javafx;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.transform.Scale;
import javax.imageio.ImageIO;
import lu.unreal.omnius.brain.Brain;

/** Draws the picture for the documentation. Not a test: run it with {@code gradlew screenshots}. */
final class Screenshot {
    private Screenshot() { }

    public static void main(String[] args) throws IOException {
        // The same creature as in the picture of the Swing viewer.
        Brain brain = Brain.of(Networks.evolved(4, 3, 28, 1));
        for (int i = 0; i < 12; i++) {
            brain.tick(0.9, 0.1, 0.6 - 0.02 * i, i % 4 == 0 ? 1 : 0);
        }
        var view = new GenomeView();
        view.setInputLabels(List.of("food left", "food right", "energy", "touch"));
        view.setOutputLabels(List.of("turn", "move", "eat"));
        view.showBrain(brain);
        BufferedImage picture = FxThread.call(() -> {
            new Scene(view, 760, 480).snapshot(null);
            var sharper = new SnapshotParameters();
            sharper.setTransform(new Scale(1.5, 1.5));
            WritableImage image = view.snapshot(sharper, null);
            int width = (int) image.getWidth();
            int height = (int) image.getHeight();
            int[] pixels = new int[width * height];
            image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
            var copy = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            copy.setRGB(0, 0, width, height, pixels, 0, width);
            return copy;
        });
        ImageIO.write(picture, "png", Path.of(args[0]).toFile());
        Platform.exit();
    }
}
