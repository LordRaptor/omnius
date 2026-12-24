package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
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
    void forgetsWhatIsNotUsedButKeepsHowUsedNodesCameAbout() {
        var history = new InnovationHistory(4);
        history.connection(0, 3); // 0
        history.node(new SplitOrigin(0, 0)); // 4
        history.connection(0, 4); // 1
        history.connection(4, 3); // 2
        history.node(new SplitOrigin(1, 0)); // 5
        history.connection(1, 3); // 3
        history.node(new SplitOrigin(3, 0)); // 6

        // Node 5 came from connection 1, which leads to node 4, which came from connection 0.
        history.forgetExcept(Set.of(), Set.of(new SplitOrigin(1, 0)));

        assertTrue(history.isNode(5, new SplitOrigin(1, 0)));
        assertTrue(history.isNode(4, new SplitOrigin(0, 0)));
        assertTrue(history.isConnection(0, 0, 3));
        assertTrue(history.isConnection(1, 0, 4));
        assertFalse(history.isConnection(2, 4, 3));
        assertFalse(history.isConnection(3, 1, 3));
        assertFalse(history.isNode(6, new SplitOrigin(3, 0)));
        // Numbers are never given again, not even to the same change.
        assertEquals(4, history.connection(4, 3));
        assertEquals(7, history.node(new SplitOrigin(3, 0)));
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
