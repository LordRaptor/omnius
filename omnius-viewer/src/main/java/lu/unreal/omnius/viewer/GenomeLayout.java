package lu.unreal.omnius.viewer;

import java.awt.geom.Path2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;

/**
 * Where the nodes and connections of a genome are drawn. The same genome always gets the same layout.
 *
 * <p>Nodes stand in columns: the inputs and the bias in the first, the outputs in the last, and hidden nodes in
 * between, each to the right of the nodes that feed it. Connections that can't go to the right are the ones that
 * close a loop. Nodes are identified by their position in {@code genome.nodes()}.
 */
final class GenomeLayout {
    private static final int SWEEPS = 24;
    /** Limits the search for fewer crossings, so that large networks don't hold up the user interface. */
    private static final long SEARCH_LIMIT = 20_000_000;
    private static final double LARGEST_RADIUS = 13;
    /** The distance of a passing line from the centre of a node, in radii. */
    private static final double CLEARANCE = 1.6;

    /** A connection between two node positions. */
    private record Edge(ConnectionGene gene, int source, int target) { }

    /**
    * A connection as it is drawn. The line starts inside its source and ends inside its target.
     *
     * @param connection the gene
     * @param target the position of the target node
     * @param loop whether it leads back or sideways instead of to the right
     * @param path the line
     */
    record Line(ConnectionGene connection, int target, boolean loop, Path2D path) { }

    /**
     * The layout in a given area.
     *
     * @param radius the radius of the nodes
     * @param rowGap the smallest vertical distance between two inputs or two outputs
     * @param x the horizontal centre of each node
     * @param y the vertical centre of each node
     * @param lines the connections, in the order to draw them: disabled ones first, then from weak to strong, and those
     *        that close a loop last, so that nothing hides their direction
     */
    record Placement(double radius, double rowGap, double[] x, double[] y, List<Line> lines) { }

    private final int inputs;
    private final int outputs;
    private final List<Edge> edges = new ArrayList<>();
    private final int[] column;
    /** The nodes of each column, from top to bottom. */
    private final int[][] columns;
    /** The height of each node, from 0 at the top to 1 at the bottom. */
    private final double[] height;

    private GenomeLayout(Genome genome) {
        inputs = genome.inputs();
        outputs = genome.outputs();
        int size = genome.nodes().size();
        var positions = new HashMap<Integer, Integer>();
        for (int i = 0; i < size; i++) {
            positions.put(genome.nodes().get(i).id(), i);
        }
        for (ConnectionGene gene : genome.connections()) {
            edges.add(new Edge(gene, positions.get(gene.source()), positions.get(gene.target())));
        }
        column = new int[size];
        columns = assignColumns();
        height = new double[size];
        for (int[] nodes : columns) {
            spread(nodes, new double[nodes.length]);
        }
        arrange();
    }

    static GenomeLayout of(Genome genome) {
        return new GenomeLayout(genome);
    }

    private boolean isHidden(int node) {
        return node > inputs + outputs;
    }

    // Columns

    private int[][] assignColumns() {
        int size = column.length;
        int hidden = size - inputs - 1 - outputs;
        List<List<Integer>> sources = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            sources.add(new ArrayList<>());
        }
        for (Edge edge : edges) {
            if (isHidden(edge.source) && isHidden(edge.target)) {
                sources.get(edge.target).add(edge.source);
            }
        }
        // Without a limit, a network with many hidden nodes side by side would get one very crowded column.
        int limit = Math.max(6, (int) Math.ceil(Math.sqrt(hidden)));
        int[] count = new int[hidden + 1];
        int last = 0;
        for (int node : leftToRight()) {
            // Sources that come later in the order have no column yet, as the connection from them closes a loop.
            int place = 1;
            for (int source : sources.get(node)) {
                place = Math.max(place, column[source] + 1);
            }
            while (count[place] == limit) {
                place++;
            }
            count[place]++;
            column[node] = place;
            last = Math.max(last, place);
        }
        Arrays.fill(column, inputs + 1, inputs + 1 + outputs, last + 1);

