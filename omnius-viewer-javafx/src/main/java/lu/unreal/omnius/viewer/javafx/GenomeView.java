package lu.unreal.omnius.viewer.javafx;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.viewer.internal.Content;
import lu.unreal.omnius.viewer.internal.ContentHolder;
import lu.unreal.omnius.viewer.internal.GenomeLayout.Placement;
import lu.unreal.omnius.viewer.internal.GenomePainter;

/**
 * A JavaFX node that draws the network of a genome, scaled to the size that its parent gives it.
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
 * <p>Unlike most of JavaFX, {@link #showGenome}, {@link #showBrain}, {@link #clear}, {@link #setInputLabels}, {@link
 * #setOutputLabels}, {@link #setShowDisabled} and {@link #setShowUnusedInputs} can be called from any thread, also
 * before JavaFX has started. They only hand over what to show and never wait for the drawing. The font, the colours and
 * everything inherited belong to the JavaFX thread as usual.
 */
public final class GenomeView extends Region {
    private static final Font FONT = Font.font(12);
    private static final Color BACKGROUND = opaque(GenomePainter.BACKGROUND);
    private static final Color FOREGROUND = opaque(GenomePainter.FOREGROUND);

    private final ContentHolder content = new ContentHolder();
    /**
     * Whether the JavaFX thread has been told about a change that it hasn't drawn yet. Until then it needn't hear about
     * others, or a fast simulation would keep it busy between the frames.
     */
    private final AtomicBoolean notified = new AtomicBoolean();
    private final Picture picture = new Picture();
    private final ObjectProperty<Font> font = property("font", FONT);
    private final ObjectProperty<Color> backgroundColor = property("backgroundColor", BACKGROUND);
    private final ObjectProperty<Color> foregroundColor = property("foregroundColor", FOREGROUND);

