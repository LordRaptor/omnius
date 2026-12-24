package lu.unreal.omnius.genome;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ActivationTest {
    private static void assertValues(Activation activation, double atZero, double atOne) {
        assertEquals(atZero, activation.apply(0), 1e-12, activation + " at 0");
        assertEquals(atOne, activation.apply(1), 1e-12, activation + " at 1");
    }

    @Test
    void valuesAtZeroAndOne() {
        assertValues(Activation.STEEP_SIGMOID, 0.5, 1 / (1 + Math.exp(-4.9)));
        assertValues(Activation.TANH, 0, 0.7615941559557649);
        assertValues(Activation.RELU, 0, 1);
        assertValues(Activation.IDENTITY, 0, 1);
        assertValues(Activation.SINE, 0, 0.8414709848078965);
        assertValues(Activation.GAUSSIAN, 1, 0.36787944117144233);
    }

    @Test
    void reluCutsOffNegativeValues() {
        assertEquals(0, Activation.RELU.apply(-3));
    }
}