        List<List<Integer>> members = new ArrayList<>();
        for (int i = 0; i < last + 2; i++) {
            members.add(new ArrayList<>());
        }
        for (int node = 0; node < size; node++) {
            members.get(column[node]).add(node);
        }
        return members.stream()
                .map(nodes -> nodes.stream().mapToInt(Integer::intValue).toArray())
                .toArray(int[][]::new);
    }

    /**
     * Orders the hidden nodes so that few connections lead backwards, and none if there are no loops: takes nodes
     * that nothing leads out of from the end and nodes that nothing leads into from the start. If only loops are
     * left, it cuts them at the node that gives more than it receives (the heuristic of Eades, Lin and Smyth).
     */
    private List<Integer> leftToRight() {
        int size = column.length;
        int first = inputs + 1 + outputs;
        int[] in = new int[size];
        int[] out = new int[size];
        int[] outside = new int[size];
        List<List<Edge>> touching = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            touching.add(new ArrayList<>());
        }
        for (Edge edge : edges) {
            if (isHidden(edge.source) && isHidden(edge.target)) {
                if (edge.source != edge.target) {
                    out[edge.source]++;
                    in[edge.target]++;
                    touching.get(edge.source).add(edge);
                    touching.get(edge.target).add(edge);
                }
            } else if (edge.source <= inputs && isHidden(edge.target)) {
                outside[edge.target] = 1;
            }
        }
        var start = new ArrayList<Integer>();
        var end = new ArrayDeque<Integer>();
        boolean[] taken = new boolean[size];
        for (int left = size - first; left > 0; left--) {
            int next = -1;
            for (int node = first; node < size; node++) {
                if (taken[node]) {
                    continue;
                }
                if (out[node] == 0 || in[node] == 0) {
                    next = node;
                    break;
                }
                // Between equals, a node that sees an input belongs further left.
                if (next < 0 || 2 * (out[node] - in[node]) + outside[node]
                        > 2 * (out[next] - in[next]) + outside[next]) {
                    next = node;
                }
            }
            if (out[next] == 0 && in[next] > 0) {
                end.addFirst(next);
            } else {
                start.add(next);
            }
            taken[next] = true;
            for (Edge edge : touching.get(next)) {
                if (edge.source == next) {
                    in[edge.target]--;
                } else {
                    out[edge.source]--;
                }
            }
        }
        start.addAll(end);
        return start;
    }

    // Order and height within the columns

    /** Moves hidden nodes close to their neighbours, in an order with few crossings. */
    private void arrange() {
        for (int sweep = 0; sweep < SWEEPS; sweep++) {
            settle(sweep % 2 == 0, true);
        }
        removeCrossings();
        for (int sweep = 0; sweep < 4; sweep++) {
            settle(sweep % 2 == 0, false);
        }
    }

    /** Moves every hidden node towards the average height of its neighbours, column by column. */
    private void settle(boolean rightwards, boolean reorder) {
        double[] sum = new double[height.length];
        double[] weight = new double[height.length];
        List<List<Edge>> touching = touchingEdges();
        for (int step = 1; step < columns.length - 1; step++) {
            int[] nodes = columns[rightwards ? step : columns.length - 1 - step];
            for (int node : nodes) {
                for (Edge edge : touching.get(node)) {
                    int other = edge.source == node ? edge.target : edge.source;
                    double share = 1.0 / Math.max(1, Math.abs(column[node] - column[other]));
                    sum[node] += share * height[other];
                    weight[node] += share;
                }
            }
            double[] wanted = new double[height.length];
            for (int node : nodes) {
                wanted[node] = weight[node] == 0 ? height[node] : sum[node] / weight[node];
            }
            if (reorder) {
                int[] sorted = Arrays.stream(nodes).boxed()
                        .sorted(Comparator.<Integer>comparingDouble(node -> wanted[node]).thenComparing(node -> node))
                        .mapToInt(Integer::intValue).toArray();
                System.arraycopy(sorted, 0, nodes, 0, nodes.length);
            }
            spread(nodes, Arrays.stream(nodes).mapToDouble(node -> wanted[node]).toArray());
        }
    }

    private List<List<Edge>> touchingEdges() {
        List<List<Edge>> touching = new ArrayList<>();
        for (int i = 0; i < height.length; i++) {
            touching.add(new ArrayList<>());
        }
        for (Edge edge : edges) {
            if (edge.source != edge.target) {
                touching.get(edge.source).add(edge);
                touching.get(edge.target).add(edge);
            }
        }
        return touching;
    }

    /** Places a column's nodes as close to the wanted heights as possible, in order and with enough distance. */
    private void spread(int[] nodes, double[] wanted) {
        int count = nodes.length;
        boolean outer = !isHidden(nodes[0]);
        if (outer) {
            double gap = count == 1 ? 0 : Math.min(0.5, 1.0 / (count - 1));
            for (int i = 0; i < count; i++) {
                height[nodes[i]] = 0.5 + (i - (count - 1) / 2.0) * gap;
            }
            return;
        }
        // The full distance would leave a full column no freedom to move.
        double gap = count == 1 ? 0 : Math.min(0.2, 0.85 / (count - 1));
        double[] placed = separate(wanted, gap, 0, 1);
        for (int i = 0; i < count; i++) {
            height[nodes[i]] = placed[i];
        }
    }

    /**
     * Moves values apart, as little as possible (by the sum of squares), without changing their order.
     *
     * @param wanted the values
     * @param gap the smallest distance between neighbours; all gaps together must fit between the limits
     * @param from the lower limit
     * @param to the upper limit
     */
    private static double[] separate(double[] wanted, double gap, double from, double to) {
        // Without the gaps, the values only have to rise. Averaging neighbours that don't gives the closest such row.
        int count = wanted.length;
        double[] mean = new double[count];
        int[] length = new int[count];
        int groups = 0;
        for (int i = 0; i < count; i++) {
            mean[groups] = wanted[i] - i * gap;
            length[groups++] = 1;
            while (groups > 1 && mean[groups - 2] > mean[groups - 1]) {
                groups--;
                int together = length[groups - 1] + length[groups];
                mean[groups - 1] = (mean[groups - 1] * length[groups - 1] + mean[groups] * length[groups]) / together;
                length[groups - 1] = together;
            }
        }
        double[] result = new double[count];
        double highest = Math.max(from, to - (count - 1) * gap);
        int i = 0;
        for (int group = 0; group < groups; group++) {
            double base = Math.clamp(mean[group], from, highest);
            for (int k = 0; k < length[group]; k++, i++) {
                result[i] = base + i * gap;
            }
        }
        return result;
    }

    /** Swaps nodes within a column for as long as that makes fewer lines cross. */
    private void removeCrossings() {
        long work = 0;
        boolean improved = true;
        while (improved) {
            improved = false;
            for (int c = 1; c < columns.length - 1; c++) {
                int[] nodes = columns[c];
                for (int a = 0; a < nodes.length; a++) {
                    for (int b = a + 1; b < nodes.length; b++) {
                        work += 2L * edges.size() * edges.size();
                        if (work > SEARCH_LIMIT) {
                            return;
                        }
                        int before = crossings(nodes[a], nodes[b]);
                        swap(nodes, a, b);
                        if (crossings(nodes[a], nodes[b]) < before) {
                            improved = true;
                        } else {
                            swap(nodes, a, b);
                        }
                    }
                }
            }
        }
    }

    private void swap(int[] nodes, int a, int b) {
        int node = nodes[a];
        nodes[a] = nodes[b];
        nodes[b] = node;
        double y = height[nodes[a]];
        height[nodes[a]] = height[nodes[b]];
        height[nodes[b]] = y;
    }

    /** Counts the crossings of lines that touch one of two nodes. */
    private int crossings(int first, int second) {
        int count = 0;
        for (int i = 0; i < edges.size(); i++) {
            Edge edge = edges.get(i);
            if (!touches(edge, first) && !touches(edge, second)) {
                continue;
            }
            for (int k = 0; k < edges.size(); k++) {
                Edge other = edges.get(k);
                boolean counted = k < i && (touches(other, first) || touches(other, second));
                if (!counted && cross(edge, other)) {
                    count++;
                }
            }
        }
        return count;
    }

    private static boolean touches(Edge edge, int node) {
        return edge.source == node || edge.target == node;
    }

    private boolean cross(Edge a, Edge b) {
        if (touches(a, b.source) || touches(a, b.target)) {
            return false;
        }
        return side(a, b.source) * side(a, b.target) < 0 && side(b, a.source) * side(b, a.target) < 0;
    }

    /** On which side of a line a node is, as the sign of the result. */
    private double side(Edge line, int node) {
        double dx = column[line.target] - column[line.source];
        double dy = height[line.target] - height[line.source];
        return Math.signum(dx * (height[node] - height[line.source]) - dy * (column[node] - column[line.source]));
    }

    // Placing in an area

    /**
     * Fits the layout into an area. Lines go around the nodes they pass.
     *
     * @param left the horizontal centre of the first column
     * @param top the vertical centre of the highest place for a node
     * @param right the horizontal centre of the last column
     * @param bottom the vertical centre of the lowest place for a node
     * @return the positions
     */
    Placement place(double left, double top, double right, double bottom) {
        return new Placer(left, top, right, bottom).place();
    }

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

    private final class Placer {
        private final double top;
        private final double bottom;
        private final double columnGap;
        private final double[] x;
        private final double[] y;
        private final double radius;
        private final double rowGap;

        Placer(double left, double top, double right, double bottom) {
            this.top = top;
            this.bottom = bottom;
            columnGap = (right - left) / (columns.length - 1);
            x = Arrays.stream(column).mapToDouble(c -> left + c * columnGap).toArray();
            y = Arrays.stream(height).map(h -> top + h * (bottom - top)).toArray();
            rowGap = Math.min(smallestGap(columns[0]), smallestGap(columns[columns.length - 1]));
            double gap = columnGap;
            for (int[] nodes : columns) {
                gap = Math.min(gap, smallestGap(nodes));
            }
            radius = Math.clamp(gap / 4, 1.5, LARGEST_RADIUS);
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
            for (Edge edge : edges) {
                if (column[edge.source] != column[edge.target]) {
                    routes.put(edge, route(edge));
                }
            }
            List<Route> ordered = edges.stream().filter(routes::containsKey).map(routes::get).toList();
            passNodes(ordered);
            fanOut(ordered);

            List<Line> lines = edges.stream()
                    .sorted(Comparator.comparing((Edge edge) -> edge.gene.enabled())
                            .thenComparing(this::closesLoop)
                            .thenComparingDouble(edge -> Math.abs(edge.gene.weight())))
                    .map(edge -> new Line(edge.gene, edge.target, closesLoop(edge), path(edge, routes.get(edge))))
                    .toList();
            return new Placement(radius, rowGap, x, y, lines);
        }

        private boolean closesLoop(Edge edge) {
            return column[edge.target] <= column[edge.source];
        }

        private Path2D path(Edge edge, Route route) {
            if (route != null) {
                return across(route);
            }
            return edge.source == edge.target ? ownLoop(edge.source) : sideways(edge);
        }

        /** A loop above the node. It ends on the side where no other arrowheads arrive. */
        private Path2D ownLoop(int node) {
            double side = (isHidden(node) ? 4.5 : -4.5) * radius;
            var path = new Path2D.Double();
            path.moveTo(x[node], y[node]);
            path.curveTo(x[node] + side, y[node] - 3.7 * radius, x[node] - side, y[node] - 3.7 * radius,
                    x[node], y[node]);
            return path;
        }

        /** An arc beside the column. The two directions differ, so that a pair of connections stays apart. */
        private Path2D sideways(Edge edge) {
            boolean down = y[edge.target] > y[edge.source];
            double bend = Math.clamp(columnGap * 0.4, 1.8 * radius, 5 * radius);
            // To the right of the outputs are their labels.
            if (!isHidden(edge.source)) {
                bend *= down ? -1 : -0.7;
            } else if (!down) {
                bend = -bend;
            }
            double control = x[edge.source] + bend * 4 / 3;
            // Ends at an angle, as most other lines arrive from the side.
            double lean = (y[edge.target] - y[edge.source]) * 0.2;
            var path = new Path2D.Double();
            path.moveTo(x[edge.source], y[edge.source]);
            path.curveTo(control, y[edge.source] + lean, control, y[edge.target] - lean,
                    x[edge.target], y[edge.target]);
            return path;
        }

        /** The direct way between two nodes in different columns, through the nodes in between. */
        private Route route(Edge edge) {
            int step = Integer.signum(column[edge.target] - column[edge.source]);
            int spans = Math.abs(column[edge.target] - column[edge.source]);
            double startY = y[edge.source];
            double endY = y[edge.target];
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
                    passages.get(column[route.edge.source] + i * route.step).add(new Passage(route, i));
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
            double[] heights = separate(wanted, Math.min(0.45 * radius, 0.6 * (to - from) / wanted.length), from, to);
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
                    starts.get(route.edge.source).add(new Passage(route, 0));
                    ends.get(route.edge.target).add(new Passage(route, route.spans()));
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
            path.moveTo(x[edge.source], points[0]);
            double slope = limitSlope(edge.source, column[edge.source], points[0],
                    (points[1] - points[0]) / dx + (spans == 1 ? endSlope : 0));
            for (int i = 1; i <= spans; i++) {
                double next = i < spans
                        ? limitSlope(-1, column[edge.source] + i * route.step, points[i],
                                (points[i + 1] - points[i - 1]) / (2 * dx))
                        : limitSlope(edge.target, column[edge.target], points[i],
                                (points[i] - points[i - 1]) / dx - (spans == 1 ? endSlope : 0));
                double from = x[edge.source] + (i - 1) * dx;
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
}
