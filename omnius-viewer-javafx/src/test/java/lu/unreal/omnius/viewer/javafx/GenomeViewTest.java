package lu.unreal.omnius.viewer.javafx;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.event.EventType;
import javafx.geometry.Insets;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Stage;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;
import org.junit.jupiter.api.Test;

class GenomeViewTest {
    private static final int WIDTH = 400;
    private static final int HEIGHT = 300;

    private final GenomeView view = new GenomeView();
    private final Pane parent = new Pane(view);
    private final Scene scene = FxThread.call(() -> new Scene(parent, 1000, 800, Color.LIME));

    private int[] draw() {
        return draw(WIDTH, HEIGHT);
    }

    /** Draws the part of the scene that the view should fill. */
    private int[] draw(int width, int height) {
        return FxThread.call(() -> {
            view.setPrefSize(width, height);
            WritableImage image = scene.snapshot(null);
            int[] pixels = new int[width * height];
            image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
            return pixels;
        });
    }

    private static long count(int[] pixels, IntPredicate colour) {
        return Arrays.stream(pixels).filter(colour).count();
    }

    private static boolean isBlue(int rgb) {
        return (rgb & 0xFF) > (rgb >> 16 & 0xFF) + 60;
    }

    private static boolean isOrange(int rgb) {
        return (rgb >> 16 & 0xFF) > (rgb & 0xFF) + 60;
    }

    private void show(double weight, boolean enabled) {
        view.showGenome(Networks.single(weight, enabled));
    }

    @Test
    void isEmptyWithoutAGenome() {
        int[] pixels = draw();
        assertEquals(1, Arrays.stream(pixels).distinct().count());
        assertEquals(0xFFFAFAF8, pixels[0]);
    }

    @Test
    void colourShowsTheSign() {
        show(2, true);
        int[] positive = draw();
        show(-2, true);
        int[] negative = draw();
        assertTrue(count(positive, GenomeViewTest::isBlue) > 100);
        assertEquals(0, count(positive, GenomeViewTest::isOrange));
        assertTrue(count(negative, GenomeViewTest::isOrange) > 100);
        assertEquals(0, count(negative, GenomeViewTest::isBlue));
    }

    @Test
    void disabledConnectionsAreDashedAndCanBeHidden() {
        show(0.2, true);
        long line = count(draw(), GenomeViewTest::isBlue);
        show(0.2, false);
        long dashes = count(draw(), GenomeViewTest::isBlue);
        assertTrue(dashes > 0 && dashes < 0.8 * line, dashes + " of " + line);
        view.setShowDisabled(false);
        assertEquals(0, count(draw(), GenomeViewTest::isBlue));
    }

    @Test
    void unusedInputsCanBeHidden() {
        view.setShowUnusedInputs(false);
        show(1, false);
        draw();
        assertFalse(Double.isNaN(view.placement().x()[0]), "a visible disabled connection counts");
        view.setShowDisabled(false);
        draw();
        assertTrue(Double.isNaN(view.placement().x()[0]));
        view.setShowUnusedInputs(true);
        draw();
        assertFalse(Double.isNaN(view.placement().x()[0]));
    }

    private int nodeColour(int node) {
        int[] pixels = draw();
        Placement placement = view.placement();
        return pixels[(int) placement.y()[node] * WIDTH + (int) placement.x()[node]];
    }

    @Test
    void nodesShowTheValuesOfABrain() {
        Brain brain = Brain.of(Networks.single(1, true));
        view.showGenome(brain.genome());
        int none = nodeColour(0);
        brain.tick(2);
        view.showBrain(brain);
        assertTrue(isBlue(nodeColour(0)));
        brain.tick(-2);
        assertTrue(isBlue(nodeColour(0)), "the values are a copy");
        view.showBrain(brain);
        assertTrue(isOrange(nodeColour(0)));
        view.showGenome(brain.genome());
        assertEquals(none, nodeColour(0));
    }

    @Test
    void labelsAreDrawn() {
        show(1, true);
        int[] plain = draw();
        view.setInputLabels(List.of("food"));
        int[] inputs = draw();
        assertFalse(Arrays.equals(plain, inputs));
        view.setOutputLabels(List.of("a label that is much too long for the space there is beside a network"));
        int[] both = draw();
        assertFalse(Arrays.equals(inputs, both));
        FxThread.run(() -> view.setFont(Font.font(20)));
        assertFalse(Arrays.equals(both, draw()));
    }

    @Test
    void labelsMustFitTheGenome() {
        show(1, true);
        assertThrows(IllegalArgumentException.class, () -> view.setInputLabels(List.of("a", "b")));
        assertThrows(IllegalArgumentException.class, () -> view.setOutputLabels(null));
        assertThrows(IllegalArgumentException.class, () -> view.showGenome(null));
        assertThrows(IllegalArgumentException.class, () -> view.showBrain(null));
    }

