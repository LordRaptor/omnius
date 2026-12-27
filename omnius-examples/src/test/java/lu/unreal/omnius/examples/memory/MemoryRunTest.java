package lu.unreal.omnius.examples.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.neat.Settings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class MemoryRunTest {
    @Test
    void theSameSeedGivesTheSameRun() {
        // A run that is solved, so that the number of generations can differ too.
        MemoryRun first = MemoryRun.train(Level.SHORT_RECALL, Variant.MEMORY, 1, 300);
        MemoryRun second = MemoryRun.train(Level.SHORT_RECALL, Variant.MEMORY, 1, 300);

        assertTrue(first.solved(), first::toString);
        assertEquals(first, second);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void memorySolvesAnEasyLevel(long seed) {
        MemoryRun run = MemoryRun.train(Level.SHORT_RECALL, Variant.MEMORY, seed, 300);

        assertTrue(run.solved(), run::toString);
        assertTrue(run.testShare() >= 0.95, run::toString);
        // It stops as soon as it is solved.
        assertTrue(run.generations() < 300, run::toString);
    }

    @Test
    void withoutMemoryNothingIsSolved() {
        MemoryRun run = MemoryRun.train(Level.SHORT_RECALL, Variant.WITHOUT_MEMORY, 1, 30);

        assertFalse(run.solved(), run::toString);
        assertEquals(30, run.generations());
        assertTrue(run.testShare() < 0.95, run::toString);
    }

    @Test
    void rejectsARunWithoutGenerations() {
        var problem = assertThrows(IllegalArgumentException.class,
                () -> MemoryRun.train(Level.SHORT_RECALL, Variant.MEMORY, 1, 0));
        assertTrue(problem.getMessage().contains("0"), problem::getMessage);
    }

    @ParameterizedTest
    @EnumSource(Variant.class)
    void theVariantsDifferOnlyInMemory(Variant variant) {
        Settings settings = variant.settings();

        assertEquals(3, settings.inputs());
        assertEquals(2, settings.outputs());
        assertEquals(List.of(Activation.TANH), settings.hiddenActivations());
        BrainKind kind = variant == Variant.MEMORY ? BrainKind.withMemory(1) : BrainKind.withoutMemory();
        assertEquals(kind, settings.brainKind());
    }

    @Test
    void theVariantsHaveLabels() {
        assertEquals("without memory", Variant.WITHOUT_MEMORY.label());
        assertEquals("memory", Variant.MEMORY.label());
    }
}
