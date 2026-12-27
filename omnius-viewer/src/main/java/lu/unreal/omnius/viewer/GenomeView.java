package lu.unreal.omnius.viewer;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.List;
import javax.swing.JComponent;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.viewer.internal.Content;
import lu.unreal.omnius.viewer.internal.ContentHolder;
import lu.unreal.omnius.viewer.internal.GenomeLayout;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;
import lu.unreal.omnius.viewer.internal.GenomePainter;

/**
 * A Swing component that draws the network of a genome, scaled to the size of the component.
 *
 * <p>The inputs and the bias are on the left, the outputs on the right and hidden nodes in between. A blue line is a
 * connection with a positive weight, an orange line one with a negative weight, and thicker lines have stronger
 * weights. Disabled connections are dashed. The arrowhead near the middle of a line shows its direction; in crowded
 * views, some have none. Most lines lead from left to right; those that lead back, sideways or into the node they come
 * from make an arc.
 *
 * <p>Given a running brain, the nodes are filled according to their values: white is 0, blue is positive and orange is
 * negative. The colour gets much stronger up to 1 or -1 and only a little stronger beyond, so that large values can
 * still be told apart. Without a brain the nodes are grey. Pointing at a node with the mouse shows its id, type,
 * activation function and current value.
 *
 * <p>Unlike most of Swing, {@link #showGenome}, {@link #showBrain}, {@link #clear} and the setters of this class can
 * be called from any thread. They only hand over what to show and never wait for the drawing.
 *
 * @serial exclude
 */
public final class GenomeView extends JComponent {
    /** The largest picture of the connections that is kept: 64 MB, enough for a 5K screen. */
    private static final double BACKDROP_PIXELS = 16_000_000;

    private final ContentHolder content = new ContentHolder();

    // The fields below belong to the thread that paints.

    private final GenomePainter painter = new GenomePainter();
    /**
     * The connections and labels, which stay the same while the values of the nodes change. In a huge view it would
     * take too much memory: then this is {@code null}, and they are drawn every time.
     */
    private BufferedImage backdrop;

    /** Creates a view that is empty until it is given a genome. */
    public GenomeView() {
        setOpaque(true);
        setBackground(new Color(GenomePainter.BACKGROUND));
        setForeground(new Color(GenomePainter.FOREGROUND));
        setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        setPreferredSize(new Dimension(640, 480));
        var pointer = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent event) {
                repaintIf(painter.pointAt(event.getX(), event.getY()));
            }

            @Override
            public void mouseDragged(MouseEvent event) {
                repaintIf(painter.pointAt(event.getX(), event.getY()));
            }

            @Override
            public void mouseExited(MouseEvent event) {
                repaintIf(painter.pointAway());
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
    }

    /**
     * Shows a genome, without node values. Labels whose number doesn't fit the genome are dropped. Can be called from
     * any thread.
     *
     * @param genome the genome
     * @throws IllegalArgumentException if the genome is {@code null}
     */
    public void showGenome(Genome genome) {
        content.showGenome(genome);
        repaint();
    }

    /**
     * Shows a brain with the current values of its nodes. Labels whose number doesn't fit its genome are dropped.
     *
     * <p>The values are copied, so call this from the thread that runs the brain, for example after every tick. The
     * view doesn't follow the brain by itself. This is cheap: drawing happens later on Swing's thread, which skips
     * values that are replaced before it gets to them, and the layout stays as long as the genome does.
     *
     * @param brain the brain
     * @throws IllegalArgumentException if the brain is {@code null}
     */
    public void showBrain(Brain brain) {
        content.showBrain(brain);
        repaint();
    }

    /**
     * Shows nothing again, as before the first genome. The labels stay for the next one. Can be called from any
     * thread.
     */
    public void clear() {
        content.clear();
        repaint();
    }

    /**
     * Names the inputs. The names stay when another genome is shown, unless it has another number of inputs: then they
     * are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome is
     * shown.
     *
     * @param labels one label per input, in the order of the node ids, without the bias; an empty list removes the
     *        labels
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of inputs than there are labels
     */
    public void setInputLabels(List<String> labels) {
        content.setInputLabels(labels);
        repaint();
    }

