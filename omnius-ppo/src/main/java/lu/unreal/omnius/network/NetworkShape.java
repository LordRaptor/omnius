package lu.unreal.omnius.network;

import java.util.List;

/**
 * The size of a {@link Network}, which never changes. Every node of a layer is connected to every node of the next.
 *
 * @param inputs the number of inputs, at least 1
 * @param hiddenLayers the number of nodes in each hidden layer, at least 1 each; may be empty
 * @param outputs the number of outputs, at least 1
 * @param activation what hidden nodes do
 */
public record NetworkShape(int inputs, List<Integer> hiddenLayers, int outputs, HiddenActivation activation) {
    /** Checks and copies the values. */
    public NetworkShape {
        if (inputs < 1) {
            throw new IllegalArgumentException("inputs must be at least 1: " + inputs);
        }
        if (hiddenLayers == null || hiddenLayers.stream().anyMatch(size -> size == null || size < 1)) {
            throw new IllegalArgumentException("hiddenLayers must each have at least 1 node: " + hiddenLayers);
        }
        if (outputs < 1) {
            throw new IllegalArgumentException("outputs must be at least 1: " + outputs);
        }
        if (activation == null) {
            throw new IllegalArgumentException("activation must not be null");
        }
        hiddenLayers = List.copyOf(hiddenLayers);
    }

    /** {@return the number of layers of nodes, with the inputs and the outputs} */
    public int layers() {
        return hiddenLayers.size() + 2;
    }

    /**
     * Returns the number of nodes in a layer.
     *
     * @param layer the layer; 0 are the inputs, and the last one the outputs
     * @return its size
     * @throws IndexOutOfBoundsException if there is no such layer
     */
    public int size(int layer) {
        if (layer == 0) {
            return inputs;
        }
        return layer == hiddenLayers.size() + 1 ? outputs : hiddenLayers.get(layer - 1);
    }
}
