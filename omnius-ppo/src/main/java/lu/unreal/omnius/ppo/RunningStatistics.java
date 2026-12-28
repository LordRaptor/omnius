package lu.unreal.omnius.ppo;

import java.util.Arrays;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * The average and variance of each of several numbers, over everything they have been so far. The variance starts at 1,
 * with so little weight that it only matters while there is nothing else, but it is never 0.
 */
final class RunningStatistics {
    private static final double LIMIT = 10;
    /** How many values the variance at the start counts as. */
    private static final double START_WEIGHT = 1e-4;

    private long count;
    private final double[] averages;
    /** The sums of the squared distances from the average. */
    private final double[] squares;

    RunningStatistics(int size) {
        this(0, new double[size], new double[size]);
    }

    private RunningStatistics(long count, double[] averages, double[] squares) {
        this.count = count;
        this.averages = averages;
        this.squares = squares;
    }

    void add(double[] values) {
        count++;
        for (int i = 0; i < averages.length; i++) {
            add(i, values[i]);
        }
    }

    /** Adds a value to statistics of a single number. */
    void add(double value) {
        count++;
        add(0, value);
    }

    private void add(int i, double value) {
        double distance = value - averages[i];
        averages[i] += distance / count;
        squares[i] += distance * (value - averages[i]);
    }

    /** Writes the values, with an average of 0 and a deviation of 1, to the result. */
    void normalize(double[] values, double[] result) {
        for (int i = 0; i < averages.length; i++) {
            result[i] = Math.clamp((values[i] - averages[i]) / deviation(i), -LIMIT, LIMIT);
        }
    }

    /** {@return the value divided by the deviation} */
    double scale(double value) {
        return Math.clamp(value / deviation(0), -LIMIT, LIMIT);
    }

    private double deviation(int i) {
        return Math.sqrt((squares[i] + START_WEIGHT) / (count + START_WEIGHT));
    }

    int size() {
        return averages.length;
    }

    RunningStatistics copy() {
        return new RunningStatistics(count, averages.clone(), squares.clone());
    }

    void write(SaveWriter out) {
        out.longText("count", count);
        out.numbers("averages", averages);
        out.numbers("squares", squares);
    }

    static RunningStatistics read(SavedObject saved, int size) {
        long count = saved.longText("count");
        double[] averages = saved.numbers("averages");
        double[] squares = saved.numbers("squares");
        if (count < 0 || count > Long.MAX_VALUE / 2 || averages.length != size || squares.length != size
                || Arrays.stream(squares).anyMatch(square -> square < 0)) {
            throw saved.invalid("statistics must have a count of at least 0 that isn't absurdly large, and " + size
                    + " averages and squares, no square below 0");
        }
        return new RunningStatistics(count, averages, squares);
    }
}
