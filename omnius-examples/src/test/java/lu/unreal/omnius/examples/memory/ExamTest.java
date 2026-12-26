package lu.unreal.omnius.examples.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.neat.SeededRandom;
import org.junit.jupiter.api.Test;

class ExamTest {
    // The ids of the nodes: the inputs, the bias, then the outputs.
    private static final int LEFT = 0;
    private static final int RIGHT = 1;
    private static final int BIAS = 3;
    private static final int LEFT_OUT = 4;
    private static final int RIGHT_OUT = 5;

    /** Each side drives its output, which keeps itself on and the other one off: the first signal wins and stays. */
    private static final Genome LOOP = genome(BrainKind.withMemory(),
            connection(0, LEFT, LEFT_OUT, 2),
            connection(1, RIGHT, RIGHT_OUT, 2),
            connection(2, LEFT_OUT, LEFT_OUT, 2),
            connection(3, RIGHT_OUT, RIGHT_OUT, 2),
            connection(4, LEFT_OUT, RIGHT_OUT, -2),
            connection(5, RIGHT_OUT, LEFT_OUT, -2));

    @Test
    void aLoopSolvesShortRecall() {
        assertEquals(1.0, new Exam(shortRecall()).take(LOOP).correctShare());
    }

    @Test
    void withoutMemoryHalfAtMostIsRight() {
        Genome genome = genome(BrainKind.withoutMemory(),
                connection(0, LEFT, LEFT_OUT, 2),
                connection(1, RIGHT, RIGHT_OUT, 2));

        double share = new Exam(shortRecall()).take(genome).correctShare();

        assertTrue(share <= 0.55, () -> "correct share: " + share);
    }

    @Test
    void equalOutputsAreWrong() {
        Exam.Result result = new Exam(shortRecall()).take(genome(BrainKind.withMemory()));

        assertEquals(0.0, result.correctShare());
        assertEquals(0.125, result.score());
    }

    @Test
    void aLeadBelowTheLeastOneIsWrong() {
        // The bias alone puts the right output about 0.05 ahead, so only the cases with the answer "right" are asked.
        Genome genome = genome(BrainKind.withMemory(), connection(0, BIAS, RIGHT_OUT, 0.05));
        List<Case> cases = shortRecall().stream().filter(Case::right).toList();

        Exam.Result result = new Exam(cases).take(genome);

        assertEquals(0.0, result.correctShare());
        assertTrue(result.score() > 0.125, () -> "score: " + result.score());
    }

    @Test
    void rejectsAnEmptyListOfCases() {
        var problem = assertThrows(IllegalArgumentException.class, () -> new Exam(List.of()));
        assertTrue(problem.getMessage().contains("cases"), problem::getMessage);
    }

    @Test
    void casesDoNotAffectEachOther() {
        // Two cases of one side and one of the other: a brain that isn't reset keeps the answer of the first case,
        // which is right more often in one order than in the other.
        List<Case> all = shortRecall();
        var cases = new ArrayList<>(all.stream().filter(test -> !test.right()).limit(2).toList());
        cases.add(all.stream().filter(Case::right).findFirst().orElseThrow());

        double forwards = new Exam(cases).take(LOOP).correctShare();
        double backwards = new Exam(cases.reversed()).take(LOOP).correctShare();

        assertEquals(forwards, backwards);
    }

    private static List<Case> shortRecall() {
        return Level.SHORT_RECALL.cases(200, new SeededRandom(1));
    }

    private static Genome genome(BrainKind kind, ConnectionGene... connections) {
        List<NodeGene> nodes = List.of(
                node(0, NodeType.INPUT, Activation.IDENTITY),
                node(1, NodeType.INPUT, Activation.IDENTITY),
                node(2, NodeType.INPUT, Activation.IDENTITY),
                node(BIAS, NodeType.BIAS, Activation.IDENTITY),
                node(LEFT_OUT, NodeType.OUTPUT, Activation.TANH),
                node(RIGHT_OUT, NodeType.OUTPUT, Activation.TANH));
        return Genome.of(kind, nodes, List.of(connections));
    }

    private static NodeGene node(int id, NodeType type, Activation activation) {
        return new NodeGene(id, type, activation, null);
    }

    private static ConnectionGene connection(int innovation, int source, int target, double weight) {
        return new ConnectionGene(innovation, source, target, weight, true);
    }
}
