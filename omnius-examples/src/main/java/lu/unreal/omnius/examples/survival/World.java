package lu.unreal.omnius.examples.survival;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.examples.survival.Creature.Direction;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * A small world in which creatures evolve without scores or generations. They search for food, have a child when they
 * have enough energy, and die when they have none left. Whoever finds more food has more children; that is all the
 * selection there is.
 *
 * <p>The world holds its creatures and decides who breeds and when. The library only makes genomes and runs brains.
 *
 * <p>The same settings and seed always give the same world. Not thread-safe, like the {@link Neat} in it.
 */
public final class World {
    /** How often the innovation history is cleaned up, in ticks. */
    private static final int FORGETTING_INTERVAL = 1000;
    /** A brain turns its creature if the output is further from 0 than this. */
    private static final double TURN_THRESHOLD = 0.3;

    private final WorldSettings settings;
    private final Neat neat;
    /** The generator of the {@link Neat}, used for all chance in this world, so that saving the Neat covers it. */
    private final SeededRandom random;
    private final List<Creature> creatures = new ArrayList<>();
    /** Who is on each cell, row by row, or {@code null}. Finds neighbours without searching all creatures. */
    private final Creature[] occupants;
    /** Which cells have food, row by row. */
    private final boolean[] food;
    private int foodCount;

    private long tick;
    private long births;
    private long deaths;
    private long newcomers;
    private long foodEaten;
    private long nextId;

    // Reused by all creatures, so that thinking allocates no memory.
    private final double[] senses = new double[Creature.SENSES.size()];
    private final double[] actions = new double[Creature.ACTIONS.size()];

    /**
     * Creates a world with random creatures.
     *
     * @param settings the rules
     * @param seed decides everything that is left to chance
     */
    public World(WorldSettings settings, long seed) {
        this(settings, Neat.create(brainSettings(), seed));
        growFood(settings.firstFood());
        for (int i = 0; i < settings.firstCreatures(); i++) {
            addAnywhere(neat.newGenome());
        }
    }

    private World(WorldSettings settings, Neat neat) {
        this.settings = settings;
        this.neat = neat;
        random = neat.random();
        occupants = new Creature[settings.width() * settings.height()];
        food = new boolean[settings.width() * settings.height()];
    }

    /**
     * Creates a world without breeding and newcomers, to see how well given creatures do. Their genomes can come from
     * any world. Worlds with the same settings and seed, and equally many creatures, start with the same food and the
     * same places.
     *
     * @param settings the rules, of which those about breeding and the first creatures don't matter
     * @param seed decides everything that is left to chance
     * @param genomes the genome of each creature
     * @return the world
     */
    public static World trial(WorldSettings settings, long seed, List<Genome> genomes) {
        World world = new World(settings.withoutBreeding(), Neat.create(brainSettings(), seed));
        world.growFood(settings.firstFood());
        genomes.forEach(world::addAnywhere);
        return world;
    }

    /**
     * Loads a world that {@link #toJson} saved. It continues exactly where the saved one was.
     *
     * @param json the JSON text
     * @return the world
     * @throws SaveFormatException if the text is not a saved world, is damaged or belongs to another version
     */
    public static World fromJson(String json) {
        try {
            return restore(WorldSave.fromJson(json));
        } catch (SaveFormatException e) {
            throw e;
        } catch (RuntimeException e) {
            // Something is missing or impossible. An example can leave it at that.
            throw new SaveFormatException("this saved world is damaged: " + e.getMessage(), e);
        }
    }

    private static World restore(WorldSave save) {
        World world = new World(save.settings(), Neat.fromJson(save.neat().toString()));
        world.tick = save.tick();
        world.births = save.births();
        world.deaths = save.deaths();
        world.newcomers = save.newcomers();
        world.foodEaten = save.foodEaten();
        world.nextId = save.nextId();
        for (int cell : save.food()) {
            world.food[Objects.checkIndex(cell, world.food.length)] = true;
        }
        world.foodCount = save.food().length;
        for (WorldSave.SavedCreature saved : save.creatures()) {
            Creature creature = saved.restore();
            int cell = world.cell(creature.x, creature.y);
            if (cell != creature.y * world.settings.width() + creature.x) {
                throw new IllegalArgumentException("creature " + creature.id() + " is outside the world");
            }
            if (world.occupants[cell] != null) {
                throw new IllegalArgumentException("two creatures are on the same cell");
            }
            world.occupants[cell] = creature;
            world.creatures.add(creature);
        }
        return world;
    }

