package lu.unreal.omnius.viewer.internal;

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Line;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;

/**
 * Draws a network in two layers: the connections and labels, which stay the same while a brain runs, and the nodes on
 * top of them. Belongs to the thread that draws. The other methods can only be used after {@link #prepare}, except for
 * those about the mouse.
 */
public final class GenomePainter {
    /** The usual colour behind the network. */
    public static final int BACKGROUND = 0xFFFAFAF8;
    /** The usual colour of texts and the edges of nodes. */
    public static final int FOREGROUND = 0xFF2B3440;

    private static final int POSITIVE = 0xFF0072B2;
    private static final int NEGATIVE = 0xFFE06000;
    /** For lines on a dark background, where the colours above would be hard to see. */
    private static final int POSITIVE_ON_DARK = 0xFF56B4E9;
    private static final int NEGATIVE_ON_DARK = 0xFFF59A4A;
    private static final int NO_VALUE = 0xFFDDE1E6;
    private static final int WHITE = 0xFFFFFFFF;
    private static final double LABEL_GAP = 7;
    /** The largest part of the width that the labels of one side can take. */
    private static final double LABEL_SHARE = 0.25;
    private static final double SMALLEST_FONT = 7;
    /** Where an arrowhead can be, as the distance from the middle of its line in parts of the line's length. */
    private static final double[] ARROWHEAD_SHIFTS = {0, 0.06, -0.06, 0.12, -0.12, 0.18, -0.18, 0.24, -0.24};

    /**
     * What the picture depends on besides the content.
     *
     * @param width the width of the view
     * @param height the height of the view
     * @param scale the size of a unit in pixels, if the width of texts depends on it, or else always the same number
     * @param font the font of the view, which is only compared with the one before
     * @param background the colour behind the network
     * @param foreground the colour of texts and the edges of nodes
     */
    public record Style(double width, double height, double scale, Object font, int background, int foreground) { }

    /** What the drawing of the connections and labels depends on. */
    private record Scene(Genome genome, List<String> inputLabels, List<String> outputLabels, boolean showDisabled,
            boolean showUnusedInputs, Style style) { }

    /** Where the mouse is, or not a number if it is outside. */
    private double mouseX = Double.NaN;
    private double mouseY = Double.NaN;

    private Content shown;
    private Style style;
    private Genome laidOut;
    private GenomeLayout layout;
    private Scene scene;
    private Placement placement;
    /** The space beside the nodes for the labels of the inputs and of the outputs. */
    private double inputLabelSpace;
    private double outputLabelSpace;

    /** Creates a painter that has nothing to draw yet. */
    public GenomePainter() { }

    /** {@return the layout of the genome prepared last} */
    public GenomeLayout layout() {
        return layout;
    }

    /** {@return where everything is drawn, or {@code null} before the first genome} */
    public Placement placement() {
        return placement;
    }

    /**
     * Decides where to draw everything, as far as something has changed.
     *
     * @param shown what to draw, with a genome
     * @param style how to draw it
     * @param surface only used to measure texts
     * @return whether the connections and labels have to be drawn again
     */
    public boolean prepare(Content shown, Style style, Surface surface) {
        this.shown = shown;
        this.style = style;
        // Which inputs are unused can depend on whether disabled connections are drawn.
        if (scene == null || !shown.genome().equals(laidOut) || shown.showUnusedInputs() != scene.showUnusedInputs
                || !shown.showUnusedInputs() && shown.showDisabled() != scene.showDisabled) {
            layout = shown.showUnusedInputs() ? GenomeLayout.of(shown.genome())
                    : GenomeLayout.withoutUnusedInputs(shown.genome(), shown.showDisabled());
        }
        laidOut = shown.genome();
        var next = new Scene(laidOut, shown.inputLabels(), shown.outputLabels(), shown.showDisabled(),
                shown.showUnusedInputs(), style);
        if (next.equals(scene)) {
            return false;
        }
        int firstOutput = laidOut.inputs() + 1;
        inputLabelSpace = labelWidth(surface, 0, firstOutput);
        outputLabelSpace = labelWidth(surface, firstOutput, firstOutput + laidOut.outputs());
        // Leaves room for the outer nodes and the loops around them.
        double sides = Math.min(30, style.width * 0.08);
        double ends = Math.min(40, style.height * 0.14);
        placement = layout.place(sides + inputLabelSpace, ends,
                style.width - sides - outputLabelSpace, style.height - ends);
        scene = next;
        return true;
    }

    // Pointing at nodes

