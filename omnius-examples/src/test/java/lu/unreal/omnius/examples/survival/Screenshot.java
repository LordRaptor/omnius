package lu.unreal.omnius.examples.survival;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Comparator;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Draws the window for the documentation into a file. Not a test: run it with {@code gradlew screenshots}. */
final class Screenshot {
    private static final int TICKS = 20_000;
    private static final int WIDTH = 1300;
    private static final int HEIGHT = 640;
    private static final double SCALE = 1.5;

    private Screenshot() { }

    public static void main(String[] args) throws Exception {
        World world = new World(WorldSettings.defaults(), 1);
        for (int i = 0; i < TICKS; i++) {
            world.tick();
        }
        // The largest brain, as there is most to see.
        Creature creature = world.creatures().stream()
                .max(Comparator.comparingInt(candidate -> candidate.genome().nodes().size())).orElseThrow();

        var image = new BufferedImage((int) (WIDTH * SCALE), (int) (HEIGHT * SCALE), BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(SurvivalWindow::useSystemLook);
        var window = new SurvivalWindow(world);
        window.follow(creature.id());
        SwingUtilities.invokeAndWait(() -> {
            window.content().setSize(WIDTH, HEIGHT);
            layOut(window.content());
            Graphics2D g = image.createGraphics();
            g.scale(SCALE, SCALE);
            window.content().printAll(g);
            g.dispose();
        });
        ImageIO.write(image, "png", new File(args[0]));
    }

    /** Swing only does this by itself for components in a window. */
    private static void layOut(Component component) {
        component.doLayout();
        if (component instanceof Container container) {
            for (Component child : container.getComponents()) {
                layOut(child);
            }
        }
    }
}
