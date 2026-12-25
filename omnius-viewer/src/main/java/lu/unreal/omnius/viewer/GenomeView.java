package lu.unreal.omnius.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.RoundRectangle2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.UnaryOperator;
import javax.swing.JComponent;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.viewer.GenomeLayout.Line;
import lu.unreal.omnius.viewer.GenomeLayout.Placement;

/**
 * A Swing component that draws the network of a genome, scaled to the size of the component.
 *
 * <p>The inputs and the bias are on the left, the outputs on the right and hidden nodes in between. A blue line is a
 * connection with a positive weight, an orange line one with a negative weight, and thicker lines have stronger
 * weights. Disabled connections are dashed. The arrowhead near the middle of a line shows its direction; in crowded
 * views, some have none. Most lines lead from left to right; those that lead back, sideways or into the node they come
 * from make an arc.
 *
 * <p>Given a running brain, the nodes are filled according to their values: white is 0, blue is positive and orange is
 * negative. The colour gets much stronger up to 1 or -1 and only a little stronger beyond, so that large values can
 * still be told apart. Without a brain the nodes are grey. Pointing at a node with the mouse shows its id, type,
 * activation function and current value.
 *
 * <p>Unlike most of Swing, {@link #showGenome}, {@link #showBrain}, {@link #clear} and the setters of this class can
 * be called from any thread. They only hand over what to show and never wait for the drawing.
 *
 * @serial exclude
 */
public final class GenomeView extends JComponent {
    private static final Color BACKGROUND = new Color(0xFAFAF8);
    private static final Color INK = new Color(0x2B3440);
    private static final Color POSITIVE = new Color(0x0072B2);
    private static final Color NEGATIVE = new Color(0xE06000);
    /** For lines on a dark background, where the colours above would be hard to see. */
    private static final Color POSITIVE_ON_DARK = new Color(0x56B4E9);
    private static final Color NEGATIVE_ON_DARK = new Color(0xF59A4A);
    private static final Color NO_VALUE = new Color(0xDDE1E6);
    private static final double LABEL_GAP = 7;
    /** The largest part of the width that the labels of one side can take. */
    private static final double LABEL_SHARE = 0.25;
    private static final float SMALLEST_FONT = 7;
    /** Where an arrowhead can be, as the distance from the middle of its line in parts of the line's length. */
    private static final double[] ARROWHEAD_SHIFTS = {0, 0.06, -0.06, 0.12, -0.12, 0.18, -0.18, 0.24, -0.24};
    /** The largest picture of the connections that is kept: 64 MB, enough for a 5K screen. */
    private static final double BACKDROP_PIXELS = 16_000_000;

