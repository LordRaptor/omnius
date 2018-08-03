package lu.unreal.omnius.neuralnet.visualization;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

import javax.swing.JPanel;

import lu.unreal.omnius.neuralnet.network.Connection;
import lu.unreal.omnius.neuralnet.network.Layer;
import lu.unreal.omnius.neuralnet.network.Network;
import lu.unreal.omnius.neuralnet.network.Neuron;

public class NetworkPanel extends JPanel {

  /**
   *
   */
  private static final long serialVersionUID = 8170550196200537529L;
  private Color backgroundColor = Color.WHITE;
  private Color neuronColor = Color.LIGHT_GRAY;
  private Color connectionColor = Color.GRAY;

  private Network network;

  public void setNetwork(Network network) {
    this.network = network;
  }

  @Override
  public void setBackground(Color bg) {
    // TODO Auto-generated method stub
    super.setBackground(bg);
  }

  public void setNeuronColor(Color neuronColor) {
    this.neuronColor = neuronColor;
  }

  public void setConnectionColor(Color connectionColor) {
    this.connectionColor = connectionColor;
  }

  @Override
  public void paint(Graphics g) {
    if (network != null) {
      BufferedImage image = new BufferedImage(this.getWidth(), this.getHeight(), BufferedImage.TYPE_INT_ARGB);
      drawNetwork(image);
      ((Graphics2D) g).drawImage(image, null, 0, 0);
    } else {
      g.setColor(backgroundColor);
      g.fillRect(0, 0, this.getWidth(), this.getHeight());
    }
  }

  private void drawNetwork(BufferedImage dstImage) {
    int width = dstImage.getWidth();
    int height = dstImage.getHeight();

    int totalLayers = network.getHiddenLayers().size() + 2;

    int layerWidth = width / totalLayers;

    int largestLayer = Math.max(network.getInputLayer().getSize(), network.getOutputLayer().getSize());
    for (Layer<Neuron> l : network.getHiddenLayers()) {
      largestLayer = Math.max(largestLayer, l.getSize());
    }

    int neuronSize = height / largestLayer;

    Map<Neuron, Point> neuronPositions = new HashMap<>();

    Graphics2D g2 = dstImage.createGraphics();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    clearBackground(width, height, g2);

    BufferedImage neuronLayer = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    BufferedImage connectionLayer = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);

    drawNeuronLayer(width, height, layerWidth, neuronSize, neuronPositions, neuronLayer.createGraphics());
    drawConnectionLayer(neuronPositions, connectionLayer.createGraphics());

    g2.drawImage(connectionLayer, null, 0, 0);
    g2.drawImage(neuronLayer, null, 0, 0);
  }

  private void drawNeuronLayer(int width, int height, int layerWidth, int neuronSize, Map<Neuron, Point> neuronPositions, Graphics2D g2) {
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

    drawLayer(g2, 0, layerWidth, height, neuronSize, network.getInputLayer(), neuronPositions);

    int x = layerWidth;
    for (Layer<Neuron> l : network.getHiddenLayers()) {
      drawLayer(g2, x, layerWidth, height, neuronSize, l, neuronPositions);
      x += layerWidth;
    }
    drawLayer(g2, x, layerWidth, height, neuronSize, network.getOutputLayer(), neuronPositions);
  }

  private void drawConnectionLayer(Map<Neuron, Point> neuronPositions, Graphics2D g2) {
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g2.setColor(connectionColor);
    for (Layer<Neuron> l : network.getHiddenLayers()) {
      for (Neuron n : l.getNeurons()) {
        for (Connection c : n.getInputs()) {
          Point source = neuronPositions.get(c.getSource());
          Point target = neuronPositions.get(n);
          g2.drawLine(source.x, source.y, target.x, target.y);
        }
      }
    }

    for (Neuron n : network.getOutputLayer().getNeurons()) {
      for (Connection c : n.getInputs()) {
        Point source = neuronPositions.get(c.getSource());
        Point target = neuronPositions.get(n);
        g2.drawLine(source.x, source.y, target.x, target.y);
      }
    }
  }

  private void drawLayer(Graphics2D g2, int x, int width, int height, int neuronSize, Layer<? extends Neuron> layer, Map<Neuron, Point> neuronPositions) {
    int center = height / 2;
    int y;
    int localX = x + (width / 2) - (neuronSize / 2);
    y = center - (layer.getNeurons().size() * neuronSize / 2);

    for (Neuron n : layer.getNeurons()) {
      neuronPositions.put(n, drawNeuron(g2, localX, y, neuronSize, n));
      y += neuronSize;
    }
  }

  private Point drawNeuron(Graphics2D g2, int x, int y, int neuronSize, Neuron n) {
    int bubbleSize = (int) (neuronSize * 0.6);
    int diff = (neuronSize - bubbleSize) / 2;
    int bubbleX = x + diff;
    int bubbleY = y + diff;

    g2.setColor(neuronColor);
    g2.fillOval(bubbleX, bubbleY, bubbleSize, bubbleSize);
    g2.setColor(Color.BLACK);
    g2.drawOval(bubbleX, bubbleY, bubbleSize, bubbleSize);

    Font font = new Font("Open Sans", Font.PLAIN, 12);
    drawCenteredString(g2, n.getId(), new Rectangle(x, y + bubbleSize + diff, neuronSize, diff), font);

    return new Point(bubbleX + bubbleSize / 2, bubbleY + (bubbleSize / 2));
  }

  public void drawCenteredString(Graphics2D g, String text, Rectangle rect, Font font) {
    // Get the FontMetrics
    FontMetrics metrics = g.getFontMetrics(font);
    // Determine the X coordinate for the text
    int x = rect.x + (rect.width - metrics.stringWidth(text)) / 2;
    // Determine the Y coordinate for the text (note we add the ascent, as in
    // java 2d 0 is top of the screen)
    int y = rect.y + ((rect.height - metrics.getHeight()) / 2) + metrics.getAscent();
    // Set the font
    g.setFont(font);
    // Draw the String
    g.drawString(text, x, y);
  }

  private void clearBackground(int width, int height, Graphics2D g2) {
    g2.setColor(backgroundColor);
    g2.fillRect(0, 0, width, height);
  }
}
