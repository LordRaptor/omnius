package lu.unreal.omnius.examples.survival;

/**
 * The rules of a world. Start from {@link #defaults()} and change what you like.
 *
 * @param width the cells from left to right; creatures that leave on one side come back on the other
 * @param height the cells from top to bottom, joined in the same way
 * @param firstCreatures how many random creatures the world starts with
 * @param minimumCreatures random newcomers are added while fewer creatures than this are left; 0 for never
 * @param firstFood how many cells have food at the start
 * @param foodPerTick how many pieces of food grow in every tick, on random cells that have none
 * @param sight how many cells ahead and to the sides a creature sees
 * @param foodEnergy the energy in one piece of food
 * @param firstEnergy the energy of random creatures
 * @param livingCost the energy each creature loses in every tick
 * @param movingCost the energy each step costs on top of that
 * @param connectionCost the energy each connection of a genome costs per tick, so that brains don't grow for
 *        nothing
 * @param breeding whether creatures have children at all
 * @param breedingEnergy the energy at which a creature has a child, which receives half of it
 * @param matingDistance how many cells away a mate can be
 */
public record WorldSettings(int width, int height, int firstCreatures, int minimumCreatures, int firstFood,
        int foodPerTick, int sight, double foodEnergy, double firstEnergy, double livingCost, double movingCost,
        double connectionCost, boolean breeding, double breedingEnergy, int matingDistance) {
    /** Checks the values that would break a world. */
    public WorldSettings {
        check(width >= 1 && height >= 1 && (long) width * height <= 1_000_000, "size", width + " x " + height);
        check(firstCreatures >= 0 && firstCreatures <= width * height, "firstCreatures", firstCreatures);
        check(minimumCreatures >= 0 && minimumCreatures <= width * height, "minimumCreatures", minimumCreatures);
        check(firstFood >= 0 && firstFood <= width * height, "firstFood", firstFood);
        check(foodPerTick >= 0, "foodPerTick", foodPerTick);
        check(sight >= 1 && 2 * sight < Math.min(width, height), "sight", sight);
        check(isAmount(foodEnergy), "foodEnergy", foodEnergy);
        check(isAmount(firstEnergy) && firstEnergy > 0, "firstEnergy", firstEnergy);
        check(isAmount(livingCost), "livingCost", livingCost);
        check(isAmount(movingCost), "movingCost", movingCost);
        check(isAmount(connectionCost), "connectionCost", connectionCost);
        check(isAmount(breedingEnergy) && breedingEnergy > 0, "breedingEnergy", breedingEnergy);
        check(matingDistance >= 0 && 2 * matingDistance < Math.min(width, height), "matingDistance", matingDistance);
    }

    /** {@return a world in which creatures that search for food well can live, and random ones hardly} */
    public static WorldSettings defaults() {
        return new WorldSettings(80, 60, 200, 20, 400, 8, 5, 20, 50, 0.4, 0.2, 0.002, true, 100, 5);
    }

    /** {@return the same rules, but without children and newcomers, to see how well given creatures do} */
    public WorldSettings withoutBreeding() {
        return new WorldSettings(width, height, firstCreatures, 0, firstFood, foodPerTick, sight, foodEnergy,
                firstEnergy, livingCost, movingCost, connectionCost, false, breedingEnergy, matingDistance);
    }

    private static boolean isAmount(double value) {
        return value >= 0 && Double.isFinite(value);
    }

    private static void check(boolean valid, String name, Object value) {
        if (!valid) {
            throw new IllegalArgumentException(name + " is not possible: " + value);
        }
    }
}
