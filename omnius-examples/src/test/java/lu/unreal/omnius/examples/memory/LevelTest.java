package lu.unreal.omnius.examples.memory;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import lu.unreal.omnius.neat.SeededRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class LevelTest {
    @ParameterizedTest
    @EnumSource(Level.class)
    void halfOfTheCasesHaveEachAnswer(Level level) {
        assertEquals(100, cases(level).stream().filter(Case::right).count());
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theQuestionIsInExactlyTheLastThreeTicks(Level level) {
        for (Case test : cases(level)) {
            double[][] inputs = test.inputs();
            for (int tick = 0; tick < inputs.length; tick++) {
                assertEquals(3, inputs[tick].length);
                assertEquals(tick < inputs.length - 3 ? 0 : 1, inputs[tick][2]);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theSignalsHaveTheRightNumberAndMajority(Level level) {
        int expected = switch (level) {
            case SHORT_RECALL, LONG_RECALL -> 1;
            case SHORT_COUNTING -> 3;
            case LONG_COUNTING -> 7;
        };
        for (Case test : cases(level)) {
            int left = 0;
            int right = 0;
            for (double[] tick : test.inputs()) {
                if (isSignal(tick)) {
                    // The other side is silent, without noise.
                    assertEquals(1, tick[0] + tick[1]);
                    left += (int) tick[0];
                    right += (int) tick[1];
                }
            }
            assertEquals(expected, left + right);
            assertEquals(test.right(), right > left);
        }
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theOtherTicksHaveSmallNoise(Level level) {
        double largestLeft = 0;
        double largestRight = 0;
        for (Case test : cases(level)) {
            for (double[] tick : test.inputs()) {
                if (!isSignal(tick)) {
                    assertTrue(Math.abs(tick[0]) <= 0.1 && Math.abs(tick[1]) <= 0.1);
                    largestLeft = Math.max(largestLeft, Math.abs(tick[0]));
                    largestRight = Math.max(largestRight, Math.abs(tick[1]));
                }
            }
        }
        assertTrue(largestLeft > 0);
        assertTrue(largestRight > 0);
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theWaitsBetweenTheSignalsHaveTheRightLengths(Level level) {
        // A recall case has one wait, between the signal and the question. A counting case has its waits between
        // the signals, and the question follows directly after the last one.
        var waits = new TreeSet<Integer>();
        for (Case test : cases(level)) {
            List<Integer> signals = signalTicks(test);
            int question = test.inputs().length - 3;
            assertEquals(0, signals.getFirst());
            switch (level) {
                case SHORT_RECALL, LONG_RECALL -> waits.add(question - 1);
                case SHORT_COUNTING, LONG_COUNTING -> {
                    assertEquals(question - 1, signals.getLast());
                    for (int i = 1; i < signals.size(); i++) {
                        waits.add(signals.get(i) - signals.get(i - 1) - 1);
                    }
                }
            }
        }
        // All of them are in the range, and both of its ends occur.
        int least = switch (level) {
            case SHORT_RECALL -> 5;
            case LONG_RECALL -> 100;
            case SHORT_COUNTING, LONG_COUNTING -> 0;
        };
        int most = switch (level) {
            case SHORT_RECALL -> 10;
            case LONG_RECALL -> 200;
            case SHORT_COUNTING, LONG_COUNTING -> 3;
        };
        assertEquals(least, waits.first());
        assertEquals(most, waits.last());
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theNumberOfTicksIsInRange(Level level) {
        for (Case test : cases(level)) {
            int ticks = test.inputs().length;
            switch (level) {
                case SHORT_RECALL -> assertBetween(9, 14, ticks);
                case LONG_RECALL -> assertBetween(104, 204, ticks);
                case SHORT_COUNTING -> assertBetween(6, 12, ticks);
                case LONG_COUNTING -> assertBetween(10, 28, ticks);
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Level.class)
    void theSameRandomStateGivesTheSameCases(Level level) {
        List<Case> first = cases(level);
        List<Case> second = cases(level);
        for (int i = 0; i < first.size(); i++) {
            assertEquals(first.get(i).right(), second.get(i).right());
            assertArrayEquals(first.get(i).inputs(), second.get(i).inputs());
        }
    }

    @Test
    void rejectsAnOddNumberOfCases() {
        var problem = assertThrows(IllegalArgumentException.class,
                () -> Level.SHORT_RECALL.cases(3, new SeededRandom(1)));
        assertTrue(problem.getMessage().contains("3"), problem::getMessage);
    }

    @Test
    void theLevelsHaveLabels() {
        assertEquals("recall, short", Level.SHORT_RECALL.label());
        assertEquals("recall, long", Level.LONG_RECALL.label());
        assertEquals("counting, short", Level.SHORT_COUNTING.label());
        assertEquals("counting, long", Level.LONG_COUNTING.label());
    }

    private static List<Case> cases(Level level) {
        return level.cases(200, new SeededRandom(1));
    }

    private static boolean isSignal(double[] tick) {
        return tick[0] == 1 || tick[1] == 1;
    }

    private static List<Integer> signalTicks(Case test) {
        var ticks = new ArrayList<Integer>();
        for (int tick = 0; tick < test.inputs().length; tick++) {
            if (isSignal(test.inputs()[tick])) {
                ticks.add(tick);
            }
        }
        return ticks;
    }

    private static void assertBetween(int least, int most, int value) {
        assertTrue(value >= least && value <= most, () -> value + " is not in " + least + ".." + most);
    }
}
