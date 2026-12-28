package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class NeatSavingTest {
    private static final Settings LIVELY = Settings.builder(2, 1, BrainKind.withMemory())
            .addNodeProbability(0.4)
            .addConnectionProbability(0.6)
            .removeConnectionProbability(0.2)
            .build();
    /** The connections 0 and 1 lead from the input 0 and the bias 1 to the output 2; node 3 splits one of them. */
    private static final String SMALL = small().toJson();

    private static Neat small() {
        var neat = Neat.create(Settings.builder(1, 1, BrainKind.withoutMemory()).mutateWeightsProbability(0)
                .addNodeProbability(1).addConnectionProbability(0).build(), -5);
        neat.mutate(neat.newGenome());
        return neat;
    }

    /** Breeds the genomes with each other for a while. */
    private static List<Genome> evolve(Neat neat, List<Genome> genomes, int steps) {
        var current = new ArrayList<>(genomes);
        for (int i = 0; i < steps; i++) {
            int position = i % current.size();
            current.set(position, neat.breed(current.get(position), current.get((i + 1) % current.size())));
        }
        return current;
    }

    private static List<Genome> start(Neat neat, int count) {
        var genomes = new ArrayList<Genome>();
        for (int i = 0; i < count; i++) {
            genomes.add(neat.newGenome());
        }
        return genomes;
    }

    private static void assertRejected(String json, String messagePart) {
        var failure = assertThrows(SaveFormatException.class, () -> Neat.fromJson(json), json);
        assertTrue(failure.getMessage().contains("omnius-neat"), failure.getMessage());
        assertTrue(failure.getMessage().contains(messagePart), failure.getMessage());
    }

    private static String with(String pattern, String replacement) {
        String changed = SMALL.replaceFirst(pattern, replacement);
        assertTrue(!changed.equals(SMALL), pattern);
        return changed;
    }

    @Test
    void continuesAsIfItHadNeverStopped() {
        var neat = Neat.create(LIVELY, 3);
        var genomes = evolve(neat, start(neat, 6), 100);
        var loaded = Neat.fromJson(neat.toJson());

        assertEquals(neat.toJson(), loaded.toJson());
        assertEquals(evolve(neat, genomes, 200), evolve(loaded, genomes, 200));
        assertArrayEquals(neat.random().state(), loaded.random().state());
        assertEquals(neat.toJson(), loaded.toJson());
    }

    @Test
    void keepsEverySetting() {
        // All values differ, so that no two can be mixed up.
        var settings = Settings.builder(4, 3, BrainKind.withMemory(5))
                .initialConnections(InitialConnections.NONE)
                .randomInitialConnections(6)
                .hiddenActivations(List.of(Activation.SINE, Activation.RELU, Activation.SINE))
                .outputActivation(Activation.GAUSSIAN)
                .mutateWeightsProbability(0.11)
                .replaceWeightProbability(0.12)
                .addNodeProbability(0.13)
                .addConnectionProbability(0.14)
                .removeConnectionProbability(0.15)
                .changeActivationProbability(0.16)
                .enableConnectionProbability(0.17)
                .weightNudge(0.18)
                .weightLimit(0.19)
                .keepDisabledProbability(0.21)
                .excessCoefficient(0.22)
                .disjointCoefficient(0.23)
                .weightCoefficient(0.24)
                .smallGenomeSize(25)
                .compatibilityThreshold(0.26)
                .changeKeepProbability(0.27)
                .keepLimit(0.28)
                .mutateWeightShare(0.29)
                .newWeightRange(0.31)
                .averageWeightsProbability(0.32)
                .build();
        var loaded = Neat.fromJson(Neat.create(settings, Long.MIN_VALUE).toJson());
        assertEquals(Long.MIN_VALUE, loaded.seed());
        var actual = loaded.settings();
        assertEquals(4, actual.inputs());
        assertEquals(3, actual.outputs());
        assertEquals(BrainKind.withMemory(5), actual.brainKind());
        assertEquals(InitialConnections.NONE, actual.initialConnections());
        assertEquals(6, actual.randomInitialConnections());
        assertEquals(List.of(Activation.SINE, Activation.RELU, Activation.SINE), actual.hiddenActivations());
        assertEquals(Activation.GAUSSIAN, actual.outputActivation());
        assertEquals(0.11, actual.mutateWeightsProbability());
        assertEquals(0.12, actual.replaceWeightProbability());
        assertEquals(0.13, actual.addNodeProbability());
        assertEquals(0.14, actual.addConnectionProbability());
        assertEquals(0.15, actual.removeConnectionProbability());
        assertEquals(0.16, actual.changeActivationProbability());
        assertEquals(0.17, actual.enableConnectionProbability());
        assertEquals(0.18, actual.weightNudge());
        assertEquals(0.19, actual.weightLimit());
        assertEquals(0.21, actual.keepDisabledProbability());
        assertEquals(0.22, actual.excessCoefficient());
        assertEquals(0.23, actual.disjointCoefficient());
        assertEquals(0.24, actual.weightCoefficient());
        assertEquals(25, actual.smallGenomeSize());
        assertEquals(0.26, actual.compatibilityThreshold());
        assertEquals(0.27, actual.changeKeepProbability());
        assertEquals(0.28, actual.keepLimit());
        assertEquals(0.29, actual.mutateWeightShare());
        assertEquals(0.31, actual.newWeightRange());
        assertEquals(0.32, actual.averageWeightsProbability());
    }

    @Test
    void withoutRandomConnectionsSavesAreAsBefore() {
        assertFalse(Neat.create(LIVELY, 3).toJson().contains("randomInitialConnections"));
    }

    @Test
    void savesTheNamesOfConstants() {
        // Files contain these names. If one changes, old files can't be read any more.
        assertEquals("[ALL, NONE]", Arrays.stream(InitialConnections.values()).map(Enum::name).toList().toString());
    }

    @Test
    void keepsTheCountersOfAForgetfulHistory() {
        var neat = Neat.create(LIVELY, 4);
        var genomes = evolve(neat, start(neat, 6), 200);
        var living = genomes.subList(0, 2);
        neat.forgetExcept(living);
        var loaded = Neat.fromJson(neat.toJson());

        assertEquals(evolve(neat, living, 100), evolve(loaded, living, 100));
        assertEquals(neat.toJson(), loaded.toJson());

        neat.forgetExcept(List.of());
        var empty = Neat.fromJson(neat.toJson());
        var next = neat.newGenome();
        assertEquals(next, empty.newGenome());
        int highest = genomes.stream().flatMap(g -> g.connections().stream()).mapToInt(c -> c.innovation()).max()
                .orElseThrow();
        assertTrue(next.connections().getFirst().innovation() > highest);
    }

    @Test
    void rejectsAnInconsistentHistory() {
        assertRejected(with("\"innovation\":1,", "\"innovation\":2,"), "connection number 2 is used twice");
        assertRejected(with("\"innovation\":0,\"source\":0", "\"innovation\":0,\"source\":1"), "from node 1 to node 2");
        assertRejected(with("\"nextInnovation\":\\d+", "\"nextInnovation\":2"), "nextInnovation");
        assertRejected(with("\"nextNodeId\":\\d+", "\"nextNodeId\":3"), "nextNodeId");
        assertRejected(with("\"innovation\":0", "\"innovation\":-1"), "-1");
        assertRejected(with("\"source\":0", "\"source\":77"), "node 77");
        assertRejected(with("\"target\":2", "\"target\":0"), "node 0");
        assertRejected(with("\"target\":2", "\"target\":1"), "node 1");
        assertRejected(with("\"origin\":\\{\"connection\":0", "\"origin\":{\"connection\":9"), "connection 9");
        assertRejected(with("\"id\":3", "\"id\":2"), "node id 2");
        assertRejected(with("\"hiddenNodes\":\\[(\\{.*?\\}\\})", "\"hiddenNodes\":[$1,$1"), "used twice");
        assertRejected(with("\"hiddenNodes\":\\[\\{\"id\":3(.*?\\}\\})", "\"hiddenNodes\":[{\"id\":3$1,{\"id\":4$1")
                .replaceFirst("\"nextNodeId\":4", "\"nextNodeId\":5"), "origin");
    }

    @Test
    void rejectsImpossibleValues() {
        assertRejected(with("\"addNodeProbability\":1.0", "\"addNodeProbability\":1.5"), "addNodeProbability");
        assertRejected(with("\"inputs\":1", "\"inputs\":0"), "inputs");
        assertRejected(with("\"seed\":\"-5\"", "\"seed\":-5"), "seed");
        assertRejected(with("\"seed\":\"-5\"", "\"seed\":\"9223372036854775808\""), "seed");
        assertRejected(with("\"randomState\":\\[.*?\\]", "\"randomState\":[\"1\",\"2\"]"), "state");
        assertRejected(with("\"randomState\":\\[.*?\\]", "\"randomState\":[\"0\",\"0\",\"0\",\"0\"]"), "state");
        assertThrows(IllegalArgumentException.class, () -> Neat.fromJson(null));
    }
}
