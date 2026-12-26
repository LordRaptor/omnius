package lu.unreal.omnius.examples.memory;

import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.neat.Settings;

/** The kinds of brains that are compared. They differ only in what they can remember. */
enum Variant {
    WITHOUT_MEMORY("without memory", BrainKind.withoutMemory()),
    MEMORY("memory", BrainKind.withMemory());

    private final String label;
    private final BrainKind kind;

    Variant(String label, BrainKind kind) {
        this.label = label;
        this.kind = kind;
    }

    String label() {
        return label;
    }

    /** The settings of a run: three inputs, two outputs, TANH hidden nodes, otherwise the defaults. */
    Settings settings() {
        return Settings.builder(3, 2, kind).hiddenActivations(List.of(Activation.TANH)).build();
    }
}
