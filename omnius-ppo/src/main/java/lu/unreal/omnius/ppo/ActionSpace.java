package lu.unreal.omnius.ppo;

import java.util.Arrays;
import java.util.List;

/**
 * What is decided in every step: any number of choices between options, any number of continuous values, or both. All of
 * them are decided independently of each other, given the observation.
 *
 * <p>For example, {@code choices(3, 2)} could be to turn left, not at all or right, and to fire or not.
 *
 * @param options for each choice, how many options it has, at least 2
 * @param continuousValues the number of continuous values, at least 0
 */
public record ActionSpace(List<Integer> options, int continuousValues) {
    private static final int MOST_OUTPUTS = 1_000_000;

    /** Checks and copies the values. */
    public ActionSpace {
        if (options == null || options.stream().anyMatch(count -> count == null || count < 2)) {
            throw new IllegalArgumentException("every choice must have at least 2 options: " + options);
        }
        if (continuousValues < 0) {
            throw new IllegalArgumentException("continuousValues must be at least 0: " + continuousValues);
        }
        if (options.isEmpty() && continuousValues == 0) {
            throw new IllegalArgumentException("there must be at least one choice or continuous value");
        }
        options = List.copyOf(options);
        long outputs = options.stream().mapToLong(count -> count).sum() + continuousValues;
        if (outputs > MOST_OUTPUTS) {
            throw new IllegalArgumentException("there must be at most " + MOST_OUTPUTS
                    + " options and continuous values together: " + outputs);
        }
    }

    /**
     * Creates a space of choices.
     *
     * @param options for each choice, how many options it has, at least 2
     * @return the space
     * @throws IllegalArgumentException if there is no choice or one has fewer than 2 options
     */
    public static ActionSpace choices(int... options) {
        return mixed(options, 0);
    }

    /**
     * Creates a space of continuous values, such as how far to turn a wheel. They have no limits, so clamp them to what
     * your game allows. Networks learn best if usual values are about -1 to 1.
     *
     * @param values the number of values, at least 1
     * @return the space
     * @throws IllegalArgumentException if there is none
     */
    public static ActionSpace continuous(int values) {
        return mixed(new int[0], values);
    }

    /**
     * Creates a space of both.
     *
     * @param options for each choice, how many options it has, at least 2
     * @param continuousValues the number of continuous values
     * @return the space
     * @throws IllegalArgumentException if a number is too small
     */
    public static ActionSpace mixed(int[] options, int continuousValues) {
        if (options == null) {
            throw new IllegalArgumentException("options must not be null");
        }
        return new ActionSpace(Arrays.stream(options).boxed().toList(), continuousValues);
    }

    /** {@return the number of options of all choices together, which is the length of a mask} */
    public int totalOptions() {
        return options.stream().mapToInt(count -> count).sum();
    }

    /** {@return the number of outputs a policy network needs: one for each option, then one for each continuous value} */
    public int outputs() {
        return totalOptions() + continuousValues;
    }
}
