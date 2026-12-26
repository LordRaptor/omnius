package lu.unreal.omnius.examples.memory;

import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;

/**
 * A set of cases that genomes are tested on. Only the output in the last tick of a case counts: the answer is right if
 * the output of the right side is larger than the other one by at least 0.1.
 *
 * <p>Several threads may use it at once.
 */
final class Exam {
    private static final double LEAST_LEAD = 0.1;
    private static final double LEAD_WEIGHT = 0.25;

    private final List<Case> cases;

    Exam(List<Case> cases) {
        if (cases.isEmpty()) {
            throw new IllegalArgumentException("there must be at least one case");
        }
        this.cases = List.copyOf(cases);
    }

    /**
     * How well a genome did.
     *
     * @param correctShare the share of the cases it answered right, from 0 to 1
     * @param score the correct share, plus up to 0.25 for how far the right output is ahead, so that evolution has a
     *        slope to climb
     */
    record Result(double correctShare, double score) { }

    Result take(Genome genome) {
        Brain brain = Brain.of(genome);
        double[] outputs = new double[2];
        int correct = 0;
        double leads = 0;
        for (Case test : cases) {
            brain.reset();
            for (double[] inputs : test.inputs()) {
                brain.tick(inputs, outputs);
            }
            int answer = test.right() ? 1 : 0;
            double lead = outputs[answer] - outputs[1 - answer];
            if (lead >= LEAST_LEAD) {
                correct++;
            }
            leads += (Math.clamp(lead, -1, 1) + 1) / 2;
        }
        double correctShare = (double) correct / cases.size();
        return new Result(correctShare, correctShare + LEAD_WEIGHT * leads / cases.size());
    }
}
