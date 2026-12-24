package lu.unreal.omnius.neat;

import java.util.random.RandomGenerator;

/**
 * The random number generator of this library. The same seed always gives the same numbers, and its state can be
 * saved and restored exactly. It implements the xoshiro256++ algorithm by David Blackman and Sebastiano Vigna.
 *
 * <p>Not suited for cryptography, and not thread-safe.
 */
public final class SeededRandom implements RandomGenerator {
    /** The increment of the SplitMix64 sequence, which turns one number into well mixed ones. */
    private static final long GOLDEN_GAMMA = 0x9E3779B97F4A7C15L;

    private long s0;
    private long s1;
    private long s2;
    private long s3;

    /**
     * Creates a generator. Any seed is fine, and similar seeds give unrelated numbers.
     *
     * @param seed decides which numbers follow
     */
    public SeededRandom(long seed) {
        // Four different inputs to a one-to-one function, so at most one of the words can be 0.
        this(mix(seed + GOLDEN_GAMMA), mix(seed + 2 * GOLDEN_GAMMA), mix(seed + 3 * GOLDEN_GAMMA),
                mix(seed + 4 * GOLDEN_GAMMA));
    }

    private SeededRandom(long s0, long s1, long s2, long s3) {
        this.s0 = s0;
        this.s1 = s1;
        this.s2 = s2;
        this.s3 = s3;
    }

    /**
     * Creates a generator that continues where another one was when its state was taken.
     *
     * @param state what {@link #state()} returned
     * @return the generator
     * @throws IllegalArgumentException if the state is not four numbers or all of them are 0
     */
    public static SeededRandom fromState(long[] state) {
        if (state == null || state.length != 4) {
            throw new IllegalArgumentException("state must have 4 numbers: "
                    + (state == null ? "null" : "it has " + state.length));
        }
        if ((state[0] | state[1] | state[2] | state[3]) == 0) {
            throw new IllegalArgumentException("state must not be all 0");
        }
        return new SeededRandom(state[0], state[1], state[2], state[3]);
    }

    /**
     * Creates a stream of its own for one part of a task, such as one genome of one generation. The same seed and
     * keys always give the same numbers, whatever else has been drawn; other keys, or the same keys in another
     * order, give unrelated numbers.
     *
     * @param seed the seed of the whole task
     * @param keys the numbers that identify the part
     * @return a new generator
     * @throws IllegalArgumentException if the keys are {@code null}
     */
    public static SeededRandom derived(long seed, long... keys) {
        if (keys == null) {
            throw new IllegalArgumentException("keys must not be null");
        }
        long mixed = mix(seed + GOLDEN_GAMMA);
        for (long key : keys) {
            // Mixing before adding the key makes the order matter, also between the seed and the first key.
            mixed = mix(mix(mixed + GOLDEN_GAMMA) + key);
        }
        return new SeededRandom(mixed);
    }

    /**
     * Returns what is needed to continue later. If you save it as JSON, write the numbers as strings, because many
     * JSON tools round 64-bit numbers.
     *
     * @return a copy of the state, four numbers from which {@link #fromState} restores this generator
     */
    public long[] state() {
        return new long[] {s0, s1, s2, s3};
    }

    @Override
    public long nextLong() {
        long result = Long.rotateLeft(s0 + s3, 23) + s0;
        long t = s1 << 17;
        s2 ^= s0;
        s3 ^= s1;
        s1 ^= s2;
        s0 ^= s3;
        s2 ^= t;
        s3 = Long.rotateLeft(s3, 45);
        return result;
    }

    /** The output function of SplitMix64. */
    private static long mix(long value) {
        long z = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }
}
