package lu.unreal.omnius.viewer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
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
        assertThrows(IllegalArgumentException.class, () -> view.setInputLabels(List.of()));
        assertThrows(IllegalArgumentException.class, () -> view.setOutputLabels(List.of("a", "b")));
        assertThrows(IllegalArgumentException.class, () -> view.setInputLabels(null));
        assertThrows(IllegalArgumentException.class, () -> view.setOutputLabels(Arrays.asList((String) null)));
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
    void theGenomeIsRequired() {
        assertThrows(IllegalArgumentException.class, () -> view.showGenome(null));
    }
}
