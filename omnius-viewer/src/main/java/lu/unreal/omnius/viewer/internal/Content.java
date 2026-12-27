package lu.unreal.omnius.viewer.internal;

import java.util.List;
import lu.unreal.omnius.genome.Genome;

/**
 * What a view shows. Never modified, only replaced.
 *
 * @param genome the genome, or {@code null} for an empty view
 * @param values the value of each node, or {@code null} without a running brain
 * @param inputLabels a label for each input, or {@code null}
 * @param outputLabels a label for each output, or {@code null}
 * @param showDisabled whether to draw disabled connections
 * @param showUnusedInputs whether to draw inputs without a connection that is drawn
 */
public record Content(Genome genome, double[] values, List<String> inputLabels, List<String> outputLabels,
        boolean showDisabled, boolean showUnusedInputs) {
    /** Shows another genome, with the values of its nodes or {@code null}. */
    Content with(Genome shown, double[] shownValues) {
        return new Content(shown, shownValues,
                inputLabels != null && inputLabels.size() == shown.inputs() ? inputLabels : null,
                outputLabels != null && outputLabels.size() == shown.outputs() ? outputLabels : null,
                showDisabled, showUnusedInputs);
    }

    String label(int node) {
        if (node < genome.inputs()) {
            return inputLabels == null ? "" : inputLabels.get(node);
        }
        if (node == genome.inputs()) {
            return "bias";
        }
        int output = node - genome.inputs() - 1;
        return outputLabels == null || output >= genome.outputs() ? "" : outputLabels.get(output);
    }
}
