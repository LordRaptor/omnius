package lu.unreal.omnius.genome;

/**
 * Says where a hidden node came from: which connection was split to create it. Genomes that made the same change
 * have hidden nodes with the same origin.
 *
 * @param connection the innovation number of the split connection
 * @param occurrence 0 for the first node made by splitting that connection, 1 for the second, and so on
 */
public record SplitOrigin(int connection, int occurrence) {
    /** Checks that neither number is negative. */
    public SplitOrigin {
        if (connection < 0) {
            throw new IllegalArgumentException("connection must not be negative: " + connection);
        }
        if (occurrence < 0) {
            throw new IllegalArgumentException("occurrence must not be negative: " + occurrence);
        }
    }
}
