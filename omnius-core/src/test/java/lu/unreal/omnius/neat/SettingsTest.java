package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import org.junit.jupiter.api.Test;

class SettingsTest {
    private static Settings.Builder builder() {
        return Settings.builder(3, 2, BrainKind.withoutMemory());
    }

    private static void assertRejected(String named, Consumer<Settings.Builder> change) {
        var builder = builder();
        var thrown = assertThrows(IllegalArgumentException.class, () -> {
            change.accept(builder);
            builder.build();
        });
        assertTrue(thrown.getMessage().contains(named), thrown.getMessage());
    }

    @Test
    void hasTheDocumentedDefaults() {
        var settings = builder().build();
        assertEquals(3, settings.inputs());
        assertEquals(2, settings.outputs());
        assertEquals(BrainKind.withoutMemory(), settings.brainKind());
        assertEquals(InitialConnections.ALL, settings.initialConnections());
        assertEquals(0, settings.randomInitialConnections());
        assertEquals(List.of(Activation.STEEP_SIGMOID), settings.hiddenActivations());
        assertEquals(Activation.STEEP_SIGMOID, settings.outputActivation());
        assertEquals(0.8, settings.mutateWeightsProbability());
        assertEquals(1, settings.mutateWeightShare());
        assertEquals(0.1, settings.replaceWeightProbability());
        assertEquals(0.03, settings.addNodeProbability());
        assertEquals(0.05, settings.addConnectionProbability());
        assertEquals(0, settings.removeConnectionProbability());
        assertEquals(0, settings.changeActivationProbability());
        assertEquals(0, settings.changeKeepProbability());
        assertEquals(0.99, settings.keepLimit());
        assertEquals(0.01, settings.enableConnectionProbability());
        assertEquals(1.5, settings.weightNudge());
        assertEquals(2, settings.newWeightRange());
        assertEquals(0, settings.averageWeightsProbability());
        assertEquals(5, settings.weightLimit());
        assertEquals(0.75, settings.keepDisabledProbability());
        assertEquals(1, settings.excessCoefficient());
        assertEquals(1, settings.disjointCoefficient());
        assertEquals(0.4, settings.weightCoefficient());
        assertEquals(20, settings.smallGenomeSize());
        assertEquals(3.0, settings.compatibilityThreshold());
    }

    private static Settings.Builder changed() {
        return Settings.builder(4, 5, BrainKind.withMemory(2))
                .initialConnections(InitialConnections.NONE)
                .randomInitialConnections(9)
                .hiddenActivations(List.of(Activation.RELU, Activation.SINE))
                .outputActivation(Activation.TANH)
                .mutateWeightsProbability(0.11)
                .replaceWeightProbability(0.12)
                .addNodeProbability(0.13)
                .addConnectionProbability(0.14)
                .removeConnectionProbability(0.15)
                .changeActivationProbability(0.16)
                .changeKeepProbability(0.23)
                .keepLimit(0.24)
                .mutateWeightShare(0.25)
                .newWeightRange(0.26)
                .averageWeightsProbability(0.27)
                .enableConnectionProbability(1)
                .weightNudge(0)
                .weightLimit(3)
                .excessCoefficient(0.17)
                .disjointCoefficient(0.18)
                .weightCoefficient(0.19)
                .smallGenomeSize(7)
                .compatibilityThreshold(0.21)
                .keepDisabledProbability(0.22);
    }

    private static List<Object> values(Settings s) {
        return List.of(s.inputs(), s.outputs(), s.brainKind(), s.initialConnections(), s.randomInitialConnections(), s.hiddenActivations(),
                s.outputActivation(), s.mutateWeightsProbability(), s.replaceWeightProbability(),
                s.addNodeProbability(), s.addConnectionProbability(), s.removeConnectionProbability(),
                s.changeActivationProbability(), s.enableConnectionProbability(), s.weightNudge(), s.weightLimit(),
                s.excessCoefficient(), s.disjointCoefficient(), s.weightCoefficient(), s.smallGenomeSize(),
                s.compatibilityThreshold(), s.keepDisabledProbability(), s.changeKeepProbability(), s.keepLimit(),
                s.mutateWeightShare(), s.newWeightRange(), s.averageWeightsProbability());
    }

    @Test
    void keepsEverySettingThroughToBuilder() {
        List<Object> expected = List.of(4, 5, BrainKind.withMemory(2), InitialConnections.NONE, 9,
                List.of(Activation.RELU, Activation.SINE), Activation.TANH,
                0.11, 0.12, 0.13, 0.14, 0.15, 0.16, 1.0, 0.0, 3.0, 0.17, 0.18, 0.19, 7, 0.21, 0.22, 0.23, 0.24,
                0.25, 0.26, 0.27);
        var settings = changed().build();
        assertEquals(expected, values(settings));
        assertEquals(expected, values(settings.toBuilder().build()));
    }

    @Test
    void isIndependentOfItsBuilderAndLists() {
        var activations = new ArrayList<>(List.of(Activation.RELU));
        var builder = builder().hiddenActivations(activations);
        var settings = builder.build();
        activations.add(Activation.SINE);
        builder.addNodeProbability(1);
        settings.toBuilder().weightLimit(1);
        assertEquals(List.of(Activation.RELU), settings.hiddenActivations());
        assertEquals(0.03, settings.addNodeProbability());
        assertEquals(5, settings.weightLimit());
        assertThrows(UnsupportedOperationException.class, () -> settings.hiddenActivations().clear());
    }

