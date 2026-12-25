package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.stream.IntStream;
import lu.unreal.omnius.genome.Genome;
import org.junit.jupiter.api.Test;

/** The rules of the world. {@link EvolutionTest} checks what comes out of them. */
class WorldTest {
    /** Few creatures and little food, so that things happen soon. */
    private static final WorldSettings SMALL = WorldSettings.builder().width(24).height(16)
            .firstCreatures(30).minimumCreatures(10).firstFood(60).foodPerTick(2).build();

    @Test
    void startsWithTheGivenCreaturesAndFood() {
        World world = new World(SMALL, 1);
        assertEquals(new SurvivalStatistics(0, 30, 0, 0, 0, 0, 0, 12), world.statistics());
        assertEquals(60, food(world));
    }

    @Test
    void everythingAddsUpAfterEveryTick() {
        World world = new World(SMALL, 2);
        for (int i = 0; i < 1500; i++) {
            long eatenBefore = world.statistics().foodEaten();
            int foodBefore = food(world);
            world.tick();

            SurvivalStatistics now = world.statistics();
            assertEquals(30 + now.births() + now.newcomers() - now.deaths(), now.population());
            assertEquals(now.population(), world.creatures().size());
            assertTrue(now.population() >= 10);
            assertEquals(Math.min(24 * 16, foodBefore - (now.foodEaten() - eatenBefore) + 2), food(world));

            var cells = new HashSet<Integer>();
            for (Creature creature : world.creatures()) {
                assertTrue(creature.energy() > 0);
                assertTrue(creature.x() >= 0 && creature.x() < 24 && creature.y() >= 0 && creature.y() < 16);
                assertTrue(cells.add(creature.y() * 24 + creature.x()), "two creatures on one cell");
            }
        }
        assertTrue(world.statistics().births() > 0);
        assertTrue(world.statistics().deaths() > 0);
    }

    @Test
    void creaturesStarveWithoutFood() {
        var settings = WorldSettings.builder().width(24).height(16)
                .firstCreatures(30).minimumCreatures(0).firstFood(0).foodPerTick(0).build();
        World world = new World(settings, 3);
        // At most 50 / 0.4 ticks.
        for (int i = 0; i < 125; i++) {
            world.tick();
        }
        assertEquals(0, world.statistics().population());
        assertEquals(30, world.statistics().deaths());
        assertEquals(0, world.statistics().newcomers());
    }

    @Test
    void aTrialHasExactlyTheGivenCreatures() {
        List<Genome> genomes = new World(SMALL, 4).creatures().stream().map(Creature::genome).limit(12).toList();
        World world = World.trial(SMALL, 5, genomes);
        assertEquals(genomes, world.creatures().stream().map(Creature::genome).toList());
        for (int i = 0; i < 1200; i++) {
            world.tick();
        }
        assertEquals(0, world.statistics().births());
        assertEquals(0, world.statistics().newcomers());
    }

    @Test
    void theSeedDecidesEverything() {
        assertEquals(after(800, 6), after(800, 6));
        assertNotEquals(after(800, 6), after(800, 7));
    }

    @Test
    void rejectsImpossibleSettings() {
        var problem = assertThrows(IllegalArgumentException.class,
                () -> WorldSettings.builder().height(16).sight(8).build());
        assertEquals("sight is not possible: 8", problem.getMessage());
    }

    private static SurvivalStatistics after(int ticks, long seed) {
        World world = new World(SMALL, seed);
        for (int i = 0; i < ticks; i++) {
            world.tick();
        }
        return world.statistics();
    }

    private static int food(World world) {
        return (int) IntStream.range(0, 24 * 16).filter(cell -> world.hasFood(cell % 24, cell / 24)).count();
    }
}
