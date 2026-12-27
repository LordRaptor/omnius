package lu.unreal.omnius.viewer.internal;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;

/** Hands over what to show from any thread to the one that draws. The views document its methods. */
public final class ContentHolder {
    private final AtomicReference<Content> content =
            new AtomicReference<>(new Content(null, null, null, null, true, true));

    /** Creates a holder without a genome. */
    public ContentHolder() { }

    /** {@return what to show now} */
    public Content get() {
        return content.get();
    }

    /**
     * Shows a genome, without node values.
     *
     * @param genome the genome
     */
    public void showGenome(Genome genome) {
        if (genome == null) {
            throw new IllegalArgumentException("genome must not be null");
        }
        content.updateAndGet(old -> old.with(genome, null));
    }

    /**
     * Shows a brain with a copy of the current values of its nodes.
     *
     * @param brain the brain
     */
    public void showBrain(Brain brain) {
        if (brain == null) {
            throw new IllegalArgumentException("brain must not be null");
        }
        Genome genome = brain.genome();
        double[] values = brain.nodeValues();
        content.updateAndGet(old -> old.with(genome, values));
    }

    /** Shows nothing, but keeps the labels. */
    public void clear() {
        content.updateAndGet(old -> new Content(null, null, old.inputLabels(), old.outputLabels(), old.showDisabled(),
                old.showUnusedInputs()));
    }

    /**
     * Names the inputs.
     *
     * @param labels one label per input, or none
     */
    public void setInputLabels(List<String> labels) {
        List<String> copy = copy(labels, "input");
        content.updateAndGet(old -> {
            if (old.genome() != null) {
                checkCount(copy, old.genome().inputs(), "input");
            }
            return new Content(old.genome(), old.values(), copy, old.outputLabels(), old.showDisabled(),
                    old.showUnusedInputs());
        });
    }

    /**
     * Names the outputs.
     *
     * @param labels one label per output, or none
     */
    public void setOutputLabels(List<String> labels) {
        List<String> copy = copy(labels, "output");
        content.updateAndGet(old -> {
            if (old.genome() != null) {
                checkCount(copy, old.genome().outputs(), "output");
            }
            return new Content(old.genome(), old.values(), old.inputLabels(), copy, old.showDisabled(),
                    old.showUnusedInputs());
        });
    }

    /**
     * Shows or hides disabled connections.
     *
     * @param show whether to draw them
     */
    public void setShowDisabled(boolean show) {
        content.updateAndGet(old ->
                new Content(old.genome(), old.values(), old.inputLabels(), old.outputLabels(), show,
                        old.showUnusedInputs()));
    }

    /**
     * Shows or hides unused inputs.
     *
     * @param show whether to draw inputs without a connection that is drawn
     */
    public void setShowUnusedInputs(boolean show) {
        content.updateAndGet(old ->
                new Content(old.genome(), old.values(), old.inputLabels(), old.outputLabels(), old.showDisabled(),
                        show));
    }

    /** {@return a copy, or {@code null} for an empty list} */
    private static List<String> copy(List<String> labels, String side) {
        if (labels == null || labels.stream().anyMatch(label -> label == null)) {
            throw new IllegalArgumentException(side + " labels must not be or contain null: " + labels);
        }
        return labels.isEmpty() ? null : List.copyOf(labels);
    }

    private static void checkCount(List<String> labels, int count, String side) {
        if (labels != null && labels.size() != count) {
            throw new IllegalArgumentException("the genome has " + count + " " + side + "s, but there are "
                    + labels.size() + " " + side + " labels: " + labels);
        }
    }
}