    /**
     * Names the outputs. The names stay when another genome is shown, unless it has another number of outputs: then
     * they are dropped, so that a running simulation doesn't fail. Can be called from any thread, also before a genome
     * is shown.
     *
     * @param labels one label per output, in the order of the node ids; an empty list removes the labels
     * @throws IllegalArgumentException if the list or a label is {@code null}, or if a genome is shown that has
     *         another number of outputs than there are labels
     */
    public void setOutputLabels(List<String> labels) {
        content.setOutputLabels(labels);
        repaint();
    }

    /**
     * Shows or hides disabled connections. They are shown at first. Can be called from any thread.
     *
     * @param show whether to draw them
     */
    public void setShowDisabled(boolean show) {
        content.setShowDisabled(show);
        repaint();
    }

    /**
     * Shows or hides inputs that no visible connection leads out of. They are shown at first. The others keep their
     * labels: {@link #setInputLabels} always takes one for each input. While disabled connections are shown, an input
     * that has only those counts as used; {@link #setShowDisabled} can hide them. The bias always stays. Can be called
     * from any thread.
     *
     * @param show whether to draw them
     */
    public void setShowUnusedInputs(boolean show) {
        content.setShowUnusedInputs(show);
        repaint();
    }

    /** {@return the layout of the genome painted last} */
    GenomeLayout genomeLayout() {
        return painter.layout();
    }

    /** {@return where everything was painted last} */
    Placement placement() {
        return painter.placement();
    }

    /** {@return the lines of text about the node at a position in {@code genome.nodes()}} */
    List<String> describe(int node) {
        return GenomePainter.describe(content.get(), node);
    }

    private void repaintIf(boolean changed) {
        if (changed) {
            repaint();
        }
    }

    // Painting

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            if (isOpaque()) {
                g.setColor(getBackground());
                g.fillRect(0, 0, getWidth(), getHeight());
            }
            Content shown = content.get();
            if (shown.genome() != null && getWidth() > 0 && getHeight() > 0) {
                var surface = new GraphicsSurface(g, getFont());
                prepare(shown, g, surface);
                if (backdrop == null) {
                    painter.drawConnectionsAndLabels(surface);
                } else {
                    drawBackdrop(g);
                }
                painter.drawNodes(surface);
            }
        } finally {
            g.dispose();
        }
    }

    /** Updates the layout and the backdrop, each only if something it depends on has changed. */
    private void prepare(Content shown, Graphics2D g, GraphicsSurface surface) {
        double scale = Math.max(0.1, Math.sqrt(Math.abs(g.getTransform().getDeterminant())));
        var style = new GenomePainter.Style(getWidth(), getHeight(), scale, getFont(),
                getBackground().getRGB(), getForeground().getRGB());
        if (!painter.prepare(shown, style, surface)) {
            return;
        }
        backdrop = null;
        double width = Math.ceil(getWidth() * scale);
        double height = Math.ceil(getHeight() * scale);
        if (width * height <= BACKDROP_PIXELS) {
            var image = new BufferedImage((int) width, (int) height, BufferedImage.TYPE_INT_ARGB_PRE);
            Graphics2D canvas = image.createGraphics();
            canvas.scale(scale, scale);
            painter.drawConnectionsAndLabels(new GraphicsSurface(canvas, getFont()));
            canvas.dispose();
            backdrop = image;
        }
    }

    private void drawBackdrop(Graphics2D g) {
        // Pixel by pixel, as scaling the image would blur it on a high-resolution screen.
        AffineTransform before = g.getTransform();
        if ((before.getType() & ~(AffineTransform.TYPE_TRANSLATION | AffineTransform.TYPE_UNIFORM_SCALE)) == 0) {
            g.setTransform(AffineTransform.getTranslateInstance(
                    Math.round(before.getTranslateX()), Math.round(before.getTranslateY())));
            g.drawImage(backdrop, 0, 0, null);
            g.setTransform(before);
        } else {
            g.drawImage(backdrop, 0, 0, getWidth(), getHeight(), null);
        }
    }
}
