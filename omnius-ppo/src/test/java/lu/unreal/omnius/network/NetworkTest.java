package lu.unreal.omnius.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class NetworkTest {
    private final SeededRandom random = new SeededRandom(5);

    private Network network(HiddenActivation activation, Integer... hidden) {
        return Network.create(new NetworkShape(5, List.of(hidden), 3, activation), 1, random);
    }

    private double[] numbers(int count) {
        return random.doubles(count, -1.5, 1.5).toArray();
    }

    /** Computes a network of two layers by the formula. */
    @Test
    void computesWeightedSums() {
        Network network = network(HiddenActivation.TANH, 6);
        for (double[] row : network.parameters()) {
            System.arraycopy(numbers(row.length), 0, row, 0, row.length);
        }
        double[] inputs = numbers(5);
        var pass = new NetworkPass(network);
        double[] outputs = pass.forward(inputs);
        for (int out = 0; out < 3; out++) {
            double sum = network.bias(2, out);
            for (int node = 0; node < 6; node++) {
                double hidden = network.bias(1, node);
                for (int in = 0; in < 5; in++) {
                    hidden += inputs[in] * network.weight(0, in, node);
                }
                assertEquals(Math.tanh(hidden), pass.value(1, node), 1e-12);
                sum += Math.tanh(hidden) * network.weight(1, node, out);
            }
            assertEquals(sum, outputs[out], 1e-12);
            assertEquals(outputs[out], pass.value(2, out));
        }
    }

    @Test
    void gradientMatchesNumericalOne() {
        for (HiddenActivation activation : HiddenActivation.values()) {
            checkGradient(network(activation));
            checkGradient(network(activation, 7));
            checkGradient(network(activation, 9, 4, 6));
        }
    }

    private void checkGradient(Network network) {
        double[] inputs = numbers(5);
        double[] slopes = numbers(3);
        double[][] gradient = network.newGradient();
        var pass = new NetworkPass(network);
        pass.forward(inputs);
        pass.backward(slopes, gradient);
        // A second time, as it must add.
        pass.backward(slopes, gradient);
        double[][] parameters = network.parameters();
        for (int row = 0; row < parameters.length; row++) {
            for (int i = 0; i < parameters[row].length; i++) {
                double before = parameters[row][i];
                parameters[row][i] = before + 1e-6;
                double more = Vectors.dot(slopes, pass.forward(inputs));
                parameters[row][i] = before - 1e-6;
                double less = Vectors.dot(slopes, pass.forward(inputs));
                parameters[row][i] = before;
                assertEquals((more - less) / 1e-6, gradient[row][i], 1e-7, network.shape() + " " + row + " " + i);
            }
        }
    }

    @Test
    void startsOrthogonal() {
        for (int[] size : new int[][] {{8, 8}, {3, 10}, {10, 3}, {1, 4}}) {
            Network network = Network.create(new NetworkShape(size[0], List.of(), size[1], HiddenActivation.TANH), 0.5,
                    random);
            int small = Math.min(size[0], size[1]);
            for (int a = 0; a < small; a++) {
                for (int b = 0; b < small; b++) {
                    double sum = 0;
                    for (int k = 0; k < Math.max(size[0], size[1]); k++) {
                        sum += size[0] <= size[1] ? network.weight(0, a, k) * network.weight(0, b, k)
                                : network.weight(0, k, a) * network.weight(0, k, b);
                    }
                    assertEquals(a == b ? 0.25 : 0, sum, 1e-12);
                }
            }
            assertEquals(0, network.bias(1, 0));
        }
    }

    @Test
    void copiesAndSavesExactly() {
        Network network = network(HiddenActivation.RELU, 4, 6);
        Network copy = network.copy();
        Network loaded = Network.fromJson(network.toJson());
        double[] inputs = numbers(5);
        double[] outputs = new NetworkPass(network).forward(inputs).clone();
        network.parameters()[0][0]++;
        assertArrayEquals(outputs, new NetworkPass(copy).forward(inputs));
        assertArrayEquals(outputs, new NetworkPass(loaded).forward(inputs));
        assertEquals(copy.toJson(), loaded.toJson());
        assertNotEquals(copy.toJson(), network.toJson());
    }

    @Test
    void rejectsWhatDoesNotFit() {
        Network network = network(HiddenActivation.TANH, 4);
        var pass = new NetworkPass(network);
        assertThrows(IllegalArgumentException.class, () -> pass.forward(new double[4]));
        assertThrows(IllegalArgumentException.class, () -> pass.backward(new double[2], network.newGradient()));
        assertThrows(IllegalArgumentException.class, () -> pass.backward(new double[3], new double[2][]));
        assertThrows(IllegalArgumentException.class, () -> new NetworkShape(0, List.of(), 1, HiddenActivation.TANH));
        assertThrows(IllegalArgumentException.class, () -> new NetworkShape(1, List.of(0), 1, HiddenActivation.TANH));
        assertThrows(SaveFormatException.class,
                () -> Network.fromJson(network.toJson().replace("\"inputs\":5", "\"inputs\":6")));
        assertThrows(SaveFormatException.class,
                () -> Network.fromJson(network.toJson().replace("\"hiddenLayers\":[4]", "\"hiddenLayers\":[]")));
        network.parameters()[0][0] = Double.NaN;
        assertThrows(IllegalStateException.class, network::toJson);
    }
}
