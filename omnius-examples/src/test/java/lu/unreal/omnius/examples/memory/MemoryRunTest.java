package lu.unreal.omnius.examples.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MemoryRunTest {
    @Test
    void theSameSeedGivesTheSameRun() {
        MemoryRun first = MemoryRun.train(Level.SHORT_COUNTING, Variant.MEMORY, 2, 10);
        MemoryRun second = MemoryRun.train(Level.SHORT_COUNTING, Variant.MEMORY, 2, 10);

        assertEquals(first, second);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void memorySolvesAnEasyLevel(long seed) {
        MemoryRun run = MemoryRun.train(Level.SHORT_RECALL, Variant.MEMORY, seed, 300);

        assertTrue(run.solved(), run::toString);
        assertTrue(run.testShare() >= 0.95, run::toString);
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

    @Test
    void theVariantsHaveLabels() {
        assertEquals("without memory", Variant.WITHOUT_MEMORY.label());
        assertEquals("memory", Variant.MEMORY.label());
    }
}
