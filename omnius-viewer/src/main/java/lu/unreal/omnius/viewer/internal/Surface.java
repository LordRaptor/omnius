package lu.unreal.omnius.viewer.internal;

import java.awt.geom.Path2D;

/** What a user interface toolkit has to be able to draw. Colours are numbers in the form {@code 0xAARRGGBB}. */
public interface Surface {
    /**
     * The size of a font.
     *
     * @param ascent the height above the baseline
     * @param descent the depth below the baseline
     * @param height the distance between the baselines of two lines of text
     */
    record TextMetrics(double ascent, double descent, double height) { }

    /**
     * Draws the line of a connection, with flat ends and round corners.
     *
     * @param path where it leads
     * @param width its thickness
     * @param dash the length of its dashes, with gaps of 0.8 times that, or 0 for a line without gaps
     * @param color its colour
     */
    void drawLine(Path2D path, double width, double dash, int color);

    /**
     * Fills a shape.
     *
     * @param shape the shape
     * @param color its colour
     */
    void fillShape(Path2D shape, int color);

    /**
     * Draws the edge of a shape, with sharp corners.
     *
     * @param shape the shape
     * @param width the thickness of the edge
     * @param color the colour of the edge
     */
    void outlineShape(Path2D shape, double width, int color);

    /**
     * Fills a circle.
     *
     * @param x the horizontal centre
     * @param y the vertical centre
     * @param radius the radius
     * @param color its colour
     */
    void fillCircle(double x, double y, double radius, int color);

    /**
     * Draws the edge of a circle.
     *
     * @param x the horizontal centre
     * @param y the vertical centre
     * @param radius the radius
     * @param width the thickness of the edge
     * @param color the colour of the edge
     */
    void outlineCircle(double x, double y, double radius, double width, int color);

    /**
     * Draws a filled box with round corners and a thin border.
     *
     * @param x the left side
     * @param y the upper side
     * @param width the width
     * @param height the height
     * @param corner the diameter of the corners
     * @param fill the colour inside
     * @param border the colour of the border
     */
    void drawBox(double x, double y, double width, double height, double corner, int fill, int border);

    /** {@return the size of the font that was chosen for the view} */
    double fontSize();

    /**
     * Measures the font of the view.
     *
     * @param fontSize the size to use it in
     * @return the measures
     */
    TextMetrics textMetrics(double fontSize);

    /**
     * Measures a text in the font of the view.
     *
     * @param text the text
     * @param fontSize the size of the font
     * @return the width
     */
    double textWidth(String text, double fontSize);

    /**
     * Writes a text in the font of the view.
     *
     * @param text the text
     * @param x where it starts
     * @param y the height of its baseline
     * @param fontSize the size of the font
     * @param color its colour
     */
    void drawText(String text, double x, double y, double fontSize, int color);
}
