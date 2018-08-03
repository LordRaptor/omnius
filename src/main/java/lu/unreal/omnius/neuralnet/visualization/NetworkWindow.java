package lu.unreal.omnius.neuralnet.visualization;

import java.awt.Dimension;
import java.awt.HeadlessException;

import javax.swing.JFrame;

import lu.unreal.omnius.neuralnet.network.Network;

public class NetworkWindow extends JFrame {

  NetworkPanel panel;

  public NetworkWindow(String title) throws HeadlessException {
    super(title);
    this.setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    this.setPreferredSize(new Dimension(1280, 1024));
    this.setSize(new Dimension(1280, 1024));

    panel = new NetworkPanel();
    this.getContentPane().add(panel);

    this.setVisible(true);
  }

  public NetworkWindow setNetwork(Network network) {
    panel.setNetwork(network);
    setTitle(network.getId());
    repaint();
    return this;
  }

}
