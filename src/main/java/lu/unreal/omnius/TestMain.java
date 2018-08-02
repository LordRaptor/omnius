package lu.unreal.omnius;

import lu.unreal.omnius.simple.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.simple.network.Network;
import lu.unreal.omnius.simple.visualization.NetworkWindow;

public class TestMain {

  public static void main(String[] args) {
    Network network = new FullyConnectedNetworkBuilder(4, 4)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("Test Network");

    new NetworkWindow(network.getId())
        .setNetwork(network);

    double[] output = network.calculate(new double[] { 1.0, 2.0, 3.0, 4.0 });
    for (double f : output) {
      System.out.println(f);
    }

  }

}
