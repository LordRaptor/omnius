package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** Uses the content of the window without opening it. Here, the thread of the test runs the world. */
class SurvivalWindowTest {
    /** Nobody finds food, so everybody starves. */
    private static final WorldSettings BARREN = WorldSettings.builder().width(20).height(20)
            .firstCreatures(5).minimumCreatures(0).firstFood(0).foodPerTick(0).build();

    @Test
    void followsACreatureUntilItDies() throws Exception {
        World world = new World(BARREN, 1);
        var window = new SurvivalWindow(world);
        Creature creature = world.creatures().get(0);
        assertTrue(aboutOf(window).startsWith("Click a creature"), aboutOf(window));

        window.follow(creature.id());
        assertEquals("Creature " + creature.id() + ", generation 0, energy 50", aboutOf(window));

        while (creature.isAlive()) {
            window.tick();
        }
        long death = world.statistics().tick();
        window.tick();
        window.publish();
        assertTrue(aboutOf(window).startsWith("Creature " + creature.id() + " starved at tick " + death + "."),
                aboutOf(window));
    }

    @Test
    void stopsFollowing() throws Exception {
        World world = new World(BARREN, 3);
        var window = new SurvivalWindow(world);
        window.follow(world.creatures().get(0).id());
        window.followNobody();
        assertEquals("Click a creature to follow it.", aboutOf(window));
    }

    @Test
    void closingRunsTheLastTaskAndEndsTheThread() throws Exception {
        var window = new SurvivalWindow(new World(BARREN, 4));
        var saved = new AtomicBoolean();
        window.start();
        window.close(() -> saved.set(true));
        assertTrue(window.awaitEnd(20));
        assertTrue(saved.get());
    }

    @Test
    void anErrorStopsTheWorldAndClosingIsStillSafe() throws Exception {
        var window = new SurvivalWindow(new World(BARREN, 5));
        var saved = new AtomicBoolean();
        window.start();
        window.onWorldThread(() -> {
            throw new QuietException();
        });
        assertTrue(window.awaitEnd(20));
        assertTrue(aboutOf(window).startsWith("The world has stopped and is not saved"), aboutOf(window));

        window.close(() -> saved.set(true));
        assertFalse(saved.get());
    }

    /** Keeps the output of the tests clean. */
    private static final class QuietException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        @Override
        public void printStackTrace() { }
    }

    @Test
    void aClickFindsTheCreatureUnderIt() throws Exception {
        World world = new World(BARREN, 2);
        Creature creature = world.creatures().get(0);
        var window = new SurvivalWindow(world);
        SwingUtilities.invokeAndWait(() -> {
            // Wider than the world, which is then in the middle: 10 pixels per cell, starting at 100.
            window.grid().setSize(400, 200);
            assertEquals(creature.id(), window.grid().nearest(105 + 10 * creature.x(), 5 + 10 * creature.y()).id());
            assertNull(window.grid().nearest(20, 100));
        });
    }

    private static String aboutOf(SurvivalWindow window) throws Exception {
        var text = new AtomicReference<String>();
        SwingUtilities.invokeAndWait(() -> text.set(window.about()));
        return text.get();
    }
}
