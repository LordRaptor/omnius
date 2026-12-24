package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import lu.unreal.omnius.genome.SplitOrigin;
import org.junit.jupiter.api.Test;

class InnovationHistoryTest {
    @Test
    void numbersConnectionsByTheirEnds() {
        var history = new InnovationHistory(4);
        assertEquals(0, history.connection(0, 3));
        assertEquals(1, history.connection(3, 0));
        assertEquals(2, history.connection(1, 3));
        assertEquals(0, history.connection(0, 3));
        assertEquals(1, history.connection(3, 0));
    }

    @Test
    void numbersHiddenNodesByTheirOrigin() {
        var history = new InnovationHistory(4);
        assertEquals(4, history.node(new SplitOrigin(7, 0)));
        assertEquals(5, history.node(new SplitOrigin(7, 1)));
        assertEquals(6, history.node(new SplitOrigin(2, 0)));
        assertEquals(4, history.node(new SplitOrigin(7, 0)));
    }

    @Test
    void stopsWhenTheConnectionNumbersRunOut() {
        var history = new InnovationHistory(Integer.MAX_VALUE - 1, 4);
        assertEquals(Integer.MAX_VALUE - 1, history.connection(0, 3));
        assertThrows(IllegalStateException.class, () -> history.connection(1, 3));
        assertEquals(Integer.MAX_VALUE - 1, history.connection(0, 3));
    }

    @Test
    void stopsWhenTheNodeIdsRunOut() {
        var history = new InnovationHistory(Integer.MAX_VALUE - 1);
        assertEquals(Integer.MAX_VALUE - 1, history.node(new SplitOrigin(0, 0)));
        assertThrows(IllegalStateException.class, () -> history.node(new SplitOrigin(1, 0)));
    }
}
