package lu.unreal.omnius.ppo;

import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * A setting that can change while learning: it goes from one value to another in even steps and then stays there.
 *
 * @param from the value in the first round, at least 0
 * @param to the value after that many rounds, at least 0
 * @param rounds after how many rounds it is reached; 0 for a value that never changes
 */
public record Schedule(double from, double to, int rounds) {
    /** Checks the values. */
    public Schedule {
        if (!(from >= 0 && from < Double.POSITIVE_INFINITY && to >= 0 && to < Double.POSITIVE_INFINITY)) {
            throw new IllegalArgumentException("a schedule must have finite values of at least 0: " + from + " to " + to);
        }
        if (rounds < 0 || rounds == 0 && from != to) {
            throw new IllegalArgumentException("rounds must be at least 1 if the value changes: " + rounds);
        }
    }

    /**
     * Creates a value that never changes.
     *
     * @param value the value
     * @return the schedule
     */
    public static Schedule constant(double value) {
        return new Schedule(value, value, 0);
    }

    /**
     * Creates a value that changes evenly.
     *
     * @param from the value in the first round
     * @param to the value after that many rounds, and in all later ones
     * @param rounds the number of rounds, at least 1
     * @return the schedule
     */
    public static Schedule linear(double from, double to, int rounds) {
        return new Schedule(from, to, rounds);
    }

    /**
     * Returns the value in a round.
     *
     * @param round the number of the round, starting with 0
     * @return the value
     */
    public double at(int round) {
        return round >= rounds ? to : from + (to - from) * round / rounds;
    }

    static Schedule read(SavedObject saved) {
        return new Schedule(saved.number("from"), saved.number("to"), saved.integer("rounds"));
    }

    void write(SaveWriter out) {
        out.number("from", from);
        out.number("to", to);
        out.integer("rounds", rounds);
    }
}
