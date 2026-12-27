package lu.unreal.omnius.viewer.internal;

import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.stream.IntStream;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Edge;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Line;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;

/** Fits a layout into an area: gives the nodes their size and place, and leads the lines around them. */
final class Placer {
    private static final double LARGEST_RADIUS = 13;
    /** The distance of a passing line from the centre of a node, in radii. */
    private static final double CLEARANCE = 1.6;

    /** The heights of a line at its source, at each column it passes and at its target. */
    private static final class Route {
        final Edge edge;
        /** 1 if the line leads to the right, -1 if it leads back. */
        final int step;
        final double[] points;
        /** How far the middle of a line that leads back is moved up or down. */
        final double arc;

        Route(Edge edge, int step, double[] points, double arc) {
            this.edge = edge;
            this.step = step;
            this.points = points;
            this.arc = arc;
        }

        int spans() {
            return points.length - 1;
        }
    }

    private final GenomeLayout layout;
    private final int[] column;
    private final int[][] columns;
    private final double top;
    private final double bottom;
    private final double columnGap;
    private final double[] x;
    private final double[] y;
    private final double radius;
    private final double rowGap;

    Placer(GenomeLayout layout, double left, double top, double right, double bottom) {
        this.layout = layout;
        column = layout.column;
        columns = layout.columns;
        this.top = top;
        this.bottom = bottom;
        columnGap = (right - left) / (columns.length - 1);
        x = IntStream.range(0, column.length)
                .mapToDouble(node -> layout.isLeftOut(node) ? Double.NaN : left + column[node] * columnGap).toArray();
        y = Arrays.stream(layout.height).map(h -> top + h * (bottom - top)).toArray();
        rowGap = Math.min(smallestGap(columns[0]), smallestGap(columns[columns.length - 1]));
        double gap = columnGap;
        for (int[] nodes : columns) {
            gap = Math.min(gap, smallestGap(nodes));
        }
        // Above the highest node, a loop needs almost three times the radius.
        radius = Math.clamp(Math.min(gap / 4, top / 3), 1.5, LARGEST_RADIUS);
    }

    private double smallestGap(int[] nodes) {
        double gap = Double.MAX_VALUE;
        for (int i = 1; i < nodes.length; i++) {
            gap = Math.min(gap, y[nodes[i]] - y[nodes[i - 1]]);
        }
        return gap;
    }

    Placement place() {
        var routes = new HashMap<Edge, Route>();
        for (Edge edge : layout.edges) {
            if (column[edge.source()] != column[edge.target()]) {
                routes.put(edge, route(edge));
            }
        }
        List<Route> ordered = layout.edges.stream().filter(routes::containsKey).map(routes::get).toList();
        passNodes(ordered);
        fanOut(ordered);

        List<Line> lines = layout.edges.stream()
                .sorted(Comparator.comparing((Edge edge) -> edge.gene().enabled())
                        .thenComparing(this::closesLoop)
                        .thenComparingDouble(edge -> Math.abs(edge.gene().weight())))
                .map(edge -> new Line(edge.gene(), closesLoop(edge), path(edge, routes.get(edge))))
                .toList();
        return new Placement(radius, rowGap, x, y, lines);
    }

    private boolean closesLoop(Edge edge) {
        return column[edge.target()] <= column[edge.source()];
    }

    private Path2D path(Edge edge, Route route) {
        if (route != null) {
            return across(route);
        }
        return edge.source() == edge.target() ? ownLoop(edge.source()) : sideways(edge);
    }

    /** A loop above the node. */
    private Path2D ownLoop(int node) {
        var path = new Path2D.Double();
        path.moveTo(x[node], y[node]);
        path.curveTo(x[node] - 4.5 * radius, y[node] - 3.7 * radius, x[node] + 4.5 * radius, y[node] - 3.7 * radius,
                x[node], y[node]);
        return path;
    }

    /** An arc beside the column. The two directions differ, so that a pair of connections stays apart. */
    private Path2D sideways(Edge edge) {
        boolean down = y[edge.target()] > y[edge.source()];
        double bend = Math.clamp(columnGap * 0.4, 1.8 * radius, 5 * radius);
        // To the right of the outputs are their labels.
        if (!layout.isHidden(edge.source())) {
            bend *= down ? -1 : -0.7;
        } else if (!down) {
            bend = -bend;
        }
        double control = x[edge.source()] + bend * 4 / 3;
        // Ends at an angle, as most other lines arrive from the side.
        double lean = (y[edge.target()] - y[edge.source()]) * 0.2;
        var path = new Path2D.Double();
        path.moveTo(x[edge.source()], y[edge.source()]);
        path.curveTo(control, y[edge.source()] + lean, control, y[edge.target()] - lean,
                x[edge.target()], y[edge.target()]);
        return path;
    }

    /** The direct way between two nodes in different columns, through the nodes in between. */
    private Route route(Edge edge) {
        int step = Integer.signum(column[edge.target()] - column[edge.source()]);
        int spans = Math.abs(column[edge.target()] - column[edge.source()]);
        double startY = y[edge.source()];
        double endY = y[edge.target()];
        // Going back, it makes an arc towards the nearer border, apart from the lines that go forward.
        double arc = step > 0 ? 0 : 1.8 * radius + 0.12 * spans * columnGap;
        if (startY + endY < top + bottom) {
            arc = -arc;
        }
        double[] points = new double[spans + 1];
        for (int i = 0; i <= spans; i++) {
            double t = (double) i / spans;
            points[i] = startY + (endY - startY) * t + 4 * arc * t * (1 - t);
        }
        return new Route(edge, step, points, arc);
    }

