package lu.unreal.omnius.training;

import java.util.random.RandomGenerator;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/** The built-in ways to choose parents. */
public final class Selections {
    private Selections() {
    }

    /**
     * Only the best members become parents, each equally likely.
     *
     * @param share how many of the members that is, more than 0 and at most 1; the number is rounded up, so there is
     *        always at least one
     * @return the selection
     * @throws IllegalArgumentException if the share is out of range
     */
    public static Selection topShare(double share) {
        return new TopShare(share);
    }

    /**
     * Draws some members at random, and the best of them becomes the parent. The same member may be drawn more than
     * once.
     *
     * @param size how many members are drawn, at least 1; the more, the better the parents
     * @return the selection
     * @throws IllegalArgumentException if the size is less than 1
     */
    public static Selection tournament(int size) {
        return new Tournament(size);
    }

    /**
     * Every member can become a parent, with a probability in proportion to its score. If there are negative scores,
     * the lowest one is subtracted from all scores first. If all scores are equal, all members are equally likely.
     *
     * @return the selection
     */
    public static Selection proportional() {
        return new Proportional();
    }

    /** How a selection is called in a saved document. */
    private enum Type {
        TOP_SHARE, TOURNAMENT, PROPORTIONAL,
        /** Not one of this class. It is code, so it can't be saved. */
        CUSTOM
    }

    static void write(SaveWriter out, Selection selection) {
        switch (selection) {
            case TopShare(double share) -> {
                out.constant("type", Type.TOP_SHARE);
                out.number("share", share);
            }
            case Tournament(int size) -> {
                out.constant("type", Type.TOURNAMENT);
                out.integer("size", size);
            }
            case Proportional() -> out.constant("type", Type.PROPORTIONAL);
            default -> out.constant("type", Type.CUSTOM);
        }
    }

    /**
     * Reads what {@link #write} wrote.
     *
     * @param replacement is returned instead if the document is valid; if it is {@code null}, a custom selection fails
     */
    static Selection read(SavedObject saved, Selection replacement) {
        Selection selection = switch (saved.constant("type", Type.class)) {
            case TOP_SHARE -> topShare(saved.number("share"));
            case TOURNAMENT -> tournament(saved.integer("size"));
            case PROPORTIONAL -> proportional();
            case CUSTOM -> null;
        };
        if (selection == null && replacement == null) {
            throw saved.invalid("the trainer used a selection of its own, which can't be saved; "
                    + "load it with Trainer.fromJson(json, selection) and pass that selection again");
        }
        return replacement != null ? replacement : selection;
    }

    private static int count(double[] scores) {
        if (scores == null || scores.length == 0) {
            throw new IllegalArgumentException("scores must have at least one value: "
                    + (scores == null ? "null" : "it is empty"));
        }
        return scores.length;
    }

    /** See {@link #topShare}. */
    record TopShare(double share) implements Selection {
        /** Keeps rounding errors, as in 0.07 * 100, from counting as one more member. */
        private static final double TOLERANCE = 1e-9;

        TopShare {
            if (!(share > 0 && share <= 1)) {
                throw new IllegalArgumentException("share must be more than 0 and at most 1: " + share);
            }
        }

        @Override
        public int select(double[] scores, RandomGenerator random) {
            int parents = (int) Math.ceil(share * count(scores) - TOLERANCE);
            return random.nextInt(Math.max(1, parents));
        }
    }

    /** See {@link #tournament}. */
    record Tournament(int size) implements Selection {
        Tournament {
            if (size < 1) {
                throw new IllegalArgumentException("size must be at least 1: " + size);
            }
        }

        @Override
        public int select(double[] scores, RandomGenerator random) {
            int count = count(scores);
            int best = random.nextInt(count);
            for (int i = 1; i < size; i++) {
                best = Math.min(best, random.nextInt(count));
            }
            return best;
        }
    }

    /** See {@link #proportional}. */
    record Proportional() implements Selection {
        @Override
        public int select(double[] scores, RandomGenerator random) {
            int count = count(scores);
            double base = Math.min(0, scores[count - 1]);
            double highest = weight(scores[0], base);
            if (highest == 0) {
                return random.nextInt(count);
            }
            // Weights are divided by the highest one, so that huge scores can't add up to infinity.
            double total = 0;
            for (double score : scores) {
                total += weight(score, base) / highest;
            }
            double drawn = random.nextDouble() * total;
            double sum = 0;
            int chosen = -1;
            do {
                chosen++;
                sum += weight(scores[chosen], base) / highest;
            } while (drawn >= sum && chosen < count - 1);
            return chosen;
        }

        /** Half the distance from the base, as the full one can be too large for a double. */
        private static double weight(double score, double base) {
            return score / 2 - base / 2;
        }
    }
}
