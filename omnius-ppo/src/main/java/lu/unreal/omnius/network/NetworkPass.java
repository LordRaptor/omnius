package lu.unreal.omnius.network;

/**
 * Runs a {@link Network} and holds the values of its nodes. It uses the weights that the network has at that moment, and
 * creates no objects while running.
 *
 * <p>Not thread-safe: each thread needs its own, but they can share the network.
 */
public final class NetworkPass {
    private final Network network;
    private final boolean tanh;
    /** The values of the nodes, by layer, and how much the result changes with the sum of each. */
    private final double[][] values;
    private final double[][] slopes;

    /**
     * Creates a pass whose values are all 0.
     *
     * @param network the network to run
     * @throws IllegalArgumentException if it is {@code null}
     */
    public NetworkPass(Network network) {
        if (network == null) {
            throw new IllegalArgumentException("network must not be null");
        }
        this.network = network;
        NetworkShape shape = network.shape();
        tanh = shape.activation() == HiddenActivation.TANH;
        values = new double[shape.layers()][];
        slopes = new double[shape.layers()][];
        for (int layer = 0; layer < values.length; layer++) {
            values[layer] = new double[shape.size(layer)];
            slopes[layer] = new double[shape.size(layer)];
        }
    }

    /** {@return the network it runs} */
    public Network network() {
        return network;
    }

    /**
     * Computes the outputs.
     *
     * @param inputs one value for each input
     * @return the outputs, in an array that the next call overwrites
     * @throws IllegalArgumentException if the number of inputs is wrong
     */
    public double[] forward(double[] inputs) {
        if (inputs.length != values[0].length) {
            throw new IllegalArgumentException("the network has " + values[0].length + " inputs, not " + inputs.length);
        }
        System.arraycopy(inputs, 0, values[0], 0, inputs.length);
        int last = values.length - 1;
        for (int layer = 0; layer < last; layer++) {
            double[] next = values[layer + 1];
            System.arraycopy(network.biases(layer), 0, next, 0, next.length);
            Vectors.addProduct(values[layer], network.weights(layer), next);
            if (layer + 1 < last) {
                activate(next);
            }
        }
        return values[last];
    }

    private void activate(double[] sums) {
        for (int i = 0; i < sums.length; i++) {
            sums[i] = tanh ? Math.tanh(sums[i]) : Math.max(0, sums[i]);
        }
    }

    /**
     * Computes how a result changes with each weight and bias, for the inputs of the last {@link #forward}.
     *
     * @param outputGradient how the result changes with each output
     * @param gradient the numbers are added to these arrays, which are ordered like {@link Network#parameters()}; more
     *        arrays may follow, which are left alone
     * @throws IllegalArgumentException if the number of outputs or of arrays is wrong
     */
    public void backward(double[] outputGradient, double[][] gradient) {
        int last = values.length - 1;
        if (outputGradient.length != values[last].length) {
            throw new IllegalArgumentException(
                    "the network has " + values[last].length + " outputs, not " + outputGradient.length);
        }
        int row = last;
        for (int layer = 0; layer < last; layer++) {
            row += values[layer].length;
        }
        if (gradient.length < row) {
            throw new IllegalArgumentException("gradient must have " + row + " arrays: " + gradient.length);
        }
        System.arraycopy(outputGradient, 0, slopes[last], 0, outputGradient.length);
        for (int layer = last - 1; layer >= 0; layer--) {
            double[] next = slopes[layer + 1];
            double[] here = values[layer];
            double[][] weights = network.weights(layer);
            row -= here.length + 1;
            for (int i = 0; i < here.length; i++) {
                Vectors.addScaled(here[i], next, gradient[row + i]);
                if (layer > 0) {
                    double slope = tanh ? 1 - here[i] * here[i] : here[i] > 0 ? 1 : 0;
                    slopes[layer][i] = slope * Vectors.dot(weights[i], next);
                }
            }
            Vectors.addScaled(1, next, gradient[row + here.length]);
        }
    }

    /**
     * Returns the value of a node after the last {@link #forward}, for example to show the network.
     *
     * @param layer the layer; 0 are the inputs
     * @param node the node in that layer
     * @return its value
     * @throws IndexOutOfBoundsException if there is no such node
     */
    public double value(int layer, int node) {
        return values[layer][node];
    }
}