    /** Everything that other threads can change. Never modified, only replaced. */
    private record Content(Genome genome, double[] values, List<String> inputLabels, List<String> outputLabels,
            boolean showDisabled) {
        /** Shows another genome, with the values of its nodes or {@code null}. */
        Content with(Genome shown, double[] shownValues) {
            return new Content(shown, shownValues,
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

    private final AtomicReference<Content> content = new AtomicReference<>(new Content(null, null, null, null, true));

    // The fields below belong to the thread that paints.

    /** Where the mouse is, or {@code null} if it is outside. */
    private Point mouse;

    private Genome laidOut;
    private GenomeLayout layout;
    private Scene scene;
    private Placement placement;
    /** The space beside the nodes for the labels of the inputs and of the outputs. */
    private double inputLabelSpace;
    private double outputLabelSpace;
    /**
     * The connections and labels, which stay the same while the values of the nodes change. In a huge view it would
     * take too much memory: then this is {@code null}, and they are drawn every time.
     */
    private BufferedImage backdrop;

    /** Creates a view that is empty until it is given a genome. */
    public GenomeView() {
        setOpaque(true);
        setBackground(BACKGROUND);
        setForeground(INK);
        setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        setPreferredSize(new Dimension(640, 480));
        var pointer = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                pointAt(event.getPoint());
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                pointAt(event.getPoint());
            }

            @Override
            public void mouseExited(MouseEvent event) {
                pointAt(null);
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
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
        change(old -> old.with(genome, null));
    }

    /**
     * Shows a brain with the current values of its nodes. Labels whose number doesn't fit its genome are dropped.
     *
     * <p>The values are copied, so call this from the thread that runs the brain, for example after every tick. The
     * view doesn't follow the brain by itself. This is cheap: drawing happens later on Swing's thread, which skips
     * values that are replaced before it gets to them, and the layout stays as long as the genome does.
     *
     * @param brain the brain
     * @throws IllegalArgumentException if the brain is {@code null}
     */
    public void showBrain(Brain brain) {
        if (brain == null) {
            throw new IllegalArgumentException("brain must not be null");
        }
        Genome genome = brain.genome();
        double[] values = brain.nodeValues();
        change(old -> old.with(genome, values));
    }

    /**
     * Shows nothing again, as before the first genome. The labels stay for the next one. Can be called from any
     * thread.
     */
    public void clear() {
        change(old -> new Content(null, null, old.inputLabels, old.outputLabels, old.showDisabled));
    }

    /**
     * Names the inputs. The names stay when another genome is shown, unless it has another number of inputs: then they
     * are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome is
     * shown.
     *
     * @param labels one label per input, in the order of the node ids, without the bias; an empty list removes the
     *        labels
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of inputs than there are labels
     */
    public void setInputLabels(List<String> labels) {
        List<String> copy = copy(labels, "input");
        change(old -> {
            if (old.genome != null) {
                checkCount(copy, old.genome.inputs(), "input");
            }
            return new Content(old.genome, old.values, copy, old.outputLabels, old.showDisabled);
        });
    }

    /**
     * Names the outputs. The names stay when another genome is shown, unless it has another number of outputs: then
     * they are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome
     * is shown.
     *
     * @param labels one label per output, in the order of the node ids; an empty list removes the labels
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of outputs than there are labels
     */
    public void setOutputLabels(List<String> labels) {
        List<String> copy = copy(labels, "output");
        change(old -> {
            if (old.genome != null) {
                checkCount(copy, old.genome.outputs(), "output");
            }
            return new Content(old.genome, old.values, old.inputLabels, copy, old.showDisabled);
        });
    }

    /**
     * Shows or hides disabled connections. They are shown at first. Can be called from any thread.
     *
     * @param show whether to draw them
     */
    public void setShowDisabled(boolean show) {
        change(old -> new Content(old.genome, old.values, old.inputLabels, old.outputLabels, show));
    }

    private void change(UnaryOperator<Content> update) {
        content.updateAndGet(update);
        repaint();
    }

    /** {@return a copy, or {@code null} for an empty list} */
    private static List<String> copy(List<String> labels, String side) {
        if (labels == null || labels.stream().anyMatch(label -> label == null)) {
            throw new IllegalArgumentException(side + " labels must not be or contain null: " + labels);
        }
        return labels.isEmpty() ? null : List.copyOf(labels);
    }

    private static void checkCount(List<String> labels, int count, String side) {
        if (labels != null && labels.size() != count) {
            throw new IllegalArgumentException("the genome has " + count + " " + side + "s, but there are "
                    + labels.size() + " " + side + " labels: " + labels);
        }
    }

    /** {@return the layout of the genome painted last} */
    GenomeLayout genomeLayout() {
        return layout;
    }

    /** {@return where everything was painted last} */
    Placement placement() {
        return placement;
    }

    // Pointing at nodes

    private void pointAt(Point point) {
        int before = nodeAt(mouse);
        mouse = point;
        if (nodeAt(mouse) != before) {
            repaint();
        }
    }

    /** {@return the node at a point, or -1} */
    private int nodeAt(Point point) {
        if (point == null || placement == null) {
            return -1;
        }
        int nearest = -1;
        // Small nodes would be hard to hit exactly.
        double best = placement.radius() + 3;
        for (int node = 0; node < placement.x().length; node++) {
            double distance = Math.hypot(placement.x()[node] - point.x, placement.y()[node] - point.y);
            if (distance <= best) {
                nearest = node;
                best = distance;
            }
        }
        return nearest;
    }

    /** {@return the lines of text about the node at a position in {@code genome.nodes()}} */
    List<String> describe(int node) {
        return describe(content.get(), node);
    }

    private static List<String> describe(Content shown, int node) {
        NodeGene gene = shown.genome.nodes().get(node);
        var lines = new ArrayList<String>();
        String label = gene.type() == NodeType.BIAS ? "" : shown.label(node);
        if (!label.isEmpty()) {
            lines.add(label);
        }
        lines.add("Node " + gene.id() + ", " + words(gene.type()));
        lines.add("Function: " + words(gene.activation()));
        if (shown.values != null) {
            lines.add(String.format(Locale.ROOT, "Value: %.3f", shown.values[node]));
        }
        return lines;
    }

    private static String words(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT).replace('_', ' ');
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
                smooth(g);
                prepare(shown, g);
                drawBackdrop(g, shown);
                int pointed = nodeAt(mouse);
                drawNodes(g, shown, pointed);
                if (pointed >= 0) {
                    drawText(g, describe(shown, pointed), pointed);
                }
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
        FontMetrics metrics = g.getFontMetrics(getFont());
        int firstOutput = laidOut.inputs() + 1;
        inputLabelSpace = labelWidth(shown, metrics, 0, firstOutput);
        outputLabelSpace = labelWidth(shown, metrics, firstOutput, firstOutput + laidOut.outputs());
        // Leaves room for the outer nodes and the loops around them.
        double sides = Math.min(30, getWidth() * 0.08);
        double ends = Math.min(40, getHeight() * 0.14);
        placement = layout.place(sides + inputLabelSpace, ends,
                getWidth() - sides - outputLabelSpace, getHeight() - ends);

        backdrop = null;
        double width = Math.ceil(getWidth() * scale);
        double height = Math.ceil(getHeight() * scale);
        if (width * height <= BACKDROP_PIXELS) {
            backdrop = new BufferedImage((int) width, (int) height, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D canvas = backdrop.createGraphics();
            canvas.scale(scale, scale);
            smooth(canvas);
            drawConnectionsAndLabels(canvas, shown);
            canvas.dispose();
        }
        scene = next;
    }

    private void drawConnectionsAndLabels(Graphics2D g, Content shown) {
        List<Line> lines = placement.lines().stream()
                .filter(line -> line.connection().enabled() || shown.showDisabled).toList();
        lines.forEach(line -> drawLine(g, line));
        var arrowheads = new ArrayList<Arrowhead>();
        // The shortest first, as they have the fewest places for an arrowhead.
        lines.stream().map(Track::of).sorted(Comparator.comparingDouble(Track::length)).forEach(track -> {
            Arrowhead arrowhead = arrowhead(track, arrowheads);
            if (arrowhead != null) {
                drawArrowhead(g, track.connection, arrowhead);
                arrowheads.add(arrowhead);
            }
        });
        clearAroundNodes(g);
        drawLabels(g, shown);
    }

    private void drawBackdrop(Graphics2D g, Content shown) {
        if (backdrop == null) {
            drawConnectionsAndLabels(g, shown);
            return;
        }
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
        float width = (float) width(line.connection());
        if (line.connection().enabled()) {
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        } else {
            float dash = (float) (6 * detail());
            g.setStroke(new BasicStroke(width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1,
                    new float[] {dash, dash * 0.8f}, 0));
        }
        g.setColor(color(line.connection()));
        g.draw(line.path());
    }

    /** The size of lines and arrowheads, as in a crowded network they shrink along with the nodes. */
    private double detail() {
        return Math.clamp(placement.radius() / 10, 0.35, 1);
    }

    /** The strength of a weight from 0 to 1, without an upper limit for the weight. */
    private static double strength(ConnectionGene connection) {
        double weight = Math.abs(connection.weight());
        return weight / (weight + 2);
    }

    private double width(ConnectionGene connection) {
        double width = (0.8 + 4.5 * strength(connection)) * detail();
        return connection.enabled() ? width : Math.min(width, 1.5);
    }

    private Color color(ConnectionGene connection) {
        Color color = isDark(getBackground())
                ? connection.weight() < 0 ? NEGATIVE_ON_DARK : POSITIVE_ON_DARK
                : connection.weight() < 0 ? NEGATIVE : POSITIVE;
        // Paler rather than transparent, as crossing blue and orange lines would mix to brown.
        return mix(getBackground(), color, connection.enabled() ? 0.55 + 0.45 * strength(connection) : 0.55);
    }

    private static boolean isDark(Color color) {
        return 0.3 * color.getRed() + 0.59 * color.getGreen() + 0.11 * color.getBlue() < 128;
    }

    private static Color mix(Color from, Color to, double share) {
        return new Color((int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * share),
                (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * share),
                (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * share));
    }

    /** An arrowhead between the middle of its base and its tip. */
    private record Arrowhead(double[] base, double[] tip, double length) {
        boolean overlaps(Arrowhead other) {
            return Math.hypot(base[0] + tip[0] - other.base[0] - other.tip[0],
                    base[1] + tip[1] - other.base[1] - other.tip[1]) / 2 < 0.55 * (length + other.length);
        }
    }

    /**
     * Finds the place for an arrowhead: the middle of the line, or near it if another arrowhead is there. At the end
     * of the line there would be no room, as many lines can lead to the same node.
     *
     * @return the place, or {@code null} if an arrowhead would hide more than it shows
     */
    private Arrowhead arrowhead(Track track, List<Arrowhead> others) {
        double length = 6 * detail() + 1.5 * width(track.connection);
        double visible = track.length - 2 * placement.radius();
        // On a very short line it would cover everything there is to see.
        if (visible < 1.5 * length) {
            return null;
        }
        Arrowhead middle = null;
        for (double shift : ARROWHEAD_SHIFTS) {
            double start = (track.length - length) / 2 + shift * (visible - length);
            var arrowhead = new Arrowhead(track.at(start), track.at(start + length), length);
            if (others.stream().noneMatch(arrowhead::overlaps)) {
                return arrowhead;
            }
            if (middle == null) {
                middle = arrowhead;
            }
        }
        // In a crowded network, a pile of arrowheads would show nothing.
        return detail() < 1 ? null : middle;
    }

    private void drawArrowhead(Graphics2D g, ConnectionGene connection, Arrowhead arrowhead) {
        double[] base = arrowhead.base;
        double[] tip = arrowhead.tip;
        double halfX = (tip[0] - base[0]) / 2;
        double halfY = (tip[1] - base[1]) / 2;
        var head = new Path2D.Double();
        head.moveTo(tip[0], tip[1]);
        head.lineTo(base[0] - halfY, base[1] + halfX);
        head.lineTo(base[0] + halfY, base[1] - halfX);
        head.closePath();
        // The edge in the background colour keeps the arrowhead visible on top of other lines.
        g.setStroke(new BasicStroke((float) (1.6 * detail())));
        g.setColor(getBackground());
        g.draw(head);
        g.setColor(color(connection));
        g.fill(head);
    }

    /** The line of a connection as a row of points, to find places along it. */
    private record Track(ConnectionGene connection, List<double[]> points, double length) {
        static Track of(Line line) {
            var points = new ArrayList<double[]>();
            double length = 0;
            for (PathIterator i = line.path().getPathIterator(null, 0.05); !i.isDone(); i.next()) {
                double[] point = new double[6];
                i.currentSegment(point);
                length += points.isEmpty() ? 0 : distance(points.getLast(), point);
                points.add(point);
            }
            return new Track(line.connection(), points, length);
        }

        private static double distance(double[] from, double[] to) {
            return Math.hypot(to[0] - from[0], to[1] - from[1]);
        }

        /** {@return the place at a distance from the start, measured along the line} */
        double[] at(double distance) {
            double left = distance;
            for (int i = 1; i < points.size(); i++) {
                double[] from = points.get(i - 1);
                double[] to = points.get(i);
                double step = distance(from, to);
                if (step > 0 && left <= step) {
                    double share = left / step;
                    return new double[] {from[0] + (to[0] - from[0]) * share, from[1] + (to[1] - from[1]) * share};
                }
                left -= step;
            }
            return points.getLast();
        }
    }

    /** Sets the nodes apart from the lines that end there or pass close by. */
    private void clearAroundNodes(Graphics2D g) {
        double ring = placement.radius() + Math.min(2, placement.radius() * 0.2);
        g.setColor(getBackground());
        for (int node = 0; node < placement.x().length; node++) {
            g.fill(new Ellipse2D.Double(placement.x()[node] - ring, placement.y()[node] - ring, 2 * ring, 2 * ring));
        }
    }

    private double labelWidth(Content shown, FontMetrics metrics, int from, int to) {
        double width = 0;
        for (int node = from; node < to; node++) {
            width = Math.max(width, metrics.stringWidth(shown.label(node)));
        }
        return width == 0 ? 0 : Math.min(width + LABEL_GAP, getWidth() * LABEL_SHARE);
    }

    private void drawLabels(Graphics2D g, Content shown) {
        // Labels of crowded nodes get smaller, and are left out when nobody could read them. A small font that was
        // chosen on purpose may get a little smaller too.
        FontMetrics metrics = g.getFontMetrics(getFont());
        double size = Math.min(1, placement.rowGap() / metrics.getHeight()) * getFont().getSize2D();
        if (size < Math.min(SMALLEST_FONT, 0.8 * getFont().getSize2D())) {
            return;
        }
        g.setFont(getFont().deriveFont((float) size));
        metrics = g.getFontMetrics();
        g.setColor(getForeground());
        for (int node = 0; node <= laidOut.inputs() + laidOut.outputs(); node++) {
            boolean output = node > laidOut.inputs();
            double space = output ? outputLabelSpace : inputLabelSpace;
            String label = shorten(shown.label(node), metrics, space - LABEL_GAP);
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

    private void drawNodes(Graphics2D g, Content shown, int pointed) {
        double radius = placement.radius();
        float outline = (float) Math.clamp(radius * 0.13, 0.5, 1.5);
        for (int node = 0; node < placement.x().length; node++) {
            double x = placement.x()[node];
            double y = placement.y()[node];
            var circle = new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
            g.setColor(shown.values == null ? NO_VALUE : fill(shown.values[node]));
            g.fill(circle);
            g.setColor(getForeground());
            g.setStroke(new BasicStroke(node == pointed ? 2 * outline : outline));
            g.draw(circle);
        }
    }

    /** The colour for a value: most of the range is for values up to 1, the rest for all larger ones. */
    private static Color fill(double value) {
        double size = Math.abs(value);
        double share = size <= 1 ? 0.7 * size : 1 - 0.3 / size;
        return mix(Color.WHITE, value < 0 ? NEGATIVE : POSITIVE, share);
    }

    /** Draws a box with text beside a node, inside the component as far as it fits. */
    private void drawText(Graphics2D g, List<String> lines, int node) {
        g.setFont(getFont());
        FontMetrics metrics = g.getFontMetrics();
        int padding = 7;
        double width = lines.stream().mapToInt(metrics::stringWidth).max().orElse(0) + 2 * padding;
        double height = lines.size() * metrics.getHeight() + 2 * padding;
        double distance = placement.radius() + 8;
        double x = placement.x()[node] + distance;
        if (x + width > getWidth() - 2) {
            x = placement.x()[node] - distance - width;
        }
        x = Math.max(2, Math.min(x, getWidth() - width - 2));
        double y = Math.max(2, Math.min(placement.y()[node] - height / 2, getHeight() - height - 2));
        var box = new RoundRectangle2D.Double(x, y, width, height, 8, 8);
        g.setColor(getBackground());
        g.fill(box);
        g.setColor(getForeground());
        g.setStroke(new BasicStroke(1));
        g.draw(box);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(lines.get(i), (float) x + padding,
                    (float) y + padding + metrics.getAscent() + i * metrics.getHeight());
        }
    }
}