    /** Creates a view that is empty until it is given a genome. */
    public GenomeView() {
        getChildren().add(picture);
        addEventHandler(MouseEvent.MOUSE_MOVED, this::pointAt);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::pointAt);
        addEventHandler(MouseEvent.MOUSE_EXITED, event -> picture.drawIf(picture.painter.pointAway()));
    }

    private static Color opaque(int rgb) {
        return Color.rgb(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF);
    }

    private <T> ObjectProperty<T> property(String name, T value) {
        var property = new SimpleObjectProperty<>(this, name, value);
        property.addListener(observable -> picture.requestLayout());
        return property;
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
        redraw();
    }

    /**
     * Shows a brain with the current values of its nodes. Labels whose number doesn't fit its genome are dropped.
     *
     * <p>The values are copied, so call this from the thread that runs the brain, for example after every tick. The
     * view doesn't follow the brain by itself. This is cheap: drawing happens later on the JavaFX thread, at most once
     * per frame, which skips values that are replaced before it gets to them. The layout stays as long as the genome
     * does.
     *
     * @param brain the brain
     * @throws IllegalArgumentException if the brain is {@code null}
     */
    public void showBrain(Brain brain) {
        content.showBrain(brain);
        redraw();
    }

    /**
     * Shows nothing again, as before the first genome. The labels stay for the next one. Can be called from any
     * thread.
     */
    public void clear() {
        content.clear();
        redraw();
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
        redraw();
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
        redraw();
    }

    /**
     * Shows or hides disabled connections. They are shown at first. Can be called from any thread.
     *
     * @param show whether to draw them
     */
    public void setShowDisabled(boolean show) {
        content.setShowDisabled(show);
        redraw();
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
        redraw();
    }

    /**
     * The font of the labels and of the text about a node. If it is {@code null}, the default is used: the font of the
     * system in size 12.
     *
     * @return the property
     */
    public ObjectProperty<Font> fontProperty() {
        return font;
    }

    /** {@return the font of the labels and of the text about a node} */
    public Font getFont() {
        return font.get();
    }

    /**
     * Changes the font of the labels and of the text about a node.
     *
     * @param font the font, or {@code null} for the default
     */
    public void setFont(Font font) {
        this.font.set(font);
    }

    /**
     * The colour behind the network. On a dark one, the lines get lighter colours. If it is {@code null}, the default
     * is used: almost white.
     *
     * @return the property
     */
    public ObjectProperty<Color> backgroundColorProperty() {
        return backgroundColor;
    }

    /** {@return the colour behind the network} */
    public Color getBackgroundColor() {
        return backgroundColor.get();
    }

    /**
     * Changes the colour behind the network.
     *
     * @param color the colour, or {@code null} for the default
     */
    public void setBackgroundColor(Color color) {
        backgroundColor.set(color);
    }

    /**
     * The colour of texts and of the edges of nodes. If it is {@code null}, the default is used: almost black.
     *
     * @return the property
     */
    public ObjectProperty<Color> foregroundColorProperty() {
        return foregroundColor;
    }

    /** {@return the colour of texts and of the edges of nodes} */
    public Color getForegroundColor() {
        return foregroundColor.get();
    }

    /**
     * Changes the colour of texts and of the edges of nodes.
     *
     * @param color the colour, or {@code null} for the default
     */
    public void setForegroundColor(Color color) {
        foregroundColor.set(color);
    }

    /** {@return where everything in the picture was drawn last} */
    Placement placement() {
        return picture.painter.placement();
    }

    /** Has the picture drawn again in the next frame. */
    private void redraw() {
        if (Platform.isFxApplicationThread()) {
            picture.requestLayout();
        } else if (notified.compareAndSet(false, true)) {
            try {
                Platform.runLater(picture::requestLayout);
            } catch (IllegalStateException e) {
                // JavaFX hasn't started. The first frame will show the latest content anyway.
                notified.set(false);
            }
        }
    }

    private void pointAt(MouseEvent event) {
        picture.drawIf(picture.painter.pointAt(event.getX() - picture.getLayoutX(),
                event.getY() - picture.getLayoutY()));
    }

    @Override
    protected double computePrefWidth(double height) {
        return snappedLeftInset() + 640 + snappedRightInset();
    }

    @Override
    protected double computePrefHeight(double width) {
        return snappedTopInset() + 480 + snappedBottomInset();
    }

    @Override
    protected void layoutChildren() {
        double left = snappedLeftInset();
        double top = snappedTopInset();
        picture.resizeRelocate(left, top, Math.max(0, getWidth() - left - snappedRightInset()),
                Math.max(0, getHeight() - top - snappedBottomInset()));
    }

    /**
     * The canvases. As JavaFX doesn't manage the size of this node, a request for its layout doesn't reach its
     * parents. So drawing as a part of the layout happens at most once per frame, without any other work for the
     * program around it.
     */
    private final class Picture extends Region {
        final GenomePainter painter = new GenomePainter();
        /** The connections and labels, which stay the same while the values of the nodes change. */
        private final Canvas lower = new Canvas();
        private final Canvas upper = new Canvas();
        private boolean empty = true;

        Picture() {
            setManaged(false);
            lower.setManaged(false);
            upper.setManaged(false);
            getChildren().addAll(lower, upper);
        }

        void drawIf(boolean changed) {
            if (changed) {
                requestLayout();
            }
        }

        @Override
        protected void layoutChildren() {
            // Before looking at the content, so that no later change is missed.
            notified.set(false);
            double width = getWidth();
            double height = getHeight();
            for (Canvas canvas : List.of(lower, upper)) {
                canvas.setWidth(width);
                canvas.setHeight(height);
            }
            GraphicsContext top = upper.getGraphicsContext2D();
            top.clearRect(0, 0, width, height);
            Content shown = content.get();
            Font chosenFont = font.get() == null ? FONT : font.get();
            Color background = backgroundColor.get() == null ? BACKGROUND : backgroundColor.get();
            Color foreground = foregroundColor.get() == null ? FOREGROUND : foregroundColor.get();
            if (shown.genome() == null || width <= 0 || height <= 0) {
                fill(background);
                empty = true;
                return;
            }
            var style = new GenomePainter.Style(width, height, 1, chosenFont, argb(background),
                    argb(foreground));
            var surface = new CanvasSurface(top, chosenFont);
            if (painter.prepare(shown, style, surface) || empty) {
                fill(background);
                painter.drawConnectionsAndLabels(new CanvasSurface(lower.getGraphicsContext2D(), chosenFont));
                empty = false;
            }
            painter.drawNodes(surface);
        }

        private void fill(Color background) {
            GraphicsContext g = lower.getGraphicsContext2D();
            g.clearRect(0, 0, getWidth(), getHeight());
            g.setFill(background);
            g.fillRect(0, 0, getWidth(), getHeight());
        }

        private static int argb(Color color) {
            return part(color.getOpacity()) << 24 | part(color.getRed()) << 16 | part(color.getGreen()) << 8
                    | part(color.getBlue());
        }

        private static int part(double share) {
            return (int) Math.round(share * 255);
        }
    }
}