    /** A place where a line passes a column. */
    private record Passage(Route route, int index) {
        double height() {
            return route.points[index];
        }
    }

    /** Moves the lines that pass a column into the free space between its nodes, apart from each other. */
    private void passNodes(List<Route> routes) {
        List<List<Passage>> passages = new ArrayList<>();
        for (int i = 0; i < columns.length; i++) {
            passages.add(new ArrayList<>());
        }
        for (Route route : routes) {
            for (int i = 1; i < route.spans(); i++) {
                passages.get(column[route.edge.source()] + i * route.step).add(new Passage(route, i));
            }
        }
        for (int c = 1; c < columns.length - 1; c++) {
            List<Passage> sorted = passages.get(c);
            sorted.sort(Comparator.comparingDouble(Passage::height));
            int next = 0;
            for (int k = 0; k <= columns[c].length; k++) {
                // The space above node k, or below the last one.
                double above = k == 0 ? Math.min(top, y[columns[c][0]]) - 2.2 * radius : y[columns[c][k - 1]];
                double below = k == columns[c].length ? bottom + 2.2 * radius : y[columns[c][k]];
                int first = next;
                while (next < sorted.size() && (k == columns[c].length || sorted.get(next).height() < below)) {
                    next++;
                }
                pass(sorted.subList(first, next), above + (k == 0 ? 0 : CLEARANCE * radius),
                        below - (k == columns[c].length ? 0 : CLEARANCE * radius));
            }
        }
    }

    /** Moves lines into the space from one height to another, no farther than needed. */
    private void pass(List<Passage> passages, double from, double to) {
        if (passages.isEmpty()) {
            return;
        }
        double[] wanted = passages.stream().mapToDouble(Passage::height).toArray();
        // Always leaves some of the space, so that the lines can stay near where they want to be.
        double gap = Math.min(0.45 * radius, 0.6 * (to - from) / wanted.length);
        double[] heights = GenomeLayout.separate(wanted, gap, from, to);
        for (int i = 0; i < heights.length; i++) {
            passages.get(i).route.points[passages.get(i).index] = heights[i];
        }
    }

    /** Spreads the ends of the lines over the height of their nodes, so that lines side by side stay apart. */
    private void fanOut(List<Route> routes) {
        List<List<Passage>> starts = new ArrayList<>();
        List<List<Passage>> ends = new ArrayList<>();
        for (int i = 0; i < column.length; i++) {
            starts.add(new ArrayList<>());
            ends.add(new ArrayList<>());
        }
        for (Route route : routes) {
            if (route.step > 0) {
                starts.get(route.edge.source()).add(new Passage(route, 0));
                ends.get(route.edge.target()).add(new Passage(route, route.spans()));
            }
        }
        // All new heights depend on the old ones only.
        var moves = new ArrayList<Runnable>();
        starts.forEach(lines -> fanOut(lines, 1, moves));
        ends.forEach(lines -> fanOut(lines, -1, moves));
        moves.forEach(Runnable::run);
    }

    private void fanOut(List<Passage> lines, int neighbour, List<Runnable> moves) {
        lines.sort(Comparator.comparingDouble(line -> line.route.points[line.index + neighbour]));
        double gap = Math.min(0.4 * radius, 1.3 * radius / Math.max(1, lines.size() - 1));
        for (int i = 0; i < lines.size(); i++) {
            Passage line = lines.get(i);
            double moved = line.height() + (i - (lines.size() - 1) / 2.0) * gap;
            moves.add(() -> line.route.points[line.index] = moved);
        }
    }

    /** A smooth line through the points of a route. */
    private Path2D across(Route route) {
        Edge edge = route.edge;
        double[] points = route.points;
        int spans = route.spans();
        double dx = route.step * columnGap;
        double endSlope = 4 * route.arc / (spans * dx);
        var path = new Path2D.Double();
        path.moveTo(x[edge.source()], points[0]);
        double slope = limitSlope(edge.source(), column[edge.source()], points[0],
                (points[1] - points[0]) / dx + (spans == 1 ? endSlope : 0));
        for (int i = 1; i <= spans; i++) {
            double next = i < spans
                    ? limitSlope(-1, column[edge.source()] + i * route.step, points[i],
                            (points[i + 1] - points[i - 1]) / (2 * dx))
                    : limitSlope(edge.target(), column[edge.target()], points[i],
                            (points[i] - points[i - 1]) / dx - (spans == 1 ? endSlope : 0));
            double from = x[edge.source()] + (i - 1) * dx;
            path.curveTo(from + dx / 3, points[i - 1] + slope * dx / 3,
                    from + dx * 2 / 3, points[i] - next * dx / 3, from + dx, points[i]);
            slope = next;
        }
        return path;
    }

    /** Limits the slope of a line at a column, as a steep one would touch the next node above or below. */
    private double limitSlope(int own, int passed, double at, double slope) {
        double distance = Double.MAX_VALUE;
        for (int node : columns[passed]) {
            if (node != own) {
                distance = Math.min(distance, Math.abs(y[node] - at));
            }
        }
        double ratio = distance / (1.2 * radius);
        double limit = ratio <= 1 ? 0 : Math.sqrt(ratio * ratio - 1);
        return Math.clamp(slope, -limit, limit);
    }
}
