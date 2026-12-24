package lu.unreal.omnius.examples.survival;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSplitPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import javax.swing.WindowConstants;
import lu.unreal.omnius.viewer.GenomeView;

/**
 * Shows a running world. Clicking a creature shows its brain while it lives.
 *
 * <p>Two threads share the work. The world thread owns the world: only it ticks, reads and saves it. After ticking, it
 * hands a {@link Snapshot} to Swing's thread, which draws that and never touches the world itself.
 */
final class SurvivalWindow {
    /** The speeds to choose from, in ticks per second. The last one is out of reach: as fast as possible. */
    private static final int[] SPEEDS = {1, 2, 5, 10, 20, 50, 100, 200, 500, 1000, 1_000_000};
    private static final int FIRST_SPEED = 3;
    /** How long the world thread waits before it looks again whether ticks are due. */
    private static final long WAIT_MILLIS = 20;
    /** At high speeds, it shows what it did this often. */
    private static final long WORK_NANOS = TimeUnit.MILLISECONDS.toNanos(20);
    private static final String INVITATION = "Click a creature to follow it.";

    /** All that Swing's thread needs to know about the world at one moment. */
    record Snapshot(WorldSettings settings, SurvivalStatistics statistics, boolean[] food, List<GridView.Dot> creatures,
            GridView.Dot followed, String about) { }

    // Used by the world thread only.
    private final World world;
    private Creature followed;
    private String about = INVITATION;
    private long lastAdvance;
    private double ticksDue;

    // Shared by both threads.
    /** Ignores what it is given after it has been shut down, so that nobody has to ask first. */
    private final ScheduledThreadPoolExecutor worldThread = new ScheduledThreadPoolExecutor(1,
            task -> new Thread(task, "world"), new ThreadPoolExecutor.DiscardPolicy());
    private final AtomicReference<Snapshot> next = new AtomicReference<>();
    private volatile boolean paused;
    private volatile int speed = SPEEDS[FIRST_SPEED];
    private final GenomeView brainView = new GenomeView();

    // Used by Swing's thread only.
    private final GridView grid = new GridView(id -> onWorldThread(() -> follow(id)),
            () -> onWorldThread(this::followNobody));
    private final JLabel aboutLabel = new JLabel(about);
    private final JLabel[] numbers = new JLabel[8];
    private final JComponent content;

    /** Prepares everything but the window itself, which needs a screen. */
    SurvivalWindow(World world) {
        this.world = world;
        // Closing ends the thread at once, even if the next look at the world is planned already.
        worldThread.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        brainView.setInputLabels(Creature.SENSES);
        brainView.setOutputLabels(Creature.ACTIONS);
        content = createContent();
        publish();
    }

    /**
     * Opens a window and runs the world until the window is closed. Don't use the world anywhere else after this.
     *
     * @param world the world
     * @param whenClosed runs at the end, on the thread that ran the world, unless an error has stopped it before
     */
    static void open(World world, Runnable whenClosed) {
        SwingUtilities.invokeLater(() -> {
            useSystemLook();
            var window = new SurvivalWindow(world);
            var frame = new JFrame("Survival");
            frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            frame.addWindowListener(new WindowAdapter() {
                @Override
                public void windowClosed(WindowEvent event) {
                    window.close(whenClosed);
                }
            });
            frame.add(window.content());
            frame.pack();
            frame.setLocationByPlatform(true);
            frame.setVisible(true);
            window.start();
        });
    }

