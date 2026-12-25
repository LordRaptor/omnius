package lu.unreal.omnius.brain;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * A running network, built from a genome. Feed it inputs with {@code tick} and read its outputs.
 *
 * <p>Whether it remembers anything between ticks depends on the genome's
 * {@linkplain Genome#brainKind() brain kind}. Node values are limited to the range from -1,000,000 to
 * 1,000,000, so finite inputs always give finite outputs.
 *
 * <p>A brain is not thread-safe: only one thread may use it at a time. Different brains, also of the same genome,
 * share no state and can be used on different threads.
 */
public abstract class Brain {
    private static final String FORMAT = "omnius-brain";
    private static final int FORMAT_VERSION = 1;
    private static final double VALUE_LIMIT = 1e6;

    private final Genome genome;
    private final int inputs;
    private final int outputs;

    // Nodes are numbered by their position in genome.nodes(): the inputs, the bias, the outputs, then the rest.

    /** The current value of every node. */
    final double[] values;
    /** The position of the first node that is computed; all nodes from here on are. */
    final int firstComputed;
    /** The incoming connections of node {@code n} are those from {@code start[n]} up to {@code start[n + 1]}. */
    final int[] start;
    /** The position of the source node of each connection. */
    final int[] sources;
    private final double[] weights;
    private final Activation[] activations;

    Brain(Genome genome) {
        this.genome = genome;
        inputs = genome.inputs();
        outputs = genome.outputs();
        firstComputed = inputs + 1;

        List<NodeGene> nodes = genome.nodes();
        int size = nodes.size();
        values = new double[size];
        values[inputs] = 1;
        activations = new Activation[size];
        var positions = new HashMap<Integer, Integer>();
        for (int i = 0; i < size; i++) {
            activations[i] = nodes.get(i).activation();
            positions.put(nodes.get(i).id(), i);
        }

        List<ConnectionGene> enabled = genome.connections().stream().filter(ConnectionGene::enabled).toList();
        start = new int[size + 1];
        for (ConnectionGene connection : enabled) {
            start[positions.get(connection.target()) + 1]++;
        }
        for (int i = 0; i < size; i++) {
            start[i + 1] += start[i];
        }
        sources = new int[enabled.size()];
        weights = new double[enabled.size()];
        int[] next = start.clone();
        for (ConnectionGene connection : enabled) {
            int slot = next[positions.get(connection.target())]++;
            sources[slot] = positions.get(connection.source());
            weights[slot] = connection.weight();
        }
    }

    /**
     * Builds a brain for a genome. Its values start at 0, apart from the bias, which is always 1.
     *
     * @param genome the description of the network
     * @return a new brain
     * @throws IllegalArgumentException if the genome is {@code null}
     */
    public static Brain of(Genome genome) {
        if (genome == null) {
            throw new IllegalArgumentException("genome must not be null");
        }
        return genome.brainKind().memory() ? new RecurrentBrain(genome) : new FeedForwardBrain(genome);
    }

    /**
     * Builds a brain that continues where another one was when {@link #stateToJson} saved it.
     *
     * <p>The text doesn't say which genome it belongs to, so keep the two together. A wrong genome is only noticed if
     * it has another number of nodes.
     *
     * @param genome the genome of the saved brain
     * @param stateJson the JSON text
     * @return a new brain with the saved node values
     * @throws IllegalArgumentException if an argument is {@code null}
     * @throws SaveFormatException if the text is not a valid brain document, or doesn't fit the genome
     */
    public static Brain fromJson(Genome genome, String stateJson) {
        Brain brain = of(genome);
        double[] values = brain.values;
        double[] saved = SavedObject.read(stateJson, FORMAT, FORMAT_VERSION, document -> {
            double[] numbers = document.numbers("nodeValues");
            if (numbers.length != values.length) {
                throw document.invalid("it has " + numbers.length + " node values, but the genome has "
                        + values.length + " nodes");
            }
            for (int i = 0; i < numbers.length; i++) {
                if (Math.abs(numbers[i]) > VALUE_LIMIT) {
                    throw document.invalid("nodeValues[" + i + "] must be between " + -VALUE_LIMIT + " and "
                            + VALUE_LIMIT + ": " + numbers[i]);
                }
            }
            if (numbers[brain.inputs] != 1) {
                throw document.invalid("nodeValues[" + brain.inputs + "] is the bias and must be 1: "
                        + numbers[brain.inputs]);
            }
            return numbers;
        });
        System.arraycopy(saved, 0, values, 0, values.length);
        return brain;
    }

    /**
     * Saves the node values, which are all that a brain remembers, as a JSON object. It can be part of a larger JSON
     * document. The genome is not included: save it with {@link Genome#toJson}, and keep the two together.
     *
     * @return the JSON text, for {@link #fromJson(Genome, String)}
     */
    public String stateToJson() {
        return SaveWriter.document(FORMAT, FORMAT_VERSION, out -> out.numbers("nodeValues", values));
    }

    /** {@return the genome this brain was built from} */
    public Genome genome() {
        return genome;
    }

    /**
     * Sets the inputs, runs the network and writes its outputs. Allocates no memory. A rejected call changes
     * neither the brain nor the output array.
     *
     * @param inputs one finite value per input node, in the order of the node ids
     * @param outputs receives one value per output node, in the order of the node ids
     * @throws IllegalArgumentException if an array has the wrong length or an input is not finite
     */
    public void tick(double[] inputs, double[] outputs) {
        checkLength(inputs, this.inputs, "inputs");
        checkLength(outputs, this.outputs, "outputs");
        for (int i = 0; i < inputs.length; i++) {
            if (!Double.isFinite(inputs[i])) {
                throw new IllegalArgumentException("input " + i + " must be finite: " + inputs[i]);
            }
        }
        for (int i = 0; i < inputs.length; i++) {
            values[i] = limit(inputs[i]);
        }
        run();
        System.arraycopy(values, firstComputed, outputs, 0, outputs.length);
    }

    /**
     * Sets the inputs, runs the network and returns its outputs.
     *
     * @param inputs one finite value per input node, in the order of the node ids
     * @return a new array with one value per output node, in the order of the node ids
     * @throws IllegalArgumentException if the number of inputs is wrong or an input is not finite
     */
    public double[] tick(double... inputs) {
        double[] result = new double[outputs];
        tick(inputs, result);
        return result;
    }

    /** {@return a copy of the current node values, in the order of {@code genome().nodes()}} */
    public double[] nodeValues() {
        return values.clone();
    }

    /** Forgets everything: all values become 0 again, apart from the bias. */
    public void reset() {
        Arrays.fill(values, 0);
        values[inputs] = 1;
    }

    /** Computes the other nodes, after the inputs have been set. */
    abstract void run();

    /** {@return the value the node takes, given the current values of its sources} */
    final double compute(int node) {
        double sum = 0;
        for (int i = start[node], end = start[node + 1]; i < end; i++) {
            sum += values[sources[i]] * weights[i];
        }
        // Huge weights can overflow. Keep the sum finite, as the sine of infinity is not a number.
        if (!Double.isFinite(sum)) {
            sum = Double.isNaN(sum) ? 0 : Math.copySign(Double.MAX_VALUE, sum);
        }
        return limit(activations[node].apply(sum));
    }

    private static double limit(double value) {
        return Math.clamp(value, -VALUE_LIMIT, VALUE_LIMIT);
    }

    private static void checkLength(double[] array, int length, String name) {
        if (array == null || array.length != length) {
            throw new IllegalArgumentException(name + " must have length " + length + ": "
                    + (array == null ? "null" : "length " + array.length));
        }
    }
}
