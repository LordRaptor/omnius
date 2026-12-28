package lu.unreal.omnius.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class AdamTest {
    @Test
    void takesTheStepsOfTheFormula() {
        double[][] parameters = {{1}};
        Adam adam = Adam.create(parameters, 1e-5);
        adam.step(parameters, new double[][] {{2}}, 0.1);
        // The averages without their bias are 2 and 4.
        assertEquals(1 - 0.1 * 2 / (2 + 1e-5), parameters[0][0], 1e-15);
        double before = parameters[0][0];
        adam.step(parameters, new double[][] {{-1}}, 0.1);
        double average = (0.9 * 0.2 - 0.1) / (1 - 0.81);
        double square = (0.999 * 0.004 + 0.001) / (1 - 0.998001);
        assertEquals(before - 0.1 * average / (Math.sqrt(square) + 1e-5), parameters[0][0], 1e-12);
        assertEquals(2, adam.steps());
    }

    @Test
    void findsTheLowestPoint() {
        double[][] x = {{5, -3}, {}, {0.5}};
        double[] target = {1, 2, 3};
        Adam adam = Adam.create(x, 1e-8);
        for (int i = 0; i < 3000; i++) {
            adam.step(x, new double[][] {{x[0][0] - target[0], 10 * (x[0][1] - target[1])}, {},
                    {0.1 * (x[2][0] - target[2])}}, 0.01);
        }
        assertArrayEquals(target, new double[] {x[0][0], x[0][1], x[2][0]}, 1e-3);
    }

    @Test
    void goesOnAfterLoading() {
        double[][] a = {{1, 2}};
        double[][] b = {{1, 2}};
        double[][] gradient = {{0.3, -0.7}};
        Adam adam = Adam.create(a, 1e-5);
        adam.step(a, gradient, 0.1);
        b[0] = a[0].clone();
        Adam loaded = Adam.fromJson(Adam.fromJson(adam.toJson()).toJson());
        adam.step(a, gradient, 0.1);
        loaded.step(b, gradient, 0.1);
        assertEquals(2, adam.steps());
        assertEquals(2, loaded.steps());
        assertArrayEquals(a[0], b[0]);
    }

    @Test
    void rejectsWhatDoesNotFit() {
        double[][] parameters = {{1, 2}};
        Adam adam = Adam.create(parameters, 1e-5);
        assertThrows(IllegalArgumentException.class, () -> adam.step(parameters, new double[][] {{1}}, 0.1));
        assertThrows(IllegalArgumentException.class, () -> adam.step(new double[2][2], new double[2][2], 0.1));
        assertEquals(0, adam.steps());
        assertThrows(IllegalArgumentException.class, () -> Adam.create(parameters, 0));
        assertThrows(SaveFormatException.class,
                () -> Adam.fromJson(adam.toJson().replace("\"squares\":[0.0,0.0]", "\"squares\":[0.0,-1.0]")));
    }
}
