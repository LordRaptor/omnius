package lu.unreal.omnius.ppo;

/**
 * What was decided in one step. The object is used again for the next decision, so read or copy what you need before.
 */
public final class Action {
    final int[] choices;
    final double[] values;

    Action(ActionSpace space) {
        choices = new int[space.options().size()];
        values = new double[space.continuousValues()];
    }

    /**
     * Returns the option that was chosen.
     *
     * @param choice which of the choices, starting with 0
     * @return the option, starting with 0
     * @throws IndexOutOfBoundsException if there is no such choice
     */
    public int choice(int choice) {
        return choices[choice];
    }

    /**
     * Returns a continuous value. It has no limits.
     *
     * @param index which of the values, starting with 0
     * @return the value
     * @throws IndexOutOfBoundsException if there is no such value
     */
    public double value(int index) {
        return values[index];
    }
}
