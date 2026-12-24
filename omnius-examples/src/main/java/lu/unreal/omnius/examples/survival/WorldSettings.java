package lu.unreal.omnius.examples.survival;

/**
 * The rules of a world. Create them with {@link #builder}, and change what you like:
 *
 * <pre>{@code WorldSettings.builder().width(120).foodPerTick(12).build()}</pre>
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

    /** {@return the rules that a new builder has} */
    public static WorldSettings defaults() {
        return builder().build();
    }

    /** {@return a builder that starts with a world in which creatures that search for food well can live} */
    public static Builder builder() {
        return new Builder();
    }

    /** {@return the same rules, but without children and newcomers, to see how well given creatures do} */
    WorldSettings withoutBreeding() {
        var builder = new Builder();
        builder.width = width;
        builder.height = height;
        builder.firstCreatures = firstCreatures;
        builder.minimumCreatures = minimumCreatures;
        builder.firstFood = firstFood;
        builder.foodPerTick = foodPerTick;
        builder.sight = sight;
        builder.foodEnergy = foodEnergy;
        builder.firstEnergy = firstEnergy;
        builder.livingCost = livingCost;
        builder.movingCost = movingCost;
        builder.connectionCost = connectionCost;
        builder.breeding = breeding;
        builder.breedingEnergy = breedingEnergy;
        builder.matingDistance = matingDistance;
        return builder.breeding(false).minimumCreatures(0).build();
    }

    private static boolean isAmount(double value) {
        return value >= 0 && Double.isFinite(value);
    }

    private static void check(boolean valid, String name, Object value) {
        if (!valid) {
            throw new IllegalArgumentException(name + " is not possible: " + value);
        }
    }

    /** Collects the values of new {@link WorldSettings}, whose documentation explains them. All have a default. */
    public static final class Builder {
        private int width = 80;
        private int height = 60;
        private int firstCreatures = 200;
        private int minimumCreatures = 20;
        private int firstFood = 400;
        private int foodPerTick = 8;
        private int sight = 5;
        private double foodEnergy = 20;
        private double firstEnergy = 50;
        private double livingCost = 0.4;
        private double movingCost = 0.2;
        private double connectionCost = 0.002;
        private boolean breeding = true;
        private double breedingEnergy = 100;
        private int matingDistance = 5;

        private Builder() { }

        /**
         * Changes {@link WorldSettings#width()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder width(int value) {
            width = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#height()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder height(int value) {
            height = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#firstCreatures()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder firstCreatures(int value) {
            firstCreatures = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#minimumCreatures()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder minimumCreatures(int value) {
            minimumCreatures = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#firstFood()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder firstFood(int value) {
            firstFood = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#foodPerTick()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder foodPerTick(int value) {
            foodPerTick = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#sight()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder sight(int value) {
            sight = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#foodEnergy()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder foodEnergy(double value) {
            foodEnergy = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#firstEnergy()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder firstEnergy(double value) {
            firstEnergy = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#livingCost()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder livingCost(double value) {
            livingCost = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#movingCost()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder movingCost(double value) {
            movingCost = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#connectionCost()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder connectionCost(double value) {
            connectionCost = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#breeding()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder breeding(boolean value) {
            breeding = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#breedingEnergy()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder breedingEnergy(double value) {
            breedingEnergy = value;
            return this;
        }

        /**
         * Changes {@link WorldSettings#matingDistance()}.
         *
         * @param value the new value
         * @return this builder
         */
        public Builder matingDistance(int value) {
            matingDistance = value;
            return this;
        }

        /**
         * Creates the rules. Later changes to this builder don't affect them.
         *
         * @return the rules
         * @throws IllegalArgumentException if a value is not possible
         */
        public WorldSettings build() {
            return new WorldSettings(width, height, firstCreatures, minimumCreatures, firstFood, foodPerTick, sight,
                    foodEnergy, firstEnergy, livingCost, movingCost, connectionCost, breeding, breedingEnergy,
                    matingDistance);
        }
    }
}
