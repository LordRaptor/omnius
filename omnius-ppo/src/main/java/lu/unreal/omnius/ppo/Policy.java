package lu.unreal.omnius.ppo;

import java.util.Arrays;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.network.Network;

/**
 * What a {@link Ppo} has learned: which actions to take, given an observation. It never changes, can be saved on its own,
 * and has everything needed to play. {@link #newPlayer} plays with it.
 *
 * <p>Any number of threads can share a policy.
 */
public final class Policy {
    private static final String FORMAT = "omnius-policy";
    private static final int VERSION = 1;

    private final ActionSpace actions;
    private final Network network;
    private final double[] logDeviations;
    /** Normalises the observations, or {@code null}. */
    private final RunningStatistics statistics;

    /** Takes the objects as they are, so nothing else may change them. */
    Policy(ActionSpace actions, Network network, double[] logDeviations, RunningStatistics statistics) {
        this.actions = actions;
        this.network = network;
        this.logDeviations = logDeviations;
        this.statistics = statistics;
    }

    /** {@return how many numbers an observation has} */
    public int inputs() {
        return network.shape().inputs();
    }

    /** {@return what is decided in every step} */
    public ActionSpace actions() {
        return actions;
    }

    /**
     * Returns the network that decides. It has an output for each option of the choices, then one for each continuous
     * value, which is its mean.
     *
     * @return a copy
     */
    public Network network() {
        return network.copy();
    }

    /** {@return whether observations are normalised before they go into the network} */
    public boolean normalizesObservations() {
        return statistics != null;
    }

    /** {@return a new player that uses this policy, for one thread} */
    public PolicyPlayer newPlayer() {
        return new PolicyPlayer(this);
    }

    Network sharedNetwork() {
        return network;
    }

    double[] logDeviations() {
        return logDeviations;
    }

    RunningStatistics statistics() {
        return statistics;
    }

    /** {@return a JSON document with everything needed to play} */
    public String toJson() {
        return SaveWriter.document(FORMAT, VERSION, out -> {
            PpoSettings.writeActions(out, actions);
            out.document("network", network.toJson());
            out.numbers("logDeviations", logDeviations);
            if (statistics != null) {
                out.object("observations", statistics::write);
            }
        });
    }

    /**
     * Loads what {@link #toJson} saved.
     *
     * @param json the document
     * @return the policy
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws lu.unreal.omnius.save.SaveFormatException if the document is invalid
     */
    public static Policy fromJson(String json) {
        return SavedObject.read(json, FORMAT, VERSION, saved -> {
            ActionSpace actions = PpoSettings.readActions(saved);
            Network network = saved.document("network", Network::fromJson);
            double[] logDeviations = saved.numbers("logDeviations");
            if (network.shape().outputs() != actions.outputs()
                    || logDeviations.length != actions.continuousValues()) {
                throw saved.invalid("the network must have " + actions.outputs() + " outputs and there must be "
                        + actions.continuousValues() + " logDeviations: " + network.shape().outputs() + " and "
                        + Arrays.toString(logDeviations));
            }
            return new Policy(actions, network, logDeviations, saved.has("observations")
                    ? RunningStatistics.read(saved.object("observations"), network.shape().inputs()) : null);
        });
    }
}
