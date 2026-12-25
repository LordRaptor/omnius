package lu.unreal.omnius.viewer.internal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.geom.PathIterator;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.viewer.Networks;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Line;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

public class GenomeLayoutTest {
    private static Placement place(Genome genome) {
        return GenomeLayout.of(genome).place(60, 40, 740, 560);
    }

    /** {@return points along a line, about one per pixel} */
    public static List<double[]> points(Line line) {
        var points = new ArrayList<double[]>();
        for (PathIterator i = line.path().getPathIterator(null, 0.1); !i.isDone(); i.next()) {
            double[] point = new double[6];
            i.currentSegment(point);
            // Flattening leaves long straight pieces, so fill them in.
            if (!points.isEmpty()) {
                double[] last = points.getLast();
                int steps = (int) Math.hypot(point[0] - last[0], point[1] - last[1]);
                for (int k = 1; k < steps; k++) {
                    points.add(new double[] {last[0] + (point[0] - last[0]) * k / steps,
                        last[1] + (point[1] - last[1]) * k / steps});
                }
            }
            points.add(point);
        }
        return points;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void inputsAreLeftAndOutputsRightOfHiddenNodes(boolean memory) {
        Genome genome = Networks.evolved(new BrainKind(memory, 1), 4, 3, 12, 5);
        double[] x = place(genome).x();
        for (int i = 0; i < x.length; i++) {
            if (i <= 4) {
                assertEquals(60, x[i], 1e-9);
            } else if (i <= 7) {
                assertEquals(740, x[i], 1e-9);
            } else {
                assertTrue(x[i] > 61 && x[i] < 739, "hidden node at " + x[i]);
            }
        }
    }

    @Test
    void withoutLoopsEveryConnectionLeadsRight() {
        for (long seed = 1; seed <= 20; seed++) {
            Genome genome = Networks.evolved(BrainKind.withoutMemory(), 3, 2, 15, seed);
            assertTrue(place(genome).lines().stream().noneMatch(Line::loop), "seed " + seed);
        }
    }

    @Test
    void aLoopIsCutAtOneConnection() {
        // 0 is the input, 1 the bias, 2 the output; 3 -> 4 -> 5 -> 3 is the loop.
        Genome genome = Networks.of(1, 1, 3,
                new int[] {0, 3}, new int[] {3, 4}, new int[] {4, 5}, new int[] {5, 3}, new int[] {5, 2});
        Placement placement = place(genome);
        assertTrue(placement.x()[3] < placement.x()[4] && placement.x()[4] < placement.x()[5]);
        List<Line> loops = placement.lines().stream().filter(Line::loop).toList();
        assertEquals(1, loops.size());
        assertEquals(5, loops.getFirst().connection().source());
    }

    @Test
    void bothDirectionsBetweenTwoNodesAreApart() {
        for (int[][] pair : new int[][][] {{{4, 5}, {5, 4}}, {{2, 3}, {3, 2}}}) {
            Placement placement = place(Networks.of(1, 2, 2, pair));
            double[] first = middle(placement.lines().get(0));
            double[] second = middle(placement.lines().get(1));
            assertTrue(Math.hypot(first[0] - second[0], first[1] - second[1]) > 10);
        }
    }

    private static double[] middle(Line line) {
        List<double[]> points = points(line);
        return points.get(points.size() / 2);
    }

    @Test
    void aSelfConnectionLeavesItsNode() {
        Placement placement = place(Networks.of(1, 1, 1, new int[] {3, 3}));
        double farthest = points(placement.lines().getFirst()).stream()
                .mapToDouble(p -> Math.hypot(p[0] - placement.x()[3], p[1] - placement.y()[3])).max().orElseThrow();
        assertTrue(farthest > 2 * placement.radius());
    }

    @Test
    void crossingLinesAreUntangled() {
        // Each hidden node belongs to one input and the output at the same height, but the ids are in reverse.
        Genome genome = Networks.of(3, 4, 4, new int[] {0, 11}, new int[] {11, 4}, new int[] {1, 10}, new int[] {10, 5},
                new int[] {2, 9}, new int[] {9, 6}, new int[] {3, 8}, new int[] {8, 7});
        double[] y = place(genome).y();
        assertTrue(y[11] < y[10] && y[10] < y[9] && y[9] < y[8]);
    }

    @Test
    void nodesDoNotOverlap() {
        for (long seed = 1; seed <= 20; seed++) {
            for (boolean memory : new boolean[] {false, true}) {
                Placement placement = place(Networks.evolved(new BrainKind(memory, 1), 10, 5, 20, seed));
                double[] x = placement.x();
                double[] y = placement.y();
                assertTrue(placement.radius() >= 5, "radius " + placement.radius());
                for (int a = 0; a < x.length; a++) {
                    for (int b = 0; b < a; b++) {
                        assertTrue(Math.hypot(x[a] - x[b], y[a] - y[b]) > 2.5 * placement.radius(),
                                "nodes " + a + " and " + b + ", seed " + seed);
                    }
                }
            }
        }
    }

    @Test
    void linesGoAroundOtherNodes() {
        for (long seed = 1; seed <= 20; seed++) {
            for (boolean memory : new boolean[] {false, true}) {
                Genome genome = Networks.evolved(new BrainKind(memory, 1), 5, 3, 10, seed);
                Placement placement = place(genome);
                for (Line line : placement.lines()) {
                    for (int node = 0; node < placement.x().length; node++) {
                        // Without gaps in the ids, id and position are the same.
                        int id = genome.nodes().get(node).id();
                        if (id == line.connection().source() || id == line.connection().target()) {
                            continue;
                        }
                        double nodeX = placement.x()[node];
                        double nodeY = placement.y()[node];
                        double nearest = points(line).stream()
                                .mapToDouble(p -> Math.hypot(p[0] - nodeX, p[1] - nodeY)).min().orElseThrow();
                        assertTrue(nearest > placement.radius(), "seed " + seed + ", memory " + memory + ": "
                                + line.connection() + " passes node " + id + " at " + nearest + ", radius "
                                + placement.radius());
                    }
                }
            }
        }
    }

    @Test
    void theSameGenomeAlwaysGetsTheSameLayout() {
        Genome genome = Networks.evolved(BrainKind.withMemory(), 5, 3, 25, 9);
        Placement first = place(genome);
        Placement second = place(Genome.fromJson(genome.toJson()));
        assertArrayEquals(first.x(), second.x());
        assertArrayEquals(first.y(), second.y());
    }

    @Test
    void largeNetworksAreLaidOutQuickly() {
        Genome genome = Networks.evolved(BrainKind.withMemory(), 20, 10, 300, 1);
        Placement placement = assertTimeout(Duration.ofSeconds(5), () -> place(genome));
        for (double y : placement.y()) {
            assertTrue(y >= 40 - 1e-9 && y <= 560 + 1e-9);
        }
    }
}