    /**
     * Saves everything in this world. Call it between two ticks.
     *
     * @return the JSON text, for {@link #fromJson}
     */
    public String toJson() {
        int[] cellsWithFood = IntStream.range(0, food.length).filter(cell -> food[cell]).toArray();
        return new WorldSave(WorldSave.FORMAT, WorldSave.VERSION, settings, WorldSave.document(neat.toJson()), tick,
                births, deaths, newcomers, foodEaten, nextId, cellsWithFood,
                creatures.stream().map(WorldSave.SavedCreature::of).toList()).toJson();
    }

    /** What all brains have in common. */
    private static Settings brainSettings() {
        return Settings.builder(Creature.SENSES.size(), Creature.ACTIONS.size(), BrainKind.withMemory())
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU))
                // Between -1 and 1, so that an action has two directions, such as left and right.
                .outputActivation(Activation.TANH)
                // Lets brains shrink too: without it, the cost of connections could not make them smaller.
                .removeConnectionProbability(0.04)
                .build();
    }

    /** Lets every creature sense, think and act once, in random order. Then food grows. */
    public void tick() {
        tick++;
        // A new order every time, so that nobody always gets to the food first.
        Collections.shuffle(creatures, random);
        var children = new ArrayList<Creature>();
        for (Creature creature : creatures) {
            think(creature);
            act(creature);
            if (!creature.isAlive()) {
                occupants[cell(creature.x, creature.y)] = null;
                deaths++;
            } else if (settings.breeding() && creature.energy >= settings.breedingEnergy()) {
                Creature child = breed(creature);
                if (child != null) {
                    children.add(child);
                }
            }
        }
        creatures.removeIf(creature -> !creature.isAlive());
        creatures.addAll(children);

        while (creatures.size() < settings.minimumCreatures()) {
            addAnywhere(neat.newGenome());
            newcomers++;
        }
        growFood(settings.foodPerTick());
        if (settings.breeding() && tick % FORGETTING_INTERVAL == 0) {
            neat.forgetExcept(creatures.stream().map(Creature::genome).toList());
        }
    }

    private void think(Creature creature) {
        senses[0] = 0;
        senses[1] = 0;
        senses[2] = 0;
        Direction ahead = creature.direction;
        forEachCellInSight(settings, creature.x, creature.y, ahead, (cell, forward, side) -> {
            if (food[cell]) {
                // Everything in sight is ahead, or further to one side than ahead.
                int sense = Math.abs(side) <= forward ? 1 : side < 0 ? 0 : 2;
                senses[sense] = Math.max(senses[sense], 1.0 / (forward + Math.abs(side)));
            }
        });
        senses[3] = occupants[cell(creature.x + ahead.dx, creature.y + ahead.dy)] == null ? 0 : 1;
        senses[4] = creature.energy / settings.breedingEnergy();
        creature.brain().tick(senses, actions);
    }

    /** Receives a cell, counted row by row, and how many steps ahead and to the right it is; left is negative. */
    interface SeenCell {
        void accept(int cell, int forward, int side);
    }

    /** Goes through all cells that a creature sees: those ahead and beside it, but not its own or any behind. */
    static void forEachCellInSight(WorldSettings settings, int x, int y, Direction ahead, SeenCell action) {
        Direction right = ahead.right();
        for (int forward = 0; forward <= settings.sight(); forward++) {
            for (int side = -settings.sight(); side <= settings.sight(); side++) {
                if (forward != 0 || side != 0) {
                    action.accept(cell(settings, x + forward * ahead.dx + side * right.dx,
                            y + forward * ahead.dy + side * right.dy), forward, side);
                }
            }
        }
    }

    private void act(Creature creature) {
        double turn = actions[0];
        double move = actions[1];
        creature.energy -= settings.livingCost()
                + settings.connectionCost() * creature.genome().connections().size();
        if (turn < -TURN_THRESHOLD) {
            creature.direction = creature.direction.left();
        } else if (turn > TURN_THRESHOLD) {
            creature.direction = creature.direction.right();
        }
        if (move > 0) {
            creature.energy -= settings.movingCost();
            step(creature);
        }
        eat(creature);
    }

    /** Moves one cell ahead, unless somebody is there. */
    private void step(Creature creature) {
        int x = Math.floorMod(creature.x + creature.direction.dx, settings.width());
        int y = Math.floorMod(creature.y + creature.direction.dy, settings.height());
        int target = cell(x, y);
        if (occupants[target] != null) {
            return;
        }
        occupants[cell(creature.x, creature.y)] = null;
        occupants[target] = creature;
        creature.x = x;
        creature.y = y;
    }

    /** Eats what is on the creature's cell, if anything. */
    private void eat(Creature creature) {
        int cell = cell(creature.x, creature.y);
        if (food[cell]) {
            food[cell] = false;
            foodCount--;
            foodEaten++;
            creature.energy += settings.foodEnergy();
        }
    }

    /**
     * Puts a child on a free cell next to its parent, or returns {@code null} if there is none. The parent gives half
     * of its energy; a mate gives only its genes, and without one the child is a mutated copy of the parent.
     */
    private Creature breed(Creature parent) {
        Direction direction = Direction.values()[random.nextInt(4)];
        for (int i = 0; i < 4; i++) {
            int x = parent.x + direction.dx;
            int y = parent.y + direction.dy;
            if (occupants[cell(x, y)] == null) {
                Creature mate = findMate(parent);
                Genome genome = mate == null ? neat.mutate(parent.genome())
                        : neat.breed(parent.genome(), mate.genome());
                int generation = 1 + Math.max(parent.generation(), mate == null ? 0 : mate.generation());
                parent.energy /= 2;
                births++;
                return place(genome, generation, x, y, direction, parent.energy);
            }
            direction = direction.right();
        }
        return null;
    }

    /**
     * Finds the nearest creature that is similar enough, or returns {@code null}. Among equally near ones it is the
     * first in reading order. That favours those further up a little, but it is simple and always the same.
     */
    private Creature findMate(Creature parent) {
        Creature nearest = null;
        int nearestDistance = Integer.MAX_VALUE;
        int reach = settings.matingDistance();
        for (int dy = -reach; dy <= reach; dy++) {
            for (int dx = -reach; dx <= reach; dx++) {
                Creature other = occupants[cell(parent.x + dx, parent.y + dy)];
                int distance = Math.abs(dx) + Math.abs(dy);
                if (other != null && other != parent && distance < nearestDistance
                        && neat.compatible(parent.genome(), other.genome())) {
                    nearest = other;
                    nearestDistance = distance;
                }
            }
        }
        return nearest;
    }

    /** Puts a creature without ancestors on a random free cell. */
    private void addAnywhere(Genome genome) {
        if (creatures.size() == occupants.length) {
            throw new IllegalArgumentException("there is no room for more than " + occupants.length + " creatures");
        }
        int cell;
        do {
            cell = random.nextInt(occupants.length);
        } while (occupants[cell] != null);
        creatures.add(place(genome, 0, cell % settings.width(), cell / settings.width(),
                Direction.values()[random.nextInt(4)], settings.firstEnergy()));
    }

    private Creature place(Genome genome, int generation, int x, int y, Direction direction, double energy) {
        var creature = new Creature(nextId++, generation, Brain.of(genome), Math.floorMod(x, settings.width()),
                Math.floorMod(y, settings.height()), direction, energy);
        occupants[cell(x, y)] = creature;
        return creature;
    }

    private void growFood(int pieces) {
        for (int i = 0; i < pieces && foodCount < food.length; i++) {
            int cell;
            do {
                cell = random.nextInt(food.length);
            } while (food[cell]);
            food[cell] = true;
            foodCount++;
        }
    }

    /** {@return the index of a cell; beyond an edge, the world continues on the other side} */
    private int cell(int x, int y) {
        return cell(settings, x, y);
    }

    private static int cell(WorldSettings settings, int x, int y) {
        return Math.floorMod(y, settings.height()) * settings.width() + Math.floorMod(x, settings.width());
    }

    /** {@return the rules} */
    public WorldSettings settings() {
        return settings;
    }

    /** {@return the living creatures, in no particular order; the list doesn't change, but the creatures do} */
    public List<Creature> creatures() {
        return List.copyOf(creatures);
    }

    /**
     * Says whether a cell has food.
     *
     * @param x its column
     * @param y its row
     * @return whether there is food
     */
    public boolean hasFood(int x, int y) {
        return food[cell(x, y)];
    }

    /** {@return what happened so far} */
    public SurvivalStatistics statistics() {
        return new SurvivalStatistics(tick, creatures.size(), births, deaths, newcomers, foodEaten,
                creatures.stream().mapToInt(Creature::generation).max().orElse(0),
                creatures.stream().mapToInt(creature -> creature.genome().connections().size()).average().orElse(0));
    }
}