    /**
     * Notices where the mouse is.
     *
     * @param x its horizontal position in the view
     * @param y its vertical position in the view
     * @return whether it points at another node than before, so that the nodes have to be drawn again
     */
    public boolean pointAt(double x, double y) {
        int before = pointedNode();
        mouseX = x;
        mouseY = y;
        return pointedNode() != before;
    }

    /**
     * Notices that the mouse has left the view.
     *
     * @return whether it pointed at a node before, so that the nodes have to be drawn again
     */
    public boolean pointAway() {
        return pointAt(Double.NaN, Double.NaN);
    }

    /** {@return the node under the mouse, or -1} */
    private int pointedNode() {
        if (placement == null) {
            return -1;
        }
        int nearest = -1;
        // Small nodes would be hard to hit exactly.
        double best = placement.radius() + 3;
        for (int node = 0; node < placement.x().length; node++) {
            double distance = Math.hypot(placement.x()[node] - mouseX, placement.y()[node] - mouseY);
            if (distance <= best) {
                nearest = node;
                best = distance;
            }
        }
        return nearest;
    }

    /**
     * Describes a node.
     *
     * @param shown what is shown, with a genome
     * @param node the position of the node in {@code genome.nodes()}
     * @return the lines of text about it
     */
    public static List<String> describe(Content shown, int node) {
        NodeGene gene = shown.genome().nodes().get(node);
        var lines = new ArrayList<String>();
        String label = gene.type() == NodeType.BIAS ? "" : shown.label(node);
        if (!label.isEmpty()) {
            lines.add(label);
        }
        lines.add("Node " + gene.id() + ", " + words(gene.type()));
        lines.add("Function: " + words(gene.activation()));
        if (gene.keep() != 0) {
            var threeDecimals = new DecimalFormat("0.###", DecimalFormatSymbols.getInstance(Locale.ROOT));
            lines.add("Keep: " + threeDecimals.format(gene.keep()));
        }
        if (shown.values() != null) {
            lines.add(String.format(Locale.ROOT, "Value: %.3f", shown.values()[node]));
        }
        return lines;
    }

