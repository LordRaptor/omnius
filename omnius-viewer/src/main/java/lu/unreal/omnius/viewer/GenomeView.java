package lu.unreal.omnius.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import javax.swing.JComponent;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.viewer.GenomeLayout.Line;
import lu.unreal.omnius.viewer.GenomeLayout.Placement;

/**
 * A Swing component that draws the network of a genome, scaled to the size of the component.
 *
 * <p>The inputs and the bias are on the left, the outputs on the right and hidden nodes in between. A blue line is a
 * connection with a positive weight, an orange line one with a negative weight, and thicker lines have stronger
 * weights. Disabled connections are dashed. Lines lead from left to right, except for those with an arrowhead: they
 * lead back, sideways or into the node they come from.
 *
 * <p>Unlike most of Swing, {@link #showGenome} and the setters of this class can be called from any thread. They only
 * hand over what to show and never wait for the drawing.
 *
 * @serial exclude
 */
public final class GenomeView extends JComponent {
    private static final Color BACKGROUND = new Color(0xFAFAF8);
    private static final Color INK = new Color(0x2B3440);
    private static final Color POSITIVE = new Color(0x0072B2);
    private static final Color NEGATIVE = new Color(0xE06000);
    private static final Color NO_VALUE = new Color(0xDDE1E6);
    private static final double LABEL_GAP = 7;
    /** The largest part of the width that the labels of one side can take. */
    private static final double LABEL_SHARE = 0.25;
    private static final float SMALLEST_FONT = 7;

    /** Everything that other threads can change. Never modified, only replaced. */
    private record Content(Genome genome, List<String> inputLabels, List<String> outputLabels, boolean showDisabled) {
        Content withGenome(Genome shown) {
            return new Content(shown,
                    inputLabels != null && inputLabels.size() == shown.inputs() ? inputLabels : null,
                    outputLabels != null && outputLabels.size() == shown.outputs() ? outputLabels : null,
                    showDisabled);
        }

        String label(int node) {
            if (node < genome.inputs()) {
                return inputLabels == null ? "" : inputLabels.get(node);
            }
            if (node == genome.inputs()) {
                return "bias";
            }
            int output = node - genome.inputs() - 1;
            return outputLabels == null || output >= genome.outputs() ? "" : outputLabels.get(output);
        }
    }

    /** What the drawing of the connections and labels depends on. */
    private record Scene(Genome genome, List<String> inputLabels, List<String> outputLabels, boolean showDisabled,
            int width, int height, double scale, Font font, Color background, Color foreground) { }

    private final AtomicReference<Content> content = new AtomicReference<>(new Content(null, null, null, true));

    // The fields below are only used while painting.

    private Genome laidOut;
    private GenomeLayout layout;
    private Scene scene;
    private Placement placement;
    /** The connections and labels, which stay the same while the values of the nodes change. */
    private BufferedImage backdrop;

    /** Creates a view that is empty until it is given a genome. */
    public GenomeView() {
        setOpaque(true);
        setBackground(BACKGROUND);
        setForeground(INK);
        setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        setPreferredSize(new Dimension(640, 480));
    }

    /**
     * Shows a genome, without node values. Labels whose number doesn't fit the genome are dropped. Can be called from
     * any thread.
     *
     * @param genome the genome
     * @throws IllegalArgumentException if the genome is {@code null}
     */
    public void showGenome(Genome genome) {
        if (genome == null) {
            throw new IllegalArgumentException("genome must not be null");
        }
        change(old -> old.withGenome(genome));
    }

    /**
     * Names the inputs. The names stay when another genome is shown, unless it has another number of inputs: then they
     * are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome is
     * shown.
     *
     * @param labels one label per input, in the order of the node ids, without the bias
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of inputs
     */
    public void setInputLabels(List<String> labels) {
        List<String> copy = copy(labels, "input");
        change(old -> {
            if (old.genome != null) {
                checkCount(copy, old.genome.inputs(), "input");
            }
            return new Content(old.genome, copy, old.outputLabels, old.showDisabled);
        });
    }

    /**
     * Names the outputs. The names stay when another genome is shown, unless it has another number of outputs: then
     * they are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome
     * is shown.
     *
     * @param labels one label per output, in the order of the node ids
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of outputs
     */
    public void setOutputLabels(List<String> labels) {
        List<String> copy = copy(labels, "output");
        change(old -> {
            if (old.genome != null) {
                checkCount(copy, old.genome.outputs(), "output");
            }
            return new Content(old.genome, old.inputLabels, copy, old.showDisabled);
        });
    }

    /**
     * Shows or hides disabled connections. They are shown at first. Can be called from any thread.
     *
     * @param show whether to draw them
     */
    public void setShowDisabled(boolean show) {
        change(old -> new Content(old.genome, old.inputLabels, old.outputLabels, show));
    }

    private void change(UnaryOperator<Content> update) {
        content.updateAndGet(update);
        repaint();
    }

