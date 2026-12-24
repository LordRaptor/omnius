package lu.unreal.omnius.training;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import lu.unreal.omnius.neat.SeededRandom;
import org.junit.jupiter.api.Test;

class SelectionsTest {
    private static final int DRAWS = 100_000;

    /** Checks how often each member is chosen. A probability of 0 or 1 must hold exactly. */
    private static void assertDistribution(double[] expected, Selection selection, double... scores) {
        var random = new SeededRandom(1);
        double[] frequencies = new double[scores.length];
        for (int i = 0; i < DRAWS; i++) {
            frequencies[selection.select(scores, random)] += 1.0 / DRAWS;
        }
        assertArrayEquals(expected, frequencies, 0.01);
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i] == 0, frequencies[i] == 0, "member " + i);
        }
    }

    @Test
    void topShareChoosesEvenlyAmongTheBest() {
        assertDistribution(new double[] {0.5, 0.5, 0, 0}, Selections.topShare(0.5), 9, 3, 2, 1);
        assertDistribution(new double[] {0.25, 0.25, 0.25, 0.25}, Selections.topShare(1), 9, 3, 2, 1);
    }

    @Test
    void topShareRoundsTheNumberOfParentsUp() {
        assertDistribution(new double[] {1, 0, 0, 0}, Selections.topShare(0.001), 4, 3, 2, 1);
        assertDistribution(new double[] {0.5, 0.5, 0, 0}, Selections.topShare(0.26), 4, 3, 2, 1);
    }

    @Test
    void topShareIsNotMisledByRoundingErrors() {
        // 0.07 * 100 is slightly more than 7 in floating point.
        var random = new SeededRandom(1);
        for (int i = 0; i < 1000; i++) {
            assertTrue(Selections.topShare(0.07).select(new double[100], random) < 7);
        }
    }

    @Test
    void tournamentPrefersTheBetterOnes() {
        // The best of two draws is member i if neither draw is better and not both are worse.
        assertDistribution(new double[] {7 / 16.0, 5 / 16.0, 3 / 16.0, 1 / 16.0}, Selections.tournament(2), 4, 3, 2, 1);
        assertDistribution(new double[] {0.25, 0.25, 0.25, 0.25}, Selections.tournament(1), 4, 3, 2, 1);
    }

    @Test
    void proportionalFollowsTheScores() {
        assertDistribution(new double[] {0.6, 0.3, 0.1, 0}, Selections.proportional(), 6, 3, 1, 0);
    }

    @Test
    void proportionalMeasuresNegativeScoresFromTheLowest() {
        assertDistribution(new double[] {0.75, 0.25, 0}, Selections.proportional(), 1, -3, -5);
    }

    @Test
    void proportionalTreatsEqualScoresEqually() {
        for (double score : new double[] {0, 7, -7}) {
            assertDistribution(new double[] {0.5, 0.5}, Selections.proportional(), score, score);
        }
    }

    @Test
    void proportionalWorksWithHugeScores() {
        double max = Double.MAX_VALUE;
        assertDistribution(new double[] {0.5, 0.5}, Selections.proportional(), max, max);
        assertDistribution(new double[] {2 / 3.0, 1 / 3.0, 0}, Selections.proportional(), max, 0, -max);
    }

    @Test
    void alwaysChooseTheOnlyCandidate() {
        for (Selection selection : List.of(Selections.topShare(0.2), Selections.tournament(3),
                Selections.proportional())) {
            for (double score : new double[] {5, 0, -5}) {
                assertDistribution(new double[] {1}, selection, score);
            }
        }
    }

    @Test
    void rejectInvalidArguments() {
        for (double share : new double[] {0, -0.1, 1.1, Double.NaN}) {
            var e = assertThrows(IllegalArgumentException.class, () -> Selections.topShare(share));
            assertTrue(e.getMessage().contains(String.valueOf(share)), e.getMessage());
        }
        var e = assertThrows(IllegalArgumentException.class, () -> Selections.tournament(0));
        assertTrue(e.getMessage().contains("0"), e.getMessage());
        for (Selection selection : List.of(Selections.topShare(0.2), Selections.tournament(3),
                Selections.proportional())) {
            assertThrows(IllegalArgumentException.class, () -> selection.select(new double[0], new SeededRandom(1)));
            assertThrows(IllegalArgumentException.class, () -> selection.select(null, new SeededRandom(1)));
        }
    }
}
