package lu.unreal.omnius.examples.survival;

import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;

/** A living creature: a body in the world with a brain that decides what it does. Only its {@link World} changes it. */
public final class Creature {
    /** What a creature senses, in the order of its brain's inputs. */
    public static final List<String> SENSES =
            List.of("food left", "food ahead", "food right", "creature ahead", "energy");
    /** What a creature can do, in the order of its brain's outputs. */
    public static final List<String> ACTIONS = List.of("turn", "move");

    /** Where a creature faces. */
    public enum Direction {
        /** Up. */
        NORTH(0, -1),
        /** To the right. */
        EAST(1, 0),
        /** Down. */
        SOUTH(0, 1),
        /** To the left. */
        WEST(-1, 0);

        final int dx;
        final int dy;

        Direction(int dx, int dy) {
            this.dx = dx;
            this.dy = dy;
        }

        Direction right() {
            return values()[(ordinal() + 1) % 4];
        }

        Direction left() {
            return values()[(ordinal() + 3) % 4];
        }
    }

    private final long id;
    private final int generation;
    private final Brain brain;
    int x;
    int y;
    Direction direction;
    double energy;

    Creature(long id, int generation, Brain brain, int x, int y, Direction direction, double energy) {
        this.id = id;
        this.generation = generation;
        this.brain = brain;
        this.x = x;
        this.y = y;
        this.direction = direction;
        this.energy = energy;
    }

    /** {@return the number of this creature, which no other one in its world ever has} */
    public long id() {
        return id;
    }

    /** {@return how many generations of ancestors it has; 0 for a random creature} */
    public int generation() {
        return generation;
    }

    /** {@return its brain, which runs when the world ticks} */
    public Brain brain() {
        return brain;
    }

    /** {@return its genome} */
    public Genome genome() {
        return brain.genome();
    }

    /** {@return its column, from 0 on the left} */
    public int x() {
        return x;
    }

    /** {@return its row, from 0 at the top} */
    public int y() {
        return y;
    }

    /** {@return where it faces} */
    public Direction direction() {
        return direction;
    }

    /** {@return what it has left to live on} */
    public double energy() {
        return energy;
    }

    /** {@return whether it has any energy left; without, it is no longer in the world} */
    public boolean isAlive() {
        return energy > 0;
    }
}