    static void useSystemLook() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | UnsupportedLookAndFeelException e) {
            // Java's own look is fine, too.
        }
    }

    // What the world thread does.

    void start() {
        onWorldThread(() -> {
            lastAdvance = System.nanoTime();
            advance();
        });
    }

    /** Lets the world thread finish what it was given before, run a last task, and end. With it, the program ends. */
    void close(Runnable whenClosed) {
        onWorldThread(() -> {
            try {
                whenClosed.run();
            } finally {
                worldThread.shutdown();
            }
        });
    }

    /** Hands a task to the world thread, which does everything in the order it was given. */
    void onWorldThread(Runnable task) {
        worldThread.execute(() -> guarded(task));
    }

    /** {@return whether the world thread ended within some seconds} */
    boolean awaitEnd(int seconds) throws InterruptedException {
        return worldThread.awaitTermination(seconds, TimeUnit.SECONDS);
    }

    /** Without this, the executor would keep an exception to itself, and the world would just stand still. */
    private void guarded(Runnable task) {
        try {
            task.run();
        } catch (RuntimeException | Error e) {
            worldThread.shutdown();
            e.printStackTrace();
            SwingUtilities.invokeLater(() -> aboutLabel.setText("The world has stopped and is not saved: " + e));
        }
    }

    /** Runs as many ticks as the speed asks for since the last call, and plans the next call. */
    private void advance() {
        long now = System.nanoTime();
        double seconds = (now - lastAdvance) / 1e9;
        lastAdvance = now;
        boolean behind = false;
        if (!paused) {
            ticksDue += seconds * speed;
            if (ticksDue >= 1) {
                while (ticksDue >= 1 && !behind) {
                    tick();
                    ticksDue--;
                    behind = System.nanoTime() - now > WORK_NANOS;
                }
                publish();
            }
        }
        if (behind) {
            // Too fast for this computer. Don't try to catch up, but don't wait either.
            ticksDue = 0;
        }
        worldThread.schedule(() -> guarded(this::advance), behind ? 0 : WAIT_MILLIS, TimeUnit.MILLISECONDS);
    }

    void tick() {
        world.tick();
        if (followed != null && !followed.isAlive()) {
            about = "Creature " + followed.id() + " starved at tick " + world.statistics().tick()
                    + ". Click another one.";
            brainView.showBrain(followed.brain());
            followed = null;
        }
    }

    void follow(long id) {
        world.creatures().stream().filter(creature -> creature.id() == id).findFirst().ifPresentOrElse(
                creature -> followed = creature,
                () -> {
                    if (followed == null) {
                        about = "Creature " + id + " has just starved. Click another one.";
                    }
                });
        publish();
    }

    void followNobody() {
        followed = null;
        about = INVITATION;
        brainView.clear();
        publish();
    }

    /** Hands the current state to Swing's thread. If that is busy, it only gets the latest one. */
    void publish() {
        WorldSettings settings = world.settings();
        var food = new boolean[settings.width() * settings.height()];
        for (int cell = 0; cell < food.length; cell++) {
            food[cell] = world.hasFood(cell % settings.width(), cell / settings.width());
        }
        if (followed != null) {
            about = String.format("Creature %d, generation %d, energy %.0f", followed.id(), followed.generation(),
                    followed.energy());
            brainView.showBrain(followed.brain());
        }
        var snapshot = new Snapshot(settings, world.statistics(), food,
                world.creatures().stream().map(GridView.Dot::of).toList(),
                followed == null ? null : GridView.Dot.of(followed), about);
        if (next.getAndSet(snapshot) == null) {
            SwingUtilities.invokeLater(() -> show(next.getAndSet(null)));
        }
    }

    // What Swing's thread does.

    JComponent content() {
        return content;
    }

    GridView grid() {
        return grid;
    }

    /** {@return the line about the followed creature} */
    String about() {
        return aboutLabel.getText();
    }

    private void show(Snapshot snapshot) {
        SurvivalStatistics now = snapshot.statistics();
        numbers[0].setText(String.format("%,d", now.tick()));
        numbers[1].setText(String.format("%,d", now.population()));
        numbers[2].setText(String.format("%,d", now.births()));
        numbers[3].setText(String.format("%,d", now.deaths()));
        numbers[4].setText(String.format("%,d", now.newcomers()));
        numbers[5].setText(String.format("%,d", now.foodEaten()));
        numbers[6].setText(String.format("%,d", now.deepestGeneration()));
        numbers[7].setText(String.format("%.1f", now.averageConnections()));
        aboutLabel.setText(snapshot.about());
        grid.show(snapshot);
    }

    private JComponent createContent() {
        String[] names = {"Tick", "Creatures", "Births", "Deaths", "Newcomers", "Food eaten", "Generation",
                "Avg. connections"};
        String[] explanations = {"Ticks since the world began", "Living creatures", "Children born so far",
                "Creatures that starved so far", "Random creatures added because too few were left",
                "Pieces of food eaten so far", "The longest line of ancestors of a living creature",
                "Average number of connections in a genome"};
        var table = new JPanel(new GridLayout(0, 4, 12, 4));
        for (int i = 0; i < names.length; i++) {
            numbers[i] = new JLabel("0");
            numbers[i].setFont(numbers[i].getFont().deriveFont(Font.BOLD));
            var name = new JLabel(names[i]);
            name.setToolTipText(explanations[i]);
            table.add(name);
            table.add(numbers[i]);
        }

        var pause = new JButton("Pause");
        pause.addActionListener(event -> {
            paused = !paused;
            pause.setText(paused ? "Continue" : "Pause");
        });
        // Sized for the longest text, so that nothing moves when it changes.
        var speedLabel = new JLabel(describe(SPEEDS[SPEEDS.length - 1]));
        speedLabel.setPreferredSize(speedLabel.getPreferredSize());
        speedLabel.setText(describe(speed));
        var slider = new JSlider(0, SPEEDS.length - 1, FIRST_SPEED);
        slider.setSnapToTicks(true);
        slider.setPreferredSize(new Dimension(150, slider.getPreferredSize().height));
        slider.addChangeListener(event -> {
            speed = SPEEDS[slider.getValue()];
            speedLabel.setText(describe(speed));
        });
        var controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        controls.add(pause);
        controls.add(new JLabel("Speed"));
        controls.add(slider);
        controls.add(speedLabel);

        var top = new JPanel(new BorderLayout(0, 12));
        top.add(controls, BorderLayout.NORTH);
        top.add(table, BorderLayout.CENTER);
        top.add(aboutLabel, BorderLayout.SOUTH);
        var side = new JPanel(new BorderLayout(0, 8));
        side.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        side.add(top, BorderLayout.NORTH);
        brainView.setPreferredSize(new Dimension(500, 380));
        side.add(brainView, BorderLayout.CENTER);
        side.add(new JLabel("Blue: positive, orange: negative. Thick: strong, dashed: disabled. "
                + "Fill: the current value."), BorderLayout.SOUTH);

        var legend = new JLabel("Dots are food. Arrowheads are creatures, darker the more energy they have. "
                + "The followed one sees the tinted cells.");
        legend.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
        var main = new JPanel(new BorderLayout());
        main.add(grid, BorderLayout.CENTER);
        main.add(legend, BorderLayout.SOUTH);

        var split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, main, side);
        split.setDividerLocation(grid.getPreferredSize().width);
        // A larger window gives most of the new space to the world.
        split.setResizeWeight(0.7);
        split.setBorder(null);
        return split;
    }

    private static String describe(int speed) {
        return speed == SPEEDS[SPEEDS.length - 1] ? "as fast as possible"
                : speed + (speed == 1 ? " tick/s" : " ticks/s");
    }
}
