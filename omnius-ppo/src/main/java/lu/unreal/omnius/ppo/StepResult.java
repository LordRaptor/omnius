package lu.unreal.omnius.ppo;

/**
 * What one step of an {@link Environment} brought.
 *
 * @param reward how good it was
 * @param end whether the game goes on
 */
public record StepResult(double reward, StepEnd end) {
    /**
     * Creates the result of a step after which the game goes on.
     *
     * @param reward how good it was
     * @return the result
     */
    public static StepResult running(double reward) {
        return new StepResult(reward, StepEnd.RUNNING);
    }

    /**
     * Creates the result of a step that ended the game.
     *
     * @param reward how good it was
     * @return the result
     */
    public static StepResult ended(double reward) {
        return new StepResult(reward, StepEnd.ENDED);
    }

    /**
     * Creates the result of a step after which the game was stopped, although it could have gone on.
     *
     * @param reward how good it was
     * @return the result
     */
    public static StepResult cutOff(double reward) {
        return new StepResult(reward, StepEnd.CUT_OFF);
    }
}