    private void moveMouse(EventType<MouseEvent> type, double x, double y) {
        FxThread.run(() -> Event.fireEvent(view, new MouseEvent(type, x, y, x, y, MouseButton.NONE, 0,
                false, false, false, false, false, false, false, false, false, false, null)));
    }

    @Test
    void pointingDescribesANode() {
        Brain brain = Brain.of(Networks.single(1, true));
        view.showBrain(brain);
        // Pointing must also work beside the padding.
        FxThread.run(() -> view.setPadding(new Insets(20, 0, 0, 50)));
        int[] plain = draw();
        moveMouse(MouseEvent.MOUSE_MOVED, 50 + view.placement().x()[0], 20 + view.placement().y()[0]);
        int[] pointed = draw();
        assertFalse(Arrays.equals(plain, pointed));
        brain.tick(0);
        brain.tick(0.001);
        view.showBrain(brain);
        assertFalse(Arrays.equals(pointed, draw()), "the text follows the value");
        moveMouse(MouseEvent.MOUSE_EXITED, -1, -1);
        view.showBrain(Brain.of(brain.genome()));
        assertArrayEquals(plain, draw());
    }

    @Test
    void followsItsSize() {
        show(1, true);
        for (int[] size : new int[][] {{400, 300}, {900, 700}, {200, 100}}) {
            int[] pixels = draw(size[0], size[1]);
            assertEquals(0, count(pixels, rgb -> rgb == 0xFF00FF00), "the view fills its space");
            double[] x = view.placement().x();
            assertTrue(x[2] > 0.6 * size[0] && x[2] < size[0], "output at " + x[2] + " of " + size[0]);
        }
    }

    @Test
    void hasASensibleSizeOfItsOwn() {
        FxThread.run(() -> {
            assertEquals(640, view.prefWidth(-1));
            assertEquals(480, view.prefHeight(-1));
            assertEquals(0, view.minWidth(-1));
            assertEquals(0, view.minHeight(-1));
            assertTrue(view.maxWidth(-1) > 100_000 && view.maxHeight(-1) > 100_000);
        });
    }

    @Test
    void respectsPadding() {
        show(1, true);
        FxThread.run(() -> view.setPadding(new Insets(0, 0, 0, 100)));
        int[] pixels = draw();
        assertTrue(IntStream.range(0, pixels.length).filter(i -> i % WIDTH < 100).allMatch(i -> pixels[i] == 0xFF00FF00));
        assertTrue(IntStream.range(0, pixels.length).filter(i -> i % WIDTH >= 100).noneMatch(i -> pixels[i] == 0xFF00FF00));
    }

    @Test
    void linesStandOutFromADarkBackground() {
        FxThread.run(() -> {
            view.setBackgroundColor(Color.web("#202428"));
            view.setForegroundColor(Color.web("#E8EAED"));
        });
        show(1, true);
        int[] pixels = draw();
        assertEquals(0xFF202428, pixels[0]);
        int brightest = Arrays.stream(pixels).filter(GenomeViewTest::isBlue).map(rgb -> rgb & 0xFF).max().orElse(0);
        assertTrue(brightest > 150, "blue " + brightest);
        assertTrue(count(pixels, rgb -> rgb == 0xFFE8EAED) > 0, "the edges of the nodes");
    }

    @Test
    void nullMeansTheDefault() {
        show(1, true);
        int[] before = draw();
        FxThread.run(() -> {
            view.setBackgroundColor(null);
            view.setForegroundColor(null);
            view.setFont(null);
        });
        assertArrayEquals(before, draw());
    }

    @Test
    void clearingLeavesNothing() {
        show(1, true);
        int[] before = draw();
        view.clear();
        assertEquals(1, Arrays.stream(draw()).distinct().count());
        show(1, true);
        assertArrayEquals(before, draw());
    }

    @Test
    void tinySizesCanBeDrawn() {
        Brain brain = Brain.of(Networks.evolved(4, 3, 40, 1));
        view.showBrain(brain);
        int[] before = draw();
        for (double[] size : new double[][] {{0, 0}, {0, 100}, {100, 0}, {0.3, 0.3}, {1, 1}, {7, 3}, {30, 500}}) {
            FxThread.run(() -> {
                view.setPrefSize(size[0], size[1]);
                scene.snapshot(null);
            });
        }
        assertArrayEquals(before, draw());
    }

    // Threads and frames

    @Test
    void theLatestValuesAreShownAfterAFloodOfUpdates() {
        Brain brain = Brain.of(Networks.single(1, true));
        var release = new CountDownLatch(1);
        Platform.runLater(() -> FxThread.await(release));
        for (int i = 0; i < 100_000; i++) {
            brain.tick(i < 99_999 ? 1 : -1);
            view.showBrain(brain);
        }
        release.countDown();
        assertTrue(isOrange(nodeColour(0)));
    }

