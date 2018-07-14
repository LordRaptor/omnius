package lu.unreal.omnius;

import lu.unreal.omnius.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.network.Network;
import lu.unreal.omnius.visualization.NetworkWindow;

public class TestMain {

  public static void main(String[] args) {
    Network network = new FullyConnectedNetworkBuilder(4, 4)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("Test Network");

    new NetworkWindow(network.getId())
        .setNetwork(network);

    float[] output = network.calculate(new float[] { 1f, 2f, 3f, 4f });
    for (float f : output) {
      System.out.println(f);
    }

  }

}