    private static String words(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    // Connections

    /**
     * Draws the lower layer.
     *
     * @param surface where to draw it
     */
    public void drawConnectionsAndLabels(Surface surface) {
        List<Line> lines = placement.lines().stream()
                .filter(line -> line.connection().enabled() || shown.showDisabled()).toList();
        lines.forEach(line -> drawLine(surface, line));
        var arrowheads = new ArrayList<Arrowhead>();
        // The shortest first, as they have the fewest places for an arrowhead.
        lines.stream().map(Track::of).sorted(Comparator.comparingDouble(Track::length)).forEach(track -> {
            Arrowhead arrowhead = arrowhead(track, arrowheads);
            if (arrowhead != null) {
                drawArrowhead(surface, track.connection, arrowhead);
                arrowheads.add(arrowhead);
            }
        });
        clearAroundNodes(surface);
        drawLabels(surface);
    }

    private void drawLine(Surface surface, Line line) {
        surface.drawLine(line.path(), width(line.connection()), line.connection().enabled() ? 0 : 6 * detail(),
                color(line.connection()));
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

    private int color(ConnectionGene connection) {
        int color = isDark(style.background)
                ? connection.weight() < 0 ? NEGATIVE_ON_DARK : POSITIVE_ON_DARK
                : connection.weight() < 0 ? NEGATIVE : POSITIVE;
        // Paler rather than transparent, as crossing blue and orange lines would mix to brown.
        return mix(style.background, color, connection.enabled() ? 0.55 + 0.45 * strength(connection) : 0.55);
    }

    private static int red(int color) {
        return color >> 16 & 0xFF;
    }

    private static int green(int color) {
        return color >> 8 & 0xFF;
    }

    private static int blue(int color) {
        return color & 0xFF;
    }

    private static boolean isDark(int color) {
        return 0.3 * red(color) + 0.59 * green(color) + 0.11 * blue(color) < 128;
    }

    /** Mixes two colours to an opaque one. */
    private static int mix(int from, int to, double share) {
        return 0xFF000000
                | mixPart(red(from), red(to), share) << 16
                | mixPart(green(from), green(to), share) << 8
                | mixPart(blue(from), blue(to), share);
    }

    private static int mixPart(int from, int to, double share) {
        return (int) Math.round(from + (to - from) * share);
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

    private void drawArrowhead(Surface surface, ConnectionGene connection, Arrowhead arrowhead) {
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
        surface.outlineShape(head, 1.6 * detail(), style.background);
        surface.fillShape(head, color(connection));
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
    private void clearAroundNodes(Surface surface) {
        double ring = placement.radius() + Math.min(2, placement.radius() * 0.2);
        for (int node = 0; node < placement.x().length; node++) {
            if (layout.isLeftOut(node)) {
                continue;
            }
            surface.fillCircle(placement.x()[node], placement.y()[node], ring, style.background);
        }
    }

    // Labels

    private double labelWidth(Surface surface, int from, int to) {
        double width = 0;
        for (int node = from; node < to; node++) {
            if (!layout.isLeftOut(node)) {
                width = Math.max(width, surface.textWidth(shown.label(node), surface.fontSize()));
            }
        }
        return width == 0 ? 0 : Math.min(width + LABEL_GAP, style.width * LABEL_SHARE);
    }

    private void drawLabels(Surface surface) {
        // Labels of crowded nodes get smaller, and are left out when nobody could read them. A small font that was
        // chosen on purpose may get a little smaller too.
        double chosen = surface.fontSize();
        double size = Math.min(1, placement.rowGap() / surface.textMetrics(chosen).height()) * chosen;
        if (size < Math.min(SMALLEST_FONT, 0.8 * chosen)) {
            return;
        }
        Surface.TextMetrics metrics = surface.textMetrics(size);
        for (int node = 0; node <= laidOut.inputs() + laidOut.outputs(); node++) {
            if (layout.isLeftOut(node)) {
                continue;
            }
            boolean output = node > laidOut.inputs();
            double space = output ? outputLabelSpace : inputLabelSpace;
            String label = shorten(shown.label(node), surface, size, space - LABEL_GAP);
            double x = output ? placement.x()[node] + placement.radius() + LABEL_GAP
                    : placement.x()[node] - placement.radius() - LABEL_GAP - surface.textWidth(label, size);
            double y = placement.y()[node] + (metrics.ascent() - metrics.descent()) / 2;
            surface.drawText(label, x, y, size, style.foreground);
        }
    }

    private static String shorten(String label, Surface surface, double size, double width) {
        if (surface.textWidth(label, size) <= width) {
            return label;
        }
        int end = label.length();
        while (end > 0 && surface.textWidth(label.substring(0, end) + "…", size) > width) {
            end = label.offsetByCodePoints(end, -1);
        }
        return end == 0 ? "" : label.substring(0, end).stripTrailing() + "…";
    }

    // Nodes

    /**
     * Draws the upper layer: the nodes, and a text about the one under the mouse.
     *
     * @param surface where to draw it
     */
    public void drawNodes(Surface surface) {
        int pointed = pointedNode();
        double radius = placement.radius();
        double outline = Math.clamp(radius * 0.13, 0.5, 1.5);
        for (int node = 0; node < placement.x().length; node++) {
            if (layout.isLeftOut(node)) {
                continue;
            }
            double x = placement.x()[node];
            double y = placement.y()[node];
            surface.fillCircle(x, y, radius, shown.values() == null ? NO_VALUE : fill(shown.values()[node]));
            surface.outlineCircle(x, y, radius, node == pointed ? 2 * outline : outline, style.foreground);
        }
        if (pointed >= 0) {
            drawTextBox(surface, describe(shown, pointed), pointed);
        }
    }

    /** The colour for a value: most of the range is for values up to 1, the rest for all larger ones. */
    private static int fill(double value) {
        double size = Math.abs(value);
        double share = size <= 1 ? 0.7 * size : 1 - 0.3 / size;
        return mix(WHITE, value < 0 ? NEGATIVE : POSITIVE, share);
    }

    /** Draws a box with text beside a node, inside the view as far as it fits. */
    private void drawTextBox(Surface surface, List<String> lines, int node) {
        double size = surface.fontSize();
        Surface.TextMetrics metrics = surface.textMetrics(size);
        double padding = 7;
        double width = lines.stream().mapToDouble(line -> surface.textWidth(line, size)).max().orElse(0) + 2 * padding;
        double height = lines.size() * metrics.height() + 2 * padding;
        double distance = placement.radius() + 8;
        double x = placement.x()[node] + distance;
        if (x + width > style.width - 2) {
            x = placement.x()[node] - distance - width;
        }
        x = Math.max(2, Math.min(x, style.width - width - 2));
        double y = Math.max(2, Math.min(placement.y()[node] - height / 2, style.height - height - 2));
        surface.drawBox(x, y, width, height, 8, style.background, style.foreground);
        for (int i = 0; i < lines.size(); i++) {
            surface.drawText(lines.get(i), x + padding, y + padding + metrics.ascent() + i * metrics.height(), size,
                    style.foreground);
        }
    }
}
