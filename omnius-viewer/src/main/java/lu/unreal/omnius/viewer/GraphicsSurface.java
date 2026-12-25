package lu.unreal.omnius.viewer;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import lu.unreal.omnius.viewer.internal.Surface;

/** Draws with Java 2D, in high quality. */
final class GraphicsSurface implements Surface {
    private final Graphics2D g;
    private final Font chosenFont;
    /** The size used last, as most texts have the same one. */
    private double size;
    private Font font;
    private FontMetrics metrics;

    GraphicsSurface(Graphics2D g, Font font) {
        this.g = g;
        chosenFont = font;
        useSize(font.getSize2D());
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private void useSize(double fontSize) {
        if (font == null || size != fontSize) {
            size = fontSize;
            font = chosenFont.deriveFont((float) fontSize);
            metrics = g.getFontMetrics(font);
        }
    }

    private void setColor(int color) {
        g.setColor(new Color(color, true));
    }

    @Override
    public void drawLine(Path2D path, double width, double dash, int color) {
        g.setStroke(dash == 0
                ? new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
                : new BasicStroke((float) width, BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1,
                        new float[] {(float) dash, (float) dash * 0.8f}, 0));
        setColor(color);
        g.draw(path);
    }

    @Override
    public void fillShape(Path2D shape, int color) {
        setColor(color);
        g.fill(shape);
    }

    @Override
    public void outlineShape(Path2D shape, double width, int color) {
        g.setStroke(new BasicStroke((float) width));
        setColor(color);
        g.draw(shape);
    }

    private static Ellipse2D circle(double x, double y, double radius) {
        return new Ellipse2D.Double(x - radius, y - radius, 2 * radius, 2 * radius);
    }

    @Override
    public void fillCircle(double x, double y, double radius, int color) {
        setColor(color);
        g.fill(circle(x, y, radius));
    }

    @Override
    public void outlineCircle(double x, double y, double radius, double width, int color) {
        g.setStroke(new BasicStroke((float) width));
        setColor(color);
        g.draw(circle(x, y, radius));
    }

    @Override
    public void drawBox(double x, double y, double width, double height, double corner, int fill, int border) {
        var box = new RoundRectangle2D.Double(x, y, width, height, corner, corner);
        setColor(fill);
        g.fill(box);
        g.setStroke(new BasicStroke(1));
        setColor(border);
        g.draw(box);
    }

    @Override
    public double fontSize() {
        return chosenFont.getSize2D();
    }

    @Override
    public TextMetrics textMetrics(double fontSize) {
        useSize(fontSize);
        return new TextMetrics(metrics.getAscent(), metrics.getDescent(), metrics.getHeight());
    }

    @Override
    public double textWidth(String text, double fontSize) {
        useSize(fontSize);
        return metrics.stringWidth(text);
    }

    @Override
    public void drawText(String text, double x, double y, double fontSize, int color) {
        useSize(fontSize);
        g.setFont(font);
        setColor(color);
        g.drawString(text, (float) x, (float) y);
    }
}
