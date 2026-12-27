package lu.unreal.omnius.viewer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.viewer.internal.GenomeLayout;
import lu.unreal.omnius.viewer.internal.GenomeLayoutTest;
import org.junit.jupiter.api.Test;

class GenomeViewTest {
    private static final int WIDTH = 400;
    private static final int HEIGHT = 300;

    private final GenomeView view = new GenomeView();

    private int[] draw() {
        return draw(WIDTH, HEIGHT, 1);
    }

    private int[] draw(int width, int height, double scale) {
        view.setSize(width, height);
        var image = new BufferedImage((int) Math.max(1, width * scale), (int) Math.max(1, height * scale),
                BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        view.paint(g);
        g.dispose();
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static long count(int[] pixels, IntPredicate colour) {
        return Arrays.stream(pixels).filter(colour).count();
    }

    private static boolean isBlue(int rgb) {
        var color = new Color(rgb);
        return color.getBlue() > color.getRed() + 60;
    }

    private static boolean isOrange(int rgb) {
        var color = new Color(rgb);
        return color.getRed() > color.getBlue() + 60;
    }

    /** One input connected to one output. */
    private static Genome single(double weight, boolean enabled) {
        Genome template = Networks.of(1, 1, 0);
        return Genome.of(template.brainKind(), template.nodes(),
                List.of(new ConnectionGene(0, 0, 2, weight, enabled)));
    }

    @Test
    void isEmptyWithoutAGenome() {
        assertEquals(1, Arrays.stream(draw()).distinct().count());
    }

    @Test
    void colourShowsTheSign() {
        view.showGenome(single(2, true));
        int[] positive = draw();
        view.showGenome(single(-2, true));
        int[] negative = draw();
        assertTrue(count(positive, GenomeViewTest::isBlue) > 100);
        assertEquals(0, count(positive, GenomeViewTest::isOrange));
        assertTrue(count(negative, GenomeViewTest::isOrange) > 100);
        assertEquals(0, count(negative, GenomeViewTest::isBlue));
    }

    @Test
    void strongerConnectionsAreThicker() {
        view.showGenome(single(0.2, true));
        long weak = count(draw(), GenomeViewTest::isBlue);
        view.showGenome(single(5, true));
        assertTrue(count(draw(), GenomeViewTest::isBlue) > 2 * weak);
    }

    @Test
    void disabledConnectionsAreDashedAndCanBeHidden() {
        view.showGenome(single(0.2, true));
        long line = count(draw(), GenomeViewTest::isBlue);
        view.showGenome(single(0.2, false));
        long dashes = count(draw(), GenomeViewTest::isBlue);
        assertTrue(dashes > 0 && dashes < 0.8 * line, dashes + " of " + line);
        view.setShowDisabled(false);
        assertEquals(0, count(draw(), GenomeViewTest::isBlue));
        view.setShowDisabled(true);
        assertEquals(dashes, count(draw(), GenomeViewTest::isBlue));
    }

    /** Four inputs, of which the second is connected, the third has a disabled connection and the others have none. */
    private static Genome partlyUsed() {
        Genome template = Networks.of(4, 1, 0);
        return Genome.of(template.brainKind(), template.nodes(), List.of(
                new ConnectionGene(0, 1, 5, 1, true), new ConnectionGene(1, 2, 5, 1, false)));
    }

    /** {@return the positions of the nodes that are drawn} */
    private List<Integer> drawnNodes() {
        draw();
        return IntStream.range(0, view.placement().x().length)
                .filter(node -> !Double.isNaN(view.placement().x()[node])).boxed().toList();
    }

    @Test
    void unusedInputsCanBeHidden() {
        view.showGenome(partlyUsed());
        assertEquals(List.of(0, 1, 2, 3, 4, 5), drawnNodes());
        int[] all = draw();
        view.setShowUnusedInputs(false);
        assertEquals(List.of(1, 2, 4, 5), drawnNodes());
        view.setShowDisabled(false);
        assertEquals(List.of(1, 4, 5), drawnNodes());
        view.setShowDisabled(true);
        assertEquals(List.of(1, 2, 4, 5), drawnNodes());
        view.setShowUnusedInputs(true);
        assertArrayEquals(all, draw());
    }

    @Test
    void withoutUnusedInputsThePictureIsThatOfASmallerNetwork() {
        view.setShowDisabled(false);
        view.setShowUnusedInputs(false);
        view.showGenome(partlyUsed());
        // The long label belongs to a hidden input, so it takes no space.
        view.setInputLabels(List.of("a very long label", "used", "c", "d"));
        int[] pixels = draw();
        var small = new GenomeViewTest();
        small.view.showGenome(single(1, true));
        small.view.setInputLabels(List.of("used"));
        assertArrayEquals(small.draw(), pixels);
    }

    @Test
    void aGenomeWithoutConnectionsKeepsBiasAndOutputs() {
        view.setShowUnusedInputs(false);
        view.showGenome(Networks.of(3, 2, 0));
        assertEquals(List.of(3, 4, 5), drawnNodes());
    }

    @Test
    void nodesStayInPlaceWhileABrainRuns() {
        Brain brain = Brain.of(partlyUsed());
        view.setShowUnusedInputs(false);
        view.showBrain(brain);
        draw();
        double[] before = view.placement().y().clone();
        brain.tick(1, -1, 2, 3);
        view.showBrain(brain);
        draw();
        assertArrayEquals(before, view.placement().y());
    }

    @Test
    void anArrowheadPointsTowardsTheTarget() {
        for (double weight : new double[] {0.05, 1, 5, -5}) {
            view.showGenome(single(weight, true));
            assertArrowhead("weight " + weight);
            view.showGenome(single(weight, false));
            assertArrowhead("disabled, weight " + weight);
        }
        // Forwards to and from a hidden node, sideways between outputs, back to the hidden node, and to itself.
        for (int[] ends : new int[][] {{0, 4}, {4, 2}, {2, 3}, {3, 2}, {2, 4}, {3, 4}, {4, 4}, {2, 2}}) {
            view.showGenome(Networks.of(1, 2, 1, ends));
            assertArrowhead(Arrays.toString(ends));
        }
    }

    /** Checks that the only line is wider in its middle, and that most of the extra width is on the source's side. */
    private void assertArrowhead(String message) {
        int[] pixels = draw();
        List<double[]> points = GenomeLayoutTest.points(view.placement().lines().getFirst());
        // The points are closer to each other in bends, so look for half the length.
        double[] lengths = new double[points.size()];
        for (int i = 1; i < lengths.length; i++) {
            lengths[i] = lengths[i - 1]
                    + Math.hypot(points.get(i)[0] - points.get(i - 1)[0], points.get(i)[1] - points.get(i - 1)[1]);
        }
        int half = 0;
        while (lengths[half] < lengths[lengths.length - 1] / 2) {
            half++;
        }
        double[] middle = points.get(half);
        double[] before = points.get(half - 2);
        double[] after = points.get(half + 2);
        double length = Math.hypot(after[0] - before[0], after[1] - before[1]);
        double dx = (after[0] - before[0]) / length;
        double dy = (after[1] - before[1]) / length;
        int sourceSide = 0;
        int targetSide = 0;
        for (int i = 0; i < pixels.length; i++) {
            double x = i % WIDTH + 0.5 - middle[0];
            double y = i / WIDTH + 0.5 - middle[1];
            double forward = x * dx + y * dy;
            double aside = Math.abs(x * dy - y * dx);
            if (Math.abs(forward) < 7 && aside > 2.2 && aside < 8 && (isBlue(pixels[i]) || isOrange(pixels[i]))) {
                if (forward < 0) {
                    sourceSide++;
                } else {
                    targetSide++;
                }
            }
        }
        assertTrue(sourceSide > targetSide, message + ": " + sourceSide + " and " + targetSide);
    }

    @Test
    void unusualGenomesAndSizesCanBeDrawn() {
        List<Genome> genomes = List.of(
                Networks.of(1, 1, 0),
                Networks.of(2, 2, 3),
                Networks.of(1, 2, 2, new int[] {4, 4}, new int[] {5, 5}, new int[] {2, 2}),
                Networks.of(1, 2, 2, new int[] {4, 5}, new int[] {5, 4}, new int[] {2, 3}, new int[] {3, 2}),
                Networks.evolved(BrainKind.withMemory(), 20, 10, 270, 1));
        int[][] sizes = {{0, 0}, {0, 100}, {100, 0}, {1, 1}, {7, 3}, {30, 500}, {500, 30}, {800, 600}};
        for (Genome genome : genomes) {
            view.showGenome(genome);
            for (int[] size : sizes) {
                draw(size[0], size[1], 1);
            }
        }
        assertTrue(count(draw(800, 600, 1), GenomeViewTest::isBlue) > 0);
    }

    @Test
    void highResolutionsShowTheSamePicture() {
        view.showGenome(Networks.evolved(BrainKind.withMemory(), 3, 2, 5, 2));
        double normal = count(draw(), GenomeViewTest::isBlue);
        for (double scale : new double[] {1.25, 1.5, 2}) {
            double scaled = count(draw(WIDTH, HEIGHT, scale), GenomeViewTest::isBlue);
            assertEquals(1, scaled / (normal * scale * scale), 0.15, "scale " + scale);
        }
    }

    @Test
    void anotherResolutionMeasuresTheLabelsAgain() {
        double[] scales = {1, 1.25, 1.5, 2, 1};
        for (int i = 0; i < scales.length; i++) {
            var fresh = new GenomeViewTest();
            for (GenomeView each : List.of(view, fresh.view)) {
                each.showGenome(Networks.of(2, 1, 0));
                each.setInputLabels(List.of("food left", "food right"));
                each.setOutputLabels(List.of("move"));
            }
            assertArrayEquals(fresh.draw(WIDTH, HEIGHT, scales[i]), draw(WIDTH, HEIGHT, scales[i]),
                    "scale " + scales[i]);
        }
    }

    @Test
    void hugeViewsNeedLittleMemory() {
        view.showGenome(single(5, true));
        var threads = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int size : new int[] {12_000, 50_000}) {
            view.setSize(size, size);
            var image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            // Around the middle of the only line, which leads from a quarter of the height to the half.
            g.translate(-(size / 2 - 150), -(size * 3 / 8 - 100));
            long before = threads.getCurrentThreadAllocatedBytes();
            view.paint(g);
            long allocated = threads.getCurrentThreadAllocatedBytes() - before;
            g.dispose();
            assertTrue(allocated < 100_000_000, size + " pixels wide: " + allocated + " bytes");
            int[] pixels = image.getRGB(0, 0, 300, 200, null, 0, 300);
            assertTrue(count(pixels, GenomeViewTest::isBlue) > 300, size + " pixels wide");
        }
    }

    @Test
    void linesStandOutFromADarkBackground() {
        view.setBackground(new Color(0x202428));
        view.showGenome(single(1, true));
        int brightest = Arrays.stream(draw()).filter(GenomeViewTest::isBlue).map(rgb -> rgb & 0xFF).max().orElse(0);
        assertTrue(brightest > 150, "blue " + brightest);
    }

    @Test
    void theTextBoxFollowsTheColoursOfTheView() {
        view.setBackground(new Color(0x202428));
        view.setForeground(new Color(0xE8EAED));
        view.showGenome(Networks.of(1, 1, 0));
        draw();
        int x = (int) view.placement().x()[0];
        int y = (int) view.placement().y()[0];
        moveMouse(MouseEvent.MOUSE_MOVED, x, y);
        int[] pixels = draw();
        // Between the border of the box and its text.
        int inside = pixels[y * WIDTH + (int) (x + view.placement().radius() + 8 + 4)];
        assertEquals(view.getBackground(), new Color(inside));
    }

    @Test
    void onlyAnotherGenomeChangesTheLayout() {
        Genome genome = Networks.evolved(BrainKind.withMemory(), 3, 2, 5, 2);
        view.showGenome(genome);
        draw();
        GenomeLayout layout = view.genomeLayout();
        view.showGenome(Genome.fromJson(genome.toJson()));
        view.setInputLabels(List.of("a", "b", "c"));
        view.setShowDisabled(false);
        draw(500, 200, 1);
        assertSame(layout, view.genomeLayout());
        view.showGenome(Networks.evolved(BrainKind.withMemory(), 3, 2, 5, 3));
        draw();
        assertNotSame(layout, view.genomeLayout());
    }

    @Test
    void labelsAreDrawn() {
        view.showGenome(Networks.of(2, 1, 0));
        int[] plain = draw();
        view.setInputLabels(List.of("left", "right"));
        int[] inputs = draw();
        assertFalse(Arrays.equals(plain, inputs));
        view.setOutputLabels(List.of("a label that is much too long for the space there is beside a network"));
        assertFalse(Arrays.equals(inputs, draw()));
    }

    @Test
    void labelsMustFitTheGenome() {
        view.showGenome(Networks.of(2, 1, 0));
        var inputs = assertThrows(IllegalArgumentException.class, () -> view.setInputLabels(List.of("a", "b", "c")));
        assertTrue(inputs.getMessage().contains("2 inputs") && inputs.getMessage().contains("[a, b, c]"));
        assertThrows(IllegalArgumentException.class, () -> view.setOutputLabels(List.of("a", "b")));
        assertThrows(IllegalArgumentException.class, () -> view.setInputLabels(null));
        assertThrows(IllegalArgumentException.class, () -> view.setOutputLabels(Arrays.asList((String) null)));
    }

    @Test
    void anEmptyListRemovesTheLabels() {
        view.showGenome(Networks.of(2, 1, 0));
        int[] plain = draw();
        view.setInputLabels(List.of("left", "right"));
        view.setOutputLabels(List.of("go"));
        view.setInputLabels(List.of());
        view.setOutputLabels(List.of());
        assertArrayEquals(plain, draw());
    }

    /** Whether anything is written to the left of the inputs. */
    private boolean hasInputLabels() {
        int[] pixels = draw();
        double end = view.placement().x()[0] - view.placement().radius() - 4;
        return IntStream.range(0, pixels.length).anyMatch(i -> i % WIDTH < end && pixels[i] != pixels[0]);
    }

    @Test
    void onlyCrowdingHidesLabels() {
        view.showGenome(Networks.of(2, 1, 0));
        view.setFont(view.getFont().deriveFont(5f));
        assertTrue(hasInputLabels(), "small on purpose");
        view.setFont(view.getFont().deriveFont(12f));
        assertTrue(hasInputLabels());
        view.showGenome(Networks.of(100, 1, 0));
        assertFalse(hasInputLabels(), "too crowded to read");
    }

    @Test
    void labelsCanBeSetBeforeTheGenome() {
        view.setInputLabels(List.of("left", "right"));
        view.setOutputLabels(List.of("go"));
        view.showGenome(Networks.of(2, 1, 0));
        int[] early = draw();
        var other = new GenomeViewTest();
        other.view.showGenome(Networks.of(2, 1, 0));
        other.view.setInputLabels(List.of("left", "right"));
        other.view.setOutputLabels(List.of("go"));
        assertArrayEquals(other.draw(), early);
    }

    @Test
    void labelsAreDroppedIfAnotherGenomeDoesNotFit() {
        view.showGenome(Networks.of(3, 1, 0));
        int[] unlabelled = draw();
        view.showGenome(Networks.of(2, 1, 0));
        view.setInputLabels(List.of("left", "right"));
        view.showGenome(Networks.of(3, 1, 0));
        assertArrayEquals(unlabelled, draw());
    }

    @Test
    void clearingLeavesOnlyTheLabels() {
        view.setInputLabels(List.of("in"));
        view.setOutputLabels(List.of("out"));
        view.showGenome(single(1, true));
        int[] before = draw();
        moveMouse(MouseEvent.MOUSE_MOVED, view.placement().x()[0], view.placement().y()[0]);
        view.clear();
        assertEquals(1, Arrays.stream(draw()).distinct().count());

        view.showGenome(single(1, true));
        moveMouse(MouseEvent.MOUSE_EXITED, -1, -1);
        assertArrayEquals(before, draw());
    }

    @Test
    void theGenomeIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> view.showGenome(null));
    }

    private Color nodeColour(int node) {
        int[] pixels = draw();
        GenomeLayout.Placement placement = view.placement();
        return new Color(pixels[(int) placement.y()[node] * WIDTH + (int) placement.x()[node]]);
    }

    @Test
    void nodesShowTheValuesOfABrain() {
        Brain brain = Brain.of(Networks.of(1, 1, 0));
        view.showGenome(brain.genome());
        Color none = nodeColour(0);
        int previousRed = 256;
        for (double value : new double[] {0, 0.3, 1, 4, 50}) {
            brain.tick(value);
            view.showBrain(brain);
            Color colour = nodeColour(0);
            assertTrue(colour.getRed() < previousRed, "more blue for " + value);
            assertFalse(colour.equals(none));
            previousRed = colour.getRed();
        }
        brain.tick(-1);
        view.showBrain(brain);
        assertTrue(isOrange(nodeColour(0).getRGB()));
        view.showGenome(brain.genome());
        assertEquals(none, nodeColour(0));
    }

    @Test
    void theValuesAreACopy() {
        Brain brain = Brain.of(Networks.of(2, 1, 1, new int[] {0, 4}, new int[] {4, 4}, new int[] {4, 3}));
        brain.tick(1, -1);
        view.showBrain(brain);
        int[] before = draw();
        brain.tick(-5, 3);
        assertArrayEquals(before, draw());
        view.showBrain(brain);
        assertFalse(Arrays.equals(before, draw()));
    }

    @Test
    void settersKeepTheValues() {
        Brain brain = Brain.of(Networks.of(1, 1, 0));
        brain.tick(1);
        view.showBrain(brain);
        Color colour = nodeColour(0);
        view.setInputLabels(List.of("a"));
        view.setOutputLabels(List.of("b"));
        view.setShowDisabled(false);
        assertEquals(colour, nodeColour(0));
    }

    @Test
    void theBrainIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> view.showBrain(null));
    }

    private void moveMouse(int id, double x, double y) {
        view.dispatchEvent(new MouseEvent(view, id, 0, 0, (int) x, (int) y, 0, false));
    }

    @Test
    void hoveringDescribesANode() {
        Brain brain = Brain.of(Networks.of(2, 1, 1, new int[] {0, 4}));
        view.showGenome(brain.genome());
        view.setInputLabels(List.of("food", "energy"));
        assertEquals(List.of("food", "Node 0, input", "Function: identity"), view.describe(0));
        assertEquals(List.of("Node 2, bias", "Function: identity"), view.describe(2));
        brain.tick(0.25, 7);
        view.showBrain(brain);
        assertEquals(List.of("energy", "Node 1, input", "Function: identity", "Value: 7.000"), view.describe(1));
        assertEquals(List.of("Node 4, hidden", "Function: relu", "Value: 0.250"), view.describe(4));

        int[] plain = draw();
        GenomeLayout.Placement placement = view.placement();
        moveMouse(MouseEvent.MOUSE_MOVED, placement.x()[4] + 3, placement.y()[4]);
        int[] hovered = draw();
        assertFalse(Arrays.equals(plain, hovered));
        brain.tick(0.75, 7);
        view.showBrain(brain);
        assertFalse(Arrays.equals(hovered, draw()), "the text follows the value");
        view.showGenome(brain.genome());
        moveMouse(MouseEvent.MOUSE_EXITED, -1, -1);
        int[] left = draw();
        moveMouse(MouseEvent.MOUSE_MOVED, placement.x()[4] + 60, placement.y()[4] + 60);
        assertArrayEquals(left, draw(), "nothing is described between the nodes");
    }

    @Test
    void theDescriptionSaysHowSlowlyANodeForgets() {
        Genome plain = Networks.of(1, 1, 2);
        List<NodeGene> nodes = new ArrayList<>(plain.nodes());
        nodes.set(2, nodes.get(2).withKeep(0.5));
        nodes.set(3, nodes.get(3).withKeep(0.98765));
        Brain brain = Brain.of(Genome.of(plain.brainKind(), nodes, List.of()));
        view.showGenome(brain.genome());
        assertEquals(List.of("Node 2, output", "Function: tanh", "Keep: 0.5"), view.describe(2));
        assertEquals(List.of("Node 4, hidden", "Function: relu"), view.describe(4), "nothing for a keep of 0");
        view.showBrain(brain);
        assertEquals(List.of("Node 3, hidden", "Function: relu", "Keep: 0.988", "Value: 0.000"), view.describe(3));
    }

    @Test
    void hoveringWorksForAllSizesAndNodes() {
        for (int[] size : new int[][] {{800, 600}, {60, 40}, {3, 3}}) {
            view.showBrain(Brain.of(Networks.evolved(BrainKind.withMemory(), 3, 2, 5, 2)));
            draw(size[0], size[1], 1);
            for (int node = 0; node < 11; node++) {
                moveMouse(MouseEvent.MOUSE_MOVED, view.placement().x()[node], view.placement().y()[node]);
                draw(size[0], size[1], 1);
            }
        }
    }

    @Test
    void otherThreadsCanChangeEverythingWhileOneDraws() throws InterruptedException {
        // The same numbers of inputs and outputs, so that the labels always fit.
        List<Genome> genomes = List.of(Networks.evolved(BrainKind.withMemory(), 3, 2, 5, 2),
                Networks.evolved(BrainKind.withMemory(), 3, 2, 9, 3));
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
            for (int i = 0; i < 100; i++) {
                draw();
            }
        } finally {
            done.set(true);
            for (Thread thread : threads) {
                thread.join();
            }
        }
        assertNull(failure.get());

        // Nothing is left behind from all the changes.
        var fresh = new GenomeViewTest();
        for (GenomeView each : List.of(view, fresh.view)) {
            each.showBrain(brains[0]);
            each.setInputLabels(List.of("a", "b", "c"));
            each.setOutputLabels(List.of());
            each.setShowDisabled(true);
            each.setShowUnusedInputs(true);
        }
        assertArrayEquals(fresh.draw(), draw());
    }
}
