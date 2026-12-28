package lu.unreal.omnius.network;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.stream.IntStream;
import lu.unreal.omnius.internal.SaveWriter;
import lu.unreal.omnius.internal.SavedObject;

/**
 * The weights and biases of a neural network of a fixed shape. {@link NetworkPass} runs it.
 *
 * <p>Its shape never changes, but its {@linkplain #parameters() parameters} do when it learns. Several threads may run
 * it at once as long as none changes it.
 */
public final class Network {
    private static final String FORMAT = "omnius-network";
    private static final int VERSION = 1;

    private final NetworkShape shape;
    /** For each layer of connections and each node they come from, the weights to all nodes of the next layer. */
    private final double[][][] weights;
    private final double[][] biases;
    /** The arrays of both, layer after layer. */
    private final double[][] parameters;

    private Network(NetworkShape shape, double[][][] weights, double[][] biases) {
        this.shape = shape;
        this.weights = weights;
        this.biases = biases;
        var all = new ArrayList<double[]>();
        for (int layer = 0; layer < weights.length; layer++) {
            all.addAll(Arrays.asList(weights[layer]));
            all.add(biases[layer]);
        }
        parameters = all.toArray(double[][]::new);
    }

    /**
     * Creates a network with random weights that are orthogonal, and biases of 0. The weights to hidden layers are
     * scaled by the square root of 2.
     *
     * @param shape the size of the network
     * @param outputGain the scale of the weights to the outputs: 1 is usual, and a small number such as 0.01 makes all
     *        outputs start close to 0
     * @param random where the weights come from
     * @return the network
     * @throws IllegalArgumentException if an argument is {@code null} or the scale is not a finite number
     */
    public static Network create(NetworkShape shape, double outputGain, RandomGenerator random) {
        if (shape == null || random == null) {
            throw new IllegalArgumentException("shape and random must not be null");
        }
        if (!Double.isFinite(outputGain)) {
            throw new IllegalArgumentException("outputGain must be finite: " + outputGain);
        }
        int layers = shape.layers() - 1;
        double[][][] weights = new double[layers][][];
        double[][] biases = new double[layers][];
        for (int layer = 0; layer < layers; layer++) {
            double gain = layer == layers - 1 ? outputGain : Math.sqrt(2);
            weights[layer] = orthogonal(shape.size(layer), shape.size(layer + 1), gain, random);
            biases[layer] = new double[shape.size(layer + 1)];
        }
        return new Network(shape, weights, biases);
    }

    /** Draws random directions and removes from each what it has in common with the ones before. */
    private static double[][] orthogonal(int from, int to, double gain, RandomGenerator random) {
        double[][] vectors = new double[Math.min(from, to)][Math.max(from, to)];
        for (int i = 0; i < vectors.length; i++) {
            double[] vector = vectors[i];
            double length;
            do {
                for (int k = 0; k < vector.length; k++) {
                    vector[k] = random.nextGaussian();
                }
                // The second time removes the rounding errors of the first.
                for (int time = 0; time < 2; time++) {
                    for (int j = 0; j < i; j++) {
                        double shared = Vectors.dot(vector, vectors[j]);
                        Vectors.addScaled(-shared, vectors[j], vector);
                    }
                }
                length = Math.sqrt(Vectors.dot(vector, vector));
            } while (length < 1e-6);
            for (int k = 0; k < vector.length; k++) {
                vector[k] /= length;
            }
        }
        double[][] weights = new double[from][to];
        for (int i = 0; i < from; i++) {
            for (int j = 0; j < to; j++) {
                weights[i][j] = gain * (from <= to ? vectors[i][j] : vectors[j][i]);
            }
        }
        return weights;
    }

    /** {@return the size of the network} */
    public NetworkShape shape() {
        return shape;
    }

    /**
     * Returns the weight of a connection.
     *
     * @param layer the layer it comes from; 0 are the inputs
     * @param from the node in that layer
     * @param to the node in the next layer
     * @return the weight
     * @throws IndexOutOfBoundsException if there is no such connection
     */
    public double weight(int layer, int from, int to) {
        return weights[layer][from][to];
    }

