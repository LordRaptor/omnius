package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import lu.unreal.omnius.genome.Genome;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Checks that creatures in the default world really evolve: they keep themselves alive and get better at it. */
@Execution(ExecutionMode.CONCURRENT)
class EvolutionTest {
    private static final int TICKS = 4000;
    private static final int GROUP = 100;
    private static final int TRIALS = 3;
    private static final int TRIAL_TICKS = 500;

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void creaturesSustainThemselvesAndGatherMoreFoodThanRandomOnes(long seed) {
        World world = new World(WorldSettings.defaults(), seed);
        List<Genome> random = group(world);

        run(world, TICKS / 2);
        SurvivalStatistics middle = world.statistics();
        run(world, TICKS / 2);
        SurvivalStatistics end = world.statistics();
        assertEquals(middle.newcomers(), end.newcomers(), "random newcomers in the second half");
        assertTrue(end.population() >= GROUP, () -> "too few creatures: " + end);
        assertTrue(end.births() > middle.births(), () -> "no births in the second half: " + end);

        List<Genome> evolved = group(world);
        long foodOfRandom = 0;
        long foodOfEvolved = 0;
        for (int i = 0; i < TRIALS; i++) {
            long trialSeed = 1000 * seed + i;
            foodOfRandom += foodEaten(random, trialSeed);
            foodOfEvolved += foodEaten(evolved, trialSeed);
        }
        assertTrue(foodOfEvolved >= 1.5 * foodOfRandom,
                "evolved creatures ate " + foodOfEvolved + ", random ones " + foodOfRandom);
    }

    /** The world shuffles its creatures all the time, so the first ones are a random choice. */
    private static List<Genome> group(World world) {
        return world.creatures().stream().limit(GROUP).map(Creature::genome).toList();
    }

    /** Puts a group into a fresh world without breeding, the same for both groups. */
    private static long foodEaten(List<Genome> group, long seed) {
        assertEquals(GROUP, group.size());
        World world = World.trial(WorldSettings.defaults(), seed, group);
        run(world, TRIAL_TICKS);
        return world.statistics().foodEaten();
    }

    private static void run(World world, int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.tick();
        }
    }
}