    @Test
    void rejectsProbabilitiesOutsideZeroToOne() {
        List<BiFunction<Settings.Builder, Double, Settings.Builder>> setters = List.of(
                Settings.Builder::mutateWeightsProbability, Settings.Builder::replaceWeightProbability,
                Settings.Builder::addNodeProbability, Settings.Builder::addConnectionProbability,
                Settings.Builder::removeConnectionProbability, Settings.Builder::changeActivationProbability,
                Settings.Builder::enableConnectionProbability, Settings.Builder::keepDisabledProbability,
                Settings.Builder::mutateWeightShare, Settings.Builder::averageWeightsProbability);
        List<String> names = List.of("mutateWeightsProbability", "replaceWeightProbability", "addNodeProbability",
                "addConnectionProbability", "removeConnectionProbability", "changeActivationProbability",
                "enableConnectionProbability", "keepDisabledProbability", "mutateWeightShare",
                "averageWeightsProbability");
        for (int i = 0; i < setters.size(); i++) {
            var setter = setters.get(i);
            for (double value : new double[] {-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY}) {
                assertRejected(names.get(i), builder -> setter.apply(builder, value));
            }
            setter.apply(builder(), 0.0).build();
            setter.apply(builder(), 1.0).build();
        }
    }

    @Test
    void changesKeepOnlyWithMemory() {
        for (double value : new double[] {-0.1, 1.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            var thrown = assertThrows(IllegalArgumentException.class,
                    () -> Settings.builder(3, 2, BrainKind.withMemory()).changeKeepProbability(value).build());
            assertTrue(thrown.getMessage().contains("changeKeepProbability must be within 0 to 1: " + value),
                    thrown.getMessage());
        }
        assertEquals(1, Settings.builder(3, 2, BrainKind.withMemory()).changeKeepProbability(1).build()
                .changeKeepProbability());
        assertRejected("changeKeepProbability needs a brain kind with memory: 0.1",
                builder -> builder.changeKeepProbability(0.1));
        builder().changeKeepProbability(0).build();
    }

    @Test
    void rejectsAKeepLimitOutsideItsRange() {
        for (double value : new double[] {-0.1, 1, 1.1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertRejected("keepLimit must be at least 0 and less than 1: " + value,
                    builder -> builder.keepLimit(value));
        }
        assertEquals(0, builder().keepLimit(0).build().keepLimit());
        assertEquals(Math.nextDown(1.0), builder().keepLimit(Math.nextDown(1.0)).build().keepLimit());
    }

    @Test
    void rejectsARangeForNewWeightsThatIsNotAboveZero() {
        for (double value : new double[] {0, -1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertRejected("newWeightRange must be more than 0 and finite: " + value,
                    builder -> builder.newWeightRange(value));
        }
    }

    @Test
    void rejectsOtherInvalidSettings() {
        for (double value : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertRejected("weightNudge", builder -> builder.weightNudge(value));
            assertRejected("weightLimit", builder -> builder.weightLimit(value));
        }
        assertRejected("weightLimit", builder -> builder.weightLimit(0));
        for (double value : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertRejected("excessCoefficient", builder -> builder.excessCoefficient(value));
            assertRejected("disjointCoefficient", builder -> builder.disjointCoefficient(value));
            assertRejected("weightCoefficient", builder -> builder.weightCoefficient(value));
            assertRejected("compatibilityThreshold", builder -> builder.compatibilityThreshold(value));
        }
        assertRejected("compatibilityThreshold", builder -> builder.compatibilityThreshold(0));
        assertRejected("smallGenomeSize", builder -> builder.smallGenomeSize(-1));
        assertRejected("initialConnections", builder -> builder.initialConnections(null));
        assertRejected("randomInitialConnections needs initialConnections NONE",
                builder -> builder.randomInitialConnections(1));
        for (int value : new int[] {-1, 9}) {
            assertRejected("randomInitialConnections", builder -> builder
                    .initialConnections(InitialConnections.NONE).randomInitialConnections(value));
        }
        assertRejected("outputActivation", builder -> builder.outputActivation(null));
        assertRejected("hiddenActivations", builder -> builder.hiddenActivations(null));
        assertRejected("hiddenActivations", builder -> builder.hiddenActivations(List.of()));
        assertRejected("hiddenActivations",
                builder -> builder.hiddenActivations(Arrays.asList(Activation.TANH, null)));
    }

    @Test
    void rejectsAnInvalidShape() {
        var kind = BrainKind.withoutMemory();
        for (var shape : new int[][] {{0, 1}, {-1, 1}, {1, 0}, {1, -2}, {Integer.MAX_VALUE, 1}}) {
            var thrown = assertThrows(IllegalArgumentException.class,
                    () -> Settings.builder(shape[0], shape[1], kind).build());
            assertTrue(thrown.getMessage().contains("inputs") || thrown.getMessage().contains("outputs"),
                    thrown.getMessage());
        }
        var thrown = assertThrows(IllegalArgumentException.class, () -> Settings.builder(1, 1, null).build());
        assertTrue(thrown.getMessage().contains("brain kind"), thrown.getMessage());
    }
}