    @Test
    void updatesDoNotLayOutTheParentAgain() {
        Brain brain = Brain.of(Networks.single(1, true));
        brain.tick(1);
        view.showBrain(brain);
        var layouts = new AtomicInteger();
        var root = new Pane() {
            @Override
            protected void layoutChildren() {
                layouts.incrementAndGet();
                super.layoutChildren();
            }
        };
        Stage stage = FxThread.call(() -> {
            parent.getChildren().clear();
            root.getChildren().add(view);
            var window = new Stage();
            window.setScene(new Scene(root, WIDTH, HEIGHT));
            window.show();
            return window;
        });
        try {
            FxThread.waitForFrames();
            int before = layouts.get();
            assertTrue(before > 0);
            brain.tick(-1);
            view.showBrain(brain);
            FxThread.waitForFrames();
            assertEquals(before, layouts.get());
            int colour = FxThread.call(() -> root.getScene().snapshot(null).getPixelReader()
                    .getArgb((int) view.placement().x()[0], (int) view.placement().y()[0]));
            assertTrue(isOrange(colour), "the new values are drawn");
        } finally {
            FxThread.run(stage::hide);
        }
    }

    @Test
    void aFastSimulationLeavesTheJavaFxThreadFree() throws InterruptedException {
        Brain brain = Brain.of(Networks.single(1, true));
        view.showBrain(brain);
        Stage stage = FxThread.call(() -> {
            var window = new Stage();
            window.setScene(scene);
            window.show();
            return window;
        });
        var done = new AtomicBoolean();
        Thread simulation = Thread.ofPlatform().start(() -> {
            while (!done.get()) {
                brain.tick(1);
                view.showBrain(brain);
            }
        });
        try {
            FxThread.waitForFrames();
            long id = FxThread.call(() -> Thread.currentThread().threadId());
            var threads = ManagementFactory.getThreadMXBean();
            long start = System.nanoTime();
            long before = threads.getThreadCpuTime(id);
            Thread.sleep(1500);
            double busy = (double) (threads.getThreadCpuTime(id) - before) / (System.nanoTime() - start);
            assertTrue(busy < 0.3, "busy for " + busy + " of the time");
        } finally {
            done.set(true);
            simulation.join();
            FxThread.run(stage::hide);
        }
    }

    @Test
    void updatesWhileOutsideOfAWindowAreShownLater() {
        Brain brain = Brain.of(Networks.single(1, true));
        brain.tick(1);
        view.showBrain(brain);
        draw();
        FxThread.run(() -> parent.getChildren().clear());
        for (int i = 0; i < 10; i++) {
            brain.tick(-1);
            view.showBrain(brain);
            FxThread.run(() -> scene.snapshot(null));
        }
        FxThread.run(() -> parent.getChildren().add(view));
        assertTrue(isOrange(nodeColour(0)));
    }

    private static long usedMemory() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    @Test
    void aViewThatNobodySeesNeedsLittleMemory() {
        Brain brain = Brain.of(Networks.evolved(4, 3, 60, 1));
        view.showBrain(brain);
        draw();
        FxThread.run(() -> new Group(view));
        long before = usedMemory();
        // JavaFX keeps what is drawn on a canvas until it is on the screen.
        FxThread.run(() -> {
            for (int i = 0; i < 20_000; i++) {
                view.showBrain(brain);
                view.layout();
            }
        });
        long more = usedMemory() - before;
        assertTrue(more < 20_000_000, more + " bytes");
    }

    @Test
    void otherThreadsCanChangeEverythingWhileOneDraws() throws InterruptedException {
        List<Genome> genomes = List.of(Networks.evolved(3, 2, 20, 2), Networks.evolved(3, 2, 30, 3));
        Brain[] brains = genomes.stream().map(Brain::of).toArray(Brain[]::new);
        var failure = new AtomicReference<Throwable>();
        var done = new AtomicBoolean();
        List<IntConsumer> changes = List.of(
                i -> {
                    brains[i % 2].tick(1, i % 7, -1);
                    view.showBrain(brains[i % 2]);
                },
                i -> view.showGenome(genomes.get(i % 2)),
                i -> view.clear(),
                i -> {
                    view.setInputLabels(i % 3 == 0 ? List.of() : List.of("a" + i, "b", "c"));
                    view.setOutputLabels(i % 3 == 1 ? List.of() : List.of("d", "e" + i));
                    view.setShowDisabled(i % 2 == 0);
                    view.setShowUnusedInputs(i % 3 == 0);
                });
        List<Thread> threads = changes.stream().map(change -> Thread.ofPlatform().start(() -> {
            try {
                for (int i = 0; !done.get() || i < 1000; i++) {
                    change.accept(i);
                }
            } catch (Throwable e) {
                failure.set(e);
            }
        })).toList();
        try {
            for (int i = 0; i < 50; i++) {
                draw();
            }
        } finally {
            done.set(true);
            for (Thread thread : threads) {
                thread.join();
            }
        }
        assertNull(failure.get());
    }
}
