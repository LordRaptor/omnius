package lu.unreal.omnius.species;

import lu.unreal.omnius.genome.Genome;

/**
 * One species of a {@link Speciation}, as it was after an {@link Speciation#assign}.
 *
 * @param id the number of the species, which it keeps as long as it lives
 * @param representative the genome that others are compared with to join, a random one of the members
 * @param size the number of members; a genome listed twice counts twice
 */
public record Species(int id, Genome representative, int size) {
    /** Checks that the id is not negative, and that there is a representative and at least one member. */
    public Species {
        if (id < 0) {
            throw new IllegalArgumentException("id must not be negative: " + id);
        }
        if (representative == null) {
            throw new IllegalArgumentException("representative of species " + id + " must not be null");
        }
        if (size < 1) {
            throw new IllegalArgumentException("size of species " + id + " must be at least 1: " + size);
        }
    }
}
