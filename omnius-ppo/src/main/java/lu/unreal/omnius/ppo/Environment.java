package lu.unreal.omnius.ppo;

import java.util.random.RandomGenerator;

/**
 * A game that an {@link EnvironmentTrainer} plays again and again, with one player that learns. If that doesn't fit your
 * game, run it yourself and call {@link Ppo} directly.
 *
 * <p>Every world has its own environment. Several threads may run different ones at the same time, so they must not share
 * anything that changes.
 */
public interface Environment {
    /**
     * Starts a new game.
     *
     * @param random for everything in this game that depends on luck, also after this call; no other game uses it
     * @param observation what the player sees at first goes in here
     */
    void reset(RandomGenerator random, double[] observation);

    /**
     * Plays one step.
     *
     * @param action what the player does
     * @param observation what the player sees after the step goes in here, also if the game doesn't go on. It still has
     *        what was there before
     * @return what the step brought
     */
    StepResult step(Action action, double[] observation);

    /**
     * Says what the player can do now. Without this method, everything is possible at every time.
     *
     * @param possible has {@code true} for each option of all choices, one after the other; set those to {@code false}
     *        that are not possible, but leave at least one of each choice
     */
    default void restrict(boolean[] possible) {
    }
}
