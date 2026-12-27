package lu.unreal.omnius.viewer.internal;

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
public final class GenomeLayout {
    private static final int SWEEPS = 24;
    /** Limits the search for fewer crossings, so that large networks don't hold up the user interface. */
    private static final long SEARCH_LIMIT = 20_000_000;

    /** A connection between two node positions. */
    record Edge(ConnectionGene gene, int source, int target) { }

    /**
     * A connection as it is drawn. The line starts inside its source and ends inside its target.
     *
     * @param connection the gene
     * @param loop whether it leads back or sideways instead of to the right
     * @param path the line
     */
    public record Line(ConnectionGene connection, boolean loop, Path2D path) { }

    /**
     * The layout in a given area.
     *
     * @param radius the radius of the nodes
     * @param rowGap the smallest vertical distance between two inputs or two outputs
     * @param x the horizontal centre of each node, or NaN if it is left out
     * @param y the vertical centre of each node, or NaN if it is left out
     * @param lines the connections, in the order to draw them: disabled ones first, then from weak to strong, and those
     *        that close a loop last
     */
    public record Placement(double radius, double rowGap, double[] x, double[] y, List<Line> lines) { }

    private final int inputs;
    private final int outputs;
    /** Whether each node is left out of the picture. Only inputs can be. */
    private final boolean[] leftOut;
    final List<Edge> edges = new ArrayList<>();
    final int[] column;
    /** The nodes of each column, from top to bottom. */
    final int[][] columns;
    /** The height of each node, from 0 at the top to 1 at the bottom, or NaN if it is left out. */
    final double[] height;

    private GenomeLayout(Genome genome, boolean withUnusedInputs, boolean withDisabled) {
        inputs = genome.inputs();
        outputs = genome.outputs();
        int size = genome.nodes().size();
        var positions = new HashMap<Integer, Integer>();
        for (int i = 0; i < size; i++) {
            positions.put(genome.nodes().get(i).id(), i);
        }
        leftOut = new boolean[size];
        Arrays.fill(leftOut, 0, inputs, !withUnusedInputs);
        for (ConnectionGene gene : genome.connections()) {
            if (gene.enabled() || withDisabled) {
                leftOut[positions.get(gene.source())] = false;
            }
        }
        for (ConnectionGene gene : genome.connections()) {
            int source = positions.get(gene.source());
            if (!leftOut[source]) {
                edges.add(new Edge(gene, source, positions.get(gene.target())));
            }
        }
        column = new int[size];
        columns = assignColumns();
        height = new double[size];
        Arrays.fill(height, Double.NaN);
        for (int[] nodes : columns) {
            spread(nodes, new double[nodes.length]);
        }
        arrange();
    }

    static GenomeLayout of(Genome genome) {
        return new GenomeLayout(genome, true, true);
    }

    /**
     * Leaves out the inputs that no visible connection leads out of.
     *
     * @param genome the genome
     * @param withDisabled whether disabled connections are visible
     * @return the layout of the rest
     */
    static GenomeLayout withoutUnusedInputs(Genome genome, boolean withDisabled) {
        return new GenomeLayout(genome, false, withDisabled);
    }

    boolean isLeftOut(int node) {
        return leftOut[node];
    }

    boolean isHidden(int node) {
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
            if (!leftOut[node]) {
                members.get(column[node]).add(node);
            }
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
    static double[] separate(double[] wanted, double gap, double from, double to) {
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
     * Fits the layout into an area of a component. Lines go around the nodes they pass.
     *
     * @param left the horizontal centre of the first column
     * @param top the vertical centre of the highest place for a node
     * @param right the horizontal centre of the last column
     * @param bottom the vertical centre of the lowest place for a node
     * @return the positions
     */
    Placement place(double left, double top, double right, double bottom) {
        return new Placer(this, left, top, right, bottom).place();
    }
}
