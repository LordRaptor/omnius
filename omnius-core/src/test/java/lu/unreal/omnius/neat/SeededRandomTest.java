package lu.unreal.omnius.neat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class SeededRandomTest {
    private static long[] draw(SeededRandom random) {
        return LongStream.generate(random::nextLong).limit(20).toArray();
    }

    @Test
    void producesTheXoshiro256PlusPlusSequence() {
        // The published test vector of the algorithm. It pins the meaning of a saved state.
        var random = SeededRandom.fromState(new long[] {1, 2, 3, 4});
        assertEquals(41943041L, random.nextLong());
        assertEquals(58720359L, random.nextLong());
        assertEquals(3588806011781223L, random.nextLong());
        assertEquals(3591011842654386L, random.nextLong());
    }

    @Test
    void sameSeedGivesTheSameNumbers() {
        assertArrayEquals(draw(new SeededRandom(7)), draw(new SeededRandom(7)));
        var first = new HashSet<Long>();
        for (long seed = -50; seed <= 50; seed++) {
            first.add(new SeededRandom(seed).nextLong());
        }
        assertEquals(101, first.size());
    }

    @Test
    void continuesFromASavedState() {
        var random = new SeededRandom(7);
        draw(random);
        random.nextGaussian();
        var restored = SeededRandom.fromState(random.state());
        assertEquals(random.nextGaussian(), restored.nextGaussian());
        assertArrayEquals(draw(random), draw(restored));
    }

    @Test
    void stateIsACopy() {
        var state = new long[] {1, 2, 3, 4};
        var random = SeededRandom.fromState(state);
        state[0] = 99;
        random.state()[1] = 99;
        assertArrayEquals(new long[] {1, 2, 3, 4}, random.state());
    }

    @Test
    void rejectsInvalidStates() {
        for (long[] state : new long[][] {null, {}, {1, 2, 3}, {1, 2, 3, 4, 5}, {0, 0, 0, 0}}) {
            var thrown = assertThrows(IllegalArgumentException.class, () -> SeededRandom.fromState(state));
            assertTrue(thrown.getMessage().contains("state"), thrown.getMessage());
        }
    }

    @Test
    void derivedStreamsRepeatAndDiffer() {
        assertArrayEquals(draw(SeededRandom.derived(7, 3, 5)), draw(SeededRandom.derived(7, 3, 5)));
        var first = new HashSet<Long>();
        int streams = 0;
        for (long seed = 0; seed < 5; seed++) {
            first.add(new SeededRandom(seed).nextLong());
            first.add(SeededRandom.derived(seed).nextLong());
            streams += 2;
            for (long generation = 0; generation < 30; generation++) {
                first.add(SeededRandom.derived(seed, generation).nextLong());
                streams++;
                for (long position = 0; position < 30; position++) {
                    first.add(SeededRandom.derived(seed, generation, position).nextLong());
                    streams++;
                }
            }
        }
        assertEquals(streams, first.size());
    }

    @Test
    void neighbouringDerivedStreamsAreUnrelated() {
        // Unrelated numbers differ in half of their 64 bits on average.
        double bits = 0;
        int pairs = 1000;
        for (int i = 0; i < pairs; i++) {
            bits += Long.bitCount(SeededRandom.derived(1, 2, i).nextLong()
                    ^ SeededRandom.derived(1, 2, i + 1).nextLong());
        }
        assertEquals(32, bits / pairs, 1);
    }

    @Test
    void rejectsNullKeys() {
        assertThrows(IllegalArgumentException.class, () -> SeededRandom.derived(1, (long[]) null));
    }
}
