package lu.unreal.omnius.ppo;

import java.util.random.RandomGenerator;
import lu.unreal.omnius.network.NetworkPass;

/**
 * Decides what to do with a {@link Policy}. It creates no objects while playing, and remembers nothing from one decision
 * to the next, so one player can serve many games.
 *
 * <p>Not thread-safe: each thread needs its own.
 */
public final class PolicyPlayer {
    private final Policy policy;
    private final NetworkPass pass;
    private final ActionDistribution distribution;
    private final double[] inputs;
    private final Action action;

    PolicyPlayer(Policy policy) {
        this.policy = policy;
        // A copy, so that nobody can change the policy through the pass.
        pass = new NetworkPass(policy.network());
        distribution = new ActionDistribution(policy.actions(), policy.logDeviations());
        inputs = new double[policy.inputs()];
        action = new Action(policy.actions());
    }

    /** {@return the policy that decides} */
    public Policy policy() {
        return policy;
    }

    /**
     * Returns the most likely action. The same observation always gives the same.
     *
     * @param observation what the player sees
     * @return the action, which the next decision overwrites
     * @throws IllegalArgumentException if the observation has the wrong size or a number beyond 1e100
     */
    public Action best(double[] observation) {
        return best(observation, null);
    }

    /**
     * Returns the most likely action among those that are possible.
     *
     * @param observation what the player sees
     * @param possible which options can be chosen, those of all choices one after the other, with at least one for each
     *        choice; {@code null} for all
     * @return the action, which the next decision overwrites
     * @throws IllegalArgumentException if an argument has the wrong size or isn't valid
     */
    public Action best(double[] observation, boolean[] possible) {
        look(observation, possible);
        distribution.best(action);
        return action;
    }

    /**
     * Draws an action, each as often as the policy finds it promising. That is how the policy played while it learned.
     *
     * @param observation what the player sees
     * @param random decides
     * @return the action, which the next decision overwrites
     * @throws IllegalArgumentException if the observation has the wrong size or a number beyond 1e100
     */
    public Action sample(double[] observation, RandomGenerator random) {
        return sample(observation, null, random);
    }

    /**
     * Draws an action among those that are possible.
     *
     * @param observation what the player sees
     * @param possible which options can be chosen, those of all choices one after the other, with at least one for each
     *        choice; {@code null} for all
     * @param random decides
     * @return the action, which the next decision overwrites
     * @throws IllegalArgumentException if an argument has the wrong size or isn't valid
     */
    public Action sample(double[] observation, boolean[] possible, RandomGenerator random) {
        look(observation, possible);
        distribution.sample(random, action);
        return action;
    }

    private void look(double[] observation, boolean[] possible) {
        Checks.observation(observation, inputs.length);
        Checks.mask(possible, policy.actions());
        double[] seen = observation;
        if (policy.statistics() != null) {
            policy.statistics().normalize(observation, inputs);
            seen = inputs;
        }
        distribution.set(pass.forward(seen), possible);
    }

    /**
     * Returns how likely an option was in the last decision.
     *
     * @param choice which of the choices, starting with 0
     * @param option the option, starting with 0
     * @return its probability
     * @throws IndexOutOfBoundsException if there is no such option
     */
    public double probability(int choice, int option) {
        return distribution.probability(choice, option);
    }

    /**
     * Returns the most likely number for a continuous value in the last decision.
     *
     * @param index which of the values, starting with 0
     * @return the mean of its distribution
     * @throws IndexOutOfBoundsException if there is no such value
     */
    public double mean(int index) {
        return distribution.mean(index);
    }

    /**
     * Returns how far a continuous value is drawn from its mean, usually.
     *
     * @param index which of the values, starting with 0
     * @return the standard deviation of its distribution, the same in all decisions
     * @throws IndexOutOfBoundsException if there is no such value
     */
    public double deviation(int index) {
        return distribution.deviation(index);
    }

    /**
     * Returns the network of this player with the values of its nodes in the last decision, for example to show it.
     *
     * @return always the same object
     */
    public NetworkPass pass() {
        return pass;
    }
}