    /**
     * Returns what is added to the sum of a node.
     *
     * @param layer the layer of the node, at least 1, as inputs have no bias
     * @param node the node in that layer
     * @return the bias
     * @throws IndexOutOfBoundsException if there is no such node
     */
    public double bias(int layer, int node) {
        return biases[layer - 1][node];
    }

    /**
     * Returns the weights and biases themselves, not a copy: to change the network, change the numbers. The arrays come
     * layer after layer: first one for each node, with the weights of its connections to the next layer, then one with
     * the biases of that next layer.
     *
     * @return the live arrays; replacing one of them has no effect
     */
    public double[][] parameters() {
        return parameters.clone();
    }

    /** {@return arrays of the same sizes as the {@link #parameters()}, full of zeros} */
    public double[][] newGradient() {
        return Arrays.stream(parameters).map(row -> new double[row.length]).toArray(double[][]::new);
    }

    /** {@return a network with the same weights and biases, which changes on its own} */
    public Network copy() {
        return new Network(shape,
                Arrays.stream(weights)
                        .map(layer -> Arrays.stream(layer).map(double[]::clone).toArray(double[][]::new))
                        .toArray(double[][][]::new),
                Arrays.stream(biases).map(double[]::clone).toArray(double[][]::new));
    }

    double[][] weights(int layer) {
        return weights[layer];
    }

    double[] biases(int layer) {
        return biases[layer];
    }

    /**
     * Saves the network.
     *
     * @return a JSON document
     * @throws IllegalStateException if a weight or bias is not a finite number
     */
    public String toJson() {
        for (double[] row : parameters) {
            for (double value : row) {
                if (!Double.isFinite(value)) {
                    throw new IllegalStateException("the network has a weight or bias that is not finite");
                }
            }
        }
        return SaveWriter.document(FORMAT, VERSION, out -> {
            out.integer("inputs", shape.inputs());
            out.integers("hiddenLayers", shape.hiddenLayers().stream().mapToInt(size -> size).toArray());
            out.integer("outputs", shape.outputs());
            out.constant("activation", shape.activation());
            out.objects("layers", IntStream.range(0, weights.length).boxed().toList(), (to, layer) -> {
                to.numbers("weights", Arrays.stream(weights[layer]).flatMapToDouble(Arrays::stream).toArray());
                to.numbers("biases", biases[layer]);
            });
        });
    }

    /**
     * Loads what {@link #toJson} saved.
     *
     * @param json the document
     * @return the network
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws lu.unreal.omnius.save.SaveFormatException if the document is invalid
     */
    public static Network fromJson(String json) {
        return SavedObject.read(json, FORMAT, VERSION, saved -> {
            var shape = new NetworkShape(saved.integer("inputs"),
                    Arrays.stream(saved.integers("hiddenLayers")).boxed().toList(), saved.integer("outputs"),
                    saved.constant("activation", HiddenActivation.class));
            record Layer(double[] weights, double[] biases) {
            }
            List<Layer> layers = saved.objects("layers",
                    layer -> new Layer(layer.numbers("weights"), layer.numbers("biases")));
            if (layers.size() != shape.layers() - 1) {
                throw saved.invalid("layers must have " + (shape.layers() - 1) + " elements: " + layers.size());
            }
            double[][][] weights = new double[layers.size()][][];
            double[][] biases = new double[layers.size()][];
            for (int i = 0; i < weights.length; i++) {
                int from = shape.size(i);
                int to = shape.size(i + 1);
                double[] all = layers.get(i).weights();
                biases[i] = layers.get(i).biases();
                if (all.length != (long) from * to || biases[i].length != to) {
                    throw saved.invalid("layers[" + i + "] must have " + (long) from * to + " weights and " + to
                            + " biases: " + all.length + " and " + biases[i].length);
                }
                weights[i] = IntStream.range(0, from)
                        .mapToObj(node -> Arrays.copyOfRange(all, node * to, (node + 1) * to))
                        .toArray(double[][]::new);
            }
            return new Network(shape, weights, biases);
        });
    }
}
