package lu.unreal.omnius.examples.memory;

import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.neat.Settings;

/** The kinds of brains that are compared. They differ only in what they can remember, and for how long. */
enum Variant {
    WITHOUT_MEMORY("without memory", BrainKind.withoutMemory()),
    MEMORY("memory", BrainKind.withMemory()),
    /** Like {@link #MEMORY}, and evolution also changes how slowly the nodes forget. */
    KEEP("memory with keep", BrainKind.withMemory());

    // Chosen from 0.03, 0.1 and 0.3 on the seeds 1 to 10, as the one that solves the most runs.
    private static final double CHANGE_KEEP_PROBABILITY = 0.3;

    private final String label;
    private final BrainKind kind;

    Variant(String label, BrainKind kind) {
        this.label = label;
        this.kind = kind;
    }

    String label() {
        return label;
    }

    /**
     * The settings of a run: three inputs, two outputs, TANH hidden nodes, for {@link #KEEP} the probability of a change
     * of keep, otherwise the defaults.
     */
    Settings settings() {
        return Settings.builder(3, 2, kind)
                .hiddenActivations(List.of(Activation.TANH))
                .changeKeepProbability(this == KEEP ? CHANGE_KEEP_PROBABILITY : 0)
                .build();
    }
}
