package lu.unreal.omnius.examples.survival;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.util.function.LongConsumer;
import javax.swing.JComponent;
import lu.unreal.omnius.examples.survival.Creature.Direction;
import lu.unreal.omnius.examples.survival.SurvivalWindow.Snapshot;

/** Draws the cells: food as green dots, and creatures as arrowheads that are darker the more energy they have. */
final class GridView extends JComponent {
    private static final Color GROUND = new Color(0xF7F5EF);
    private static final Color FOOD = new Color(0x6BAF5B);
    private static final Color HUNGRY = new Color(0xD9B8C4);
    private static final Color FULL = new Color(0x5B1A45);
    private static final Color FOLLOWED = new Color(0xE0480B);
    private static final Color SEEN = new Color(0xE0, 0x48, 0x0B, 28);
    /** How many cells next to a creature a click may be. */
    private static final double CLICK_REACH = 2;

    /** A creature in a snapshot. */
    record Dot(long id, int x, int y, Direction direction, double energy) {
        static Dot of(Creature creature) {
            return new Dot(creature.id(), creature.x(), creature.y(), creature.direction(), creature.energy());
        }
    }

    private transient Snapshot snapshot;

    /** Calls one of these on a click: the first with the id of a creature, or the second if none is near. */
    GridView(LongConsumer creatureClicked, Runnable groundClicked) {
        setPreferredSize(new Dimension(800, 600));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                Dot nearest = nearest(event.getX(), event.getY());
                if (nearest != null) {
                    creatureClicked.accept(nearest.id());
                } else {
                    groundClicked.run();
                }
            }
        });
    }

    void show(Snapshot latest) {
        snapshot = latest;
        repaint();
    }

    private double cellSize() {
        return Math.min((double) getWidth() / snapshot.settings().width(),
                (double) getHeight() / snapshot.settings().height());
    }

    /** {@return where the world starts, so that it is in the middle} */
    private double left() {
        return (getWidth() - cellSize() * snapshot.settings().width()) / 2;
    }

    private double top() {
        return (getHeight() - cellSize() * snapshot.settings().height()) / 2;
    }

    /** {@return the creature closest to a point, or {@code null} if none is near} */
    Dot nearest(int mouseX, int mouseY) {
        if (snapshot == null) {
            return null;
        }
        double x = (mouseX - left()) / cellSize() - 0.5;
        double y = (mouseY - top()) / cellSize() - 0.5;
        Dot nearest = null;
        double best = CLICK_REACH;
        for (Dot dot : snapshot.creatures()) {
            double distance = Math.hypot(dot.x() - x, dot.y() - y);
            if (distance < best) {
                best = distance;
                nearest = dot;
            }
        }
        return nearest;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        if (snapshot == null) {
            return;
        }
        WorldSettings settings = snapshot.settings();
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        // From here on, one cell is one unit.
        g.translate(left(), top());
        g.scale(cellSize(), cellSize());
        var area = new Rectangle2D.Double(0, 0, settings.width(), settings.height());
        g.setColor(GROUND);
        g.fill(area);
        g.clip(area);

        Dot followed = snapshot.followed();
        if (followed != null) {
            paintSight(g, followed, settings);
        }
        g.setColor(FOOD);
        for (int cell = 0; cell < snapshot.food().length; cell++) {
            if (snapshot.food()[cell]) {
                int x = cell % settings.width();
                int y = cell / settings.width();
                g.fill(new Ellipse2D.Double(x + 0.2, y + 0.2, 0.6, 0.6));
            }
        }
        for (Dot dot : snapshot.creatures()) {
            g.setColor(mix(HUNGRY, FULL, Math.min(1, dot.energy() / settings.breedingEnergy())));
            g.fill(arrowhead(dot));
        }
        if (followed != null) {
            g.setColor(FOLLOWED);
            g.setStroke(new BasicStroke(0.25f));
            g.draw(new Ellipse2D.Double(followed.x() - 0.6, followed.y() - 0.6, 2.2, 2.2));
        }
        g.dispose();
    }

    /** Tints the cells that the followed creature sees. */
    private static void paintSight(Graphics2D g, Dot dot, WorldSettings settings) {
        g.setColor(SEEN);
        World.forEachCellInSight(settings, dot.x(), dot.y(), dot.direction(),
                (cell, forward, side) -> g.fill(
                        new Rectangle2D.Double(cell % settings.width(), cell / settings.width(), 1, 1)));
    }

    private static Path2D arrowhead(Dot dot) {
        var shape = new Path2D.Double();
        shape.moveTo(0, -0.7);
        shape.lineTo(0.6, 0.6);
        shape.lineTo(0, 0.3);
        shape.lineTo(-0.6, 0.6);
        shape.closePath();
        var place = AffineTransform.getTranslateInstance(dot.x() + 0.5, dot.y() + 0.5);
        place.quadrantRotate(dot.direction().ordinal());
        shape.transform(place);
        return shape;
    }

    private static Color mix(Color from, Color to, double share) {
        return new Color((int) (from.getRed() + share * (to.getRed() - from.getRed())),
                (int) (from.getGreen() + share * (to.getGreen() - from.getGreen())),
                (int) (from.getBlue() + share * (to.getBlue() - from.getBlue())));
    }
}