    private static List<String> copy(List<String> labels, String side) {
        if (labels == null || labels.stream().anyMatch(label -> label == null)) {
            throw new IllegalArgumentException(side + " labels must not be or contain null: " + labels);
        }
        return List.copyOf(labels);
    }

    private static void checkCount(List<String> labels, int count, String side) {
        if (labels.size() != count) {
            throw new IllegalArgumentException("the genome has " + count + " " + side + "s, but there are "
                    + labels.size() + " " + side + " labels: " + labels);
        }
    }

    /** {@return the layout of the genome painted last} */
    GenomeLayout genomeLayout() {
        return layout;
    }

    // Painting

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            if (isOpaque()) {
                g.setColor(getBackground());
                g.fillRect(0, 0, getWidth(), getHeight());
            }
            Content shown = content.get();
            if (shown.genome != null && getWidth() > 0 && getHeight() > 0) {
                prepare(shown, g);
                drawBackdrop(g);
                smooth(g);
                drawNodes(g, shown);
            }
        } finally {
            g.dispose();
        }
    }

    private static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    /** Updates the layout and the backdrop, each only if something it depends on has changed. */
    private void prepare(Content shown, Graphics2D g) {
        if (!shown.genome.equals(laidOut)) {
            layout = GenomeLayout.of(shown.genome);
        }
        laidOut = shown.genome;
        AffineTransform transform = g.getTransform();
        double scale = Math.max(0.1, Math.sqrt(Math.abs(transform.getDeterminant())));
        var next = new Scene(laidOut, shown.inputLabels, shown.outputLabels, shown.showDisabled,
                getWidth(), getHeight(), scale, getFont(), getBackground(), getForeground());
        if (next.equals(scene)) {
            return;
        }
        var image = new BufferedImage((int) Math.ceil(getWidth() * scale), (int) Math.ceil(getHeight() * scale),
                BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D canvas = image.createGraphics();
        try {
            canvas.scale(scale, scale);
            smooth(canvas);
            canvas.setFont(getFont());
            FontMetrics metrics = canvas.getFontMetrics();
            double left = labelWidth(shown, metrics, 0, laidOut.inputs() + 1);
            double right = labelWidth(shown, metrics, laidOut.inputs() + 1, laidOut.inputs() + 1 + laidOut.outputs());
            // Leaves room for the outer nodes and the loops around them.
            double sides = Math.min(30, getWidth() * 0.08);
            double ends = Math.min(40, getHeight() * 0.1);
            placement = layout.place(sides + left, ends, getWidth() - sides - right, getHeight() - ends);
            for (Line line : placement.lines()) {
                if (line.connection().enabled() || shown.showDisabled) {
                    drawLine(canvas, line);
                }
            }
            drawLabels(canvas, shown, left, right);
        } finally {
            canvas.dispose();
        }
        backdrop = image;
        scene = next;
    }

    private void drawBackdrop(Graphics2D g) {
        // Pixel by pixel, as scaling the image would blur it on a high-resolution screen.
        AffineTransform before = g.getTransform();
        if ((before.getType() & ~(AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_UNIFORM_SCALE)) == 0) {
            g.setTransform(AffineTransform.getTranslateInstance(
                    Math.round(before.getTranslateX()), Math.round(before.getTranslateY())));
            g.drawImage(backdrop, 0, 0, null);
            g.setTransform(before);
        } else {
            g.drawImage(backdrop, 0, 0, getWidth(), getHeight(), null);
        }
    }

    private void drawLine(Graphics2D g, Line line) {
        ConnectionGene connection = line.connection();
        double strength = Math.abs(connection.weight()) / (Math.abs(connection.weight()) + 2);
        // In a crowded network, the lines get thinner along with the nodes.
        double size = Math.clamp(placement.radius() / 10, 0.35, 1);
        float width = (float) ((0.8 + 4.5 * strength) * size);
        Color color = connection.weight() < 0 ? NEGATIVE : POSITIVE;
        // Paler rather than transparent, as crossing blue and orange lines would mix to brown.
        g.setColor(mix(getBackground(), color, connection.enabled() ? 0.55 + 0.45 * strength : 0.55));
        if (connection.enabled()) {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        } else {
            float dash = (float) (6 * size);
            g.setStroke(new BasicStroke(Math.min(width, 1.5f), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1,
                    new float[] {dash, dash * 0.8f}, 0));
        }
        if (line.loop()) {
            drawWithArrow(g, line, width);
        } else {
            g.draw(line.path());
        }
    }

    private static Color mix(Color from, Color to, double share) {
        return new Color((int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * share),
                (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * share),
                (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * share));
    }

    /** Draws a line that ends in an arrowhead at the edge of its target. */
    private void drawWithArrow(Graphics2D g, Line line, double width) {
        double targetX = placement.x()[line.target()];
        double targetY = placement.y()[line.target()];
        double tipDistance = placement.radius() + 1.5;
        // No longer than a loop at a single node has room for.
        double length = Math.min(Math.max(4, placement.radius() * 0.7) + width, placement.radius() * 1.3);

        PathIterator iterator = line.path().getPathIterator(null, 0.05);
        var points = new ArrayList<double[]>();
        for (; !iterator.isDone(); iterator.next()) {
            double[] point = new double[6];
            iterator.currentSegment(point);
            points.add(point);
        }
        double[] tip = cut(points, targetX, targetY, tipDistance);
        double[] base = cut(points, tip[0], tip[1], length);
        var shaft = new Path2D.Double();
        shaft.moveTo(points.getFirst()[0], points.getFirst()[1]);
        for (double[] point : points) {
            shaft.lineTo(point[0], point[1]);
        }
        g.draw(shaft);

        double dx = (tip[0] - base[0]) / length;
        double dy = (tip[1] - base[1]) / length;
        double half = length * 0.5;
        var head = new Path2D.Double();
        head.moveTo(tip[0], tip[1]);
        head.lineTo(base[0] - dy * half, base[1] + dx * half);
        head.lineTo(base[0] + dy * half, base[1] - dx * half);
        head.closePath();
        // The edge in the background colour keeps the arrowhead visible on top of other lines.
        Color color = g.getColor();
        g.setStroke(new BasicStroke((float) Math.clamp(placement.radius() * 0.25, 1, 3)));
        g.setColor(getBackground());
        g.draw(head);
        g.setColor(color);
        g.fill(head);
    }

    /**
     * Shortens a line from its end to where it has the given distance from a point.
     *
     * @return the new end
     */
    private static double[] cut(List<double[]> points, double x, double y, double distance) {
        double[] inside = points.removeLast();
        while (points.size() > 1 && Math.hypot(points.getLast()[0] - x, points.getLast()[1] - y) < distance) {
            inside = points.removeLast();
        }
        double[] outside = points.getLast();
        double near = 0;
        double far = 1;
        for (int i = 0; i < 30; i++) {
            double middle = (near + far) / 2;
            if (Math.hypot(inside[0] + (outside[0] - inside[0]) * middle - x,
                    inside[1] + (outside[1] - inside[1]) * middle - y) < distance) {
                near = middle;
            } else {
                far = middle;
            }
        }
        double[] end = {inside[0] + (outside[0] - inside[0]) * far, inside[1] + (outside[1] - inside[1]) * far};
        points.add(end);
        return end;
    }

    private double labelWidth(Content shown, FontMetrics metrics, int from, int to) {
        double width = 0;
        for (int node = from; node < to; node++) {
            width = Math.max(width, metrics.stringWidth(shown.label(node)));
        }
        return width == 0 ? 0 : Math.min(width + LABEL_GAP, getWidth() * LABEL_SHARE);
    }

    private void drawLabels(Graphics2D g, Content shown, double left, double right) {
        // Labels of crowded nodes get smaller, and are left out when nobody could read them.
        FontMetrics metrics = g.getFontMetrics();
        double size = Math.min(1, placement.rowGap() / metrics.getHeight()) * getFont().getSize2D();
        if (size < SMALLEST_FONT) {
            return;
        }
        g.setFont(getFont().deriveFont((float) size));
        metrics = g.getFontMetrics();
        g.setColor(getForeground());
        for (int node = 0; node <= laidOut.inputs() + laidOut.outputs(); node++) {
            boolean output = node > laidOut.inputs();
            String label = shorten(shown.label(node), metrics, (output ? right : left) - LABEL_GAP);
            double x = output ? placement.x()[node] + placement.radius() + LABEL_GAP
                    : placement.x()[node] - placement.radius() - LABEL_GAP - metrics.stringWidth(label);
            double y = placement.y()[node] + (metrics.getAscent() - metrics.getDescent()) / 2.0;
            g.drawString(label, (float) x, (float) y);
        }
    }

    private static String shorten(String label, FontMetrics metrics, double width) {
        if (metrics.stringWidth(label) <= width) {
            return label;
        }
        int end = label.length();
        while (end > 0 && metrics.stringWidth(label.substring(0, end) + "…") > width) {
            end = label.offsetByCodePoints(end, -1);
        }
        return end == 0 ? "" : label.substring(0, end).stripTrailing() + "…";
    }

    private void drawNodes(Graphics2D g, Content shown) {
        double radius = placement.radius();
        // A ring in the background colour sets the node apart from lines that pass close by.
        double ring = radius + Math.min(2, radius * 0.2);
        g.setStroke(new BasicStroke((float) Math.clamp(radius * 0.13, 0.5, 1.5)));
        for (int node = 0; node < placement.x().length; node++) {
            double x = placement.x()[node];
            double y = placement.y()[node];
            g.setColor(getBackground());
            g.fill(new Ellipse2D.Double(x - ring, y - ring, 2 * ring, 2 * ring));
            var circle = new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
            g.setColor(NO_VALUE);
            g.fill(circle);
            g.setColor(getForeground());
            g.draw(circle);
        }
    }
}
