package lu.unreal.omnius.examples.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * The tasks, each in two levels of difficulty.
 *
 * <p>In recall there is one signal, left or right, then a wait, then the question: which side was it? In counting
 * there are several signals with up to 3 empty ticks between two of them, and the question follows directly after
 * the last: which side had more? Ticks without a signal have a little noise on both signal inputs.
 */
enum Level {
    SHORT_RECALL("recall, short", 1, 5, 10),
    LONG_RECALL("recall, long", 1, 100, 200),
    SHORT_COUNTING("counting, short", 3, 0, 3),
    LONG_COUNTING("counting, long", 7, 0, 3);

    private static final double NOISE = 0.1;
    private static final int QUESTION_TICKS = 3;

    private final String label;
    private final int signals;
    /** The number of empty ticks after a signal: before the question in recall, before the next one in counting. */
    private final int leastWait;
    private final int mostWait;

    Level(String label, int signals, int leastWait, int mostWait) {
        this.label = label;
        this.signals = signals;
        this.leastWait = leastWait;
        this.mostWait = mostWait;
    }

    String label() {
        return label;
    }

    /** Whether there is just one signal to remember, not several to count. */
    private boolean isRecall() {
        return signals == 1;
    }

    /** Draws new cases, half of them with each answer. */
    List<Case> cases(int count, RandomGenerator random) {
        if (count % 2 != 0) {
            throw new IllegalArgumentException("the number of cases must be even: " + count);
        }
        var cases = new ArrayList<Case>(count);
        for (int i = 0; i < count; i++) {
            cases.add(draw(i % 2 == 1, random));
        }
        return cases;
    }

    private Case draw(boolean right, RandomGenerator random) {
        boolean[] sides = sides(right, random);
        var ticks = new ArrayList<double[]>();
        for (int i = 0; i < sides.length; i++) {
            ticks.add(sides[i] ? new double[] {0, 1, 0} : new double[] {1, 0, 0});
            // The last signal of a counting task has no wait: the question follows directly.
            if (isRecall() || i < sides.length - 1) {
                for (int wait = random.nextInt(leastWait, mostWait + 1); wait > 0; wait--) {
                    ticks.add(silence(0, random));
                }
            }
        }
        for (int i = 0; i < QUESTION_TICKS; i++) {
            ticks.add(silence(1, random));
        }
        return new Case(ticks.toArray(double[][]::new), right);
    }

    /** The side of each signal, true for right. There is an odd number of them, so one side has the majority. */
    private boolean[] sides(boolean right, RandomGenerator random) {
        var sides = new boolean[signals];
        int rights = 0;
        for (int i = 0; i < signals; i++) {
            sides[i] = random.nextBoolean();
            rights += sides[i] ? 1 : 0;
        }
        // Mirroring all of them turns the majority around and leaves every side equally likely.
        if (rights > signals / 2 != right) {
            for (int i = 0; i < signals; i++) {
                sides[i] = !sides[i];
            }
        }
        return sides;
    }

    private static double[] silence(double answerNow, RandomGenerator random) {
        return new double[] {random.nextDouble(-NOISE, NOISE), random.nextDouble(-NOISE, NOISE), answerNow};
    }
}
