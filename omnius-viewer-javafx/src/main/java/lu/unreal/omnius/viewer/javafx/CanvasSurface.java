package lu.unreal.omnius.viewer.javafx;

import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import lu.unreal.omnius.viewer.internal.Surface;

/** Draws on a canvas of JavaFX. */
final class CanvasSurface implements Surface {
    private final GraphicsContext g;
    private final Font chosenFont;
    /** Never shown, only used to measure. */
    private final Text text = new Text();
    /** The size used last, as most texts have the same one. */
    private double size;
    private Font font;

    CanvasSurface(GraphicsContext g, Font font) {
        this.g = g;
        chosenFont = font;
        this.font = font;
        size = font.getSize();
        text.setFont(font);
    }

    private void useSize(double fontSize) {
        if (size != fontSize) {
            size = fontSize;
            font = fontSize == chosenFont.getSize() ? chosenFont : new Font(chosenFont.getName(), fontSize);
            text.setFont(font);
        }
    }

    private static Color color(int argb) {
        return Color.rgb(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, (argb >>> 24) / 255.0);
    }

    private void trace(Path2D path) {
        g.beginPath();
        double[] to = new double[6];
        for (PathIterator i = path.getPathIterator(null); !i.isDone(); i.next()) {
            switch (i.currentSegment(to)) {
                case PathIterator.SEG_MOVETO -> g.moveTo(to[0], to[1]);
                case PathIterator.SEG_LINETO -> g.lineTo(to[0], to[1]);
                case PathIterator.SEG_QUADTO -> g.quadraticCurveTo(to[0], to[1], to[2], to[3]);
                case PathIterator.SEG_CUBICTO -> g.bezierCurveTo(to[0], to[1], to[2], to[3], to[4], to[5]);
                default -> g.closePath();
            }
        }
    }

    private void useStroke(double width, int color) {
        g.setStroke(color(color));
        g.setLineWidth(width);
        g.setLineCap(StrokeLineCap.BUTT);
        g.setLineJoin(StrokeLineJoin.MITER);
        g.setLineDashes();
    }

    @Override
    public void drawLine(Path2D path, double width, double dash, int color) {
        useStroke(width, color);
        g.setLineJoin(StrokeLineJoin.ROUND);
        if (dash > 0) {
            g.setLineDashes(dash, dash * 0.8);
        }
        trace(path);
        g.stroke();
    }

    @Override
    public void fillShape(Path2D shape, int color) {
        g.setFill(color(color));
        trace(shape);
        g.fill();
    }

    @Override
    public void outlineShape(Path2D shape, double width, int color) {
        useStroke(width, color);
        trace(shape);
        g.stroke();
    }

    @Override
    public void fillCircle(double x, double y, double radius, int color) {
        g.setFill(color(color));
        g.fillOval(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    @Override
    public void outlineCircle(double x, double y, double radius, double width, int color) {
        useStroke(width, color);
        g.strokeOval(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    @Override
    public void drawBox(double x, double y, double width, double height, double corner, int fill, int border) {
        g.setFill(color(fill));
        g.fillRoundRect(x, y, width, height, corner, corner);
        useStroke(1, border);
        g.strokeRoundRect(x, y, width, height, corner, corner);
    }

    @Override
    public double fontSize() {
        return chosenFont.getSize();
    }

    @Override
    public TextMetrics textMetrics(double fontSize) {
        useSize(fontSize);
        text.setText("");
        double height = text.getLayoutBounds().getHeight();
        double ascent = text.getBaselineOffset();
        return new TextMetrics(ascent, height - ascent, height);
    }

    @Override
    public double textWidth(String text, double fontSize) {
        useSize(fontSize);
        this.text.setText(text);
        return this.text.getLayoutBounds().getWidth();
    }

    @Override
    public void drawText(String text, double x, double y, double fontSize, int color) {
        useSize(fontSize);
        g.setFont(font);
        g.setFill(color(color));
        g.fillText(text, x, y);
    }
}
