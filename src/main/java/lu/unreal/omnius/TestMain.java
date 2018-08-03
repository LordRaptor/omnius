package lu.unreal.omnius;

import java.util.logging.Logger;

import lu.unreal.omnius.neuralnet.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.neuralnet.network.Network;
import lu.unreal.omnius.neuralnet.visualization.NetworkWindow;

public class TestMain {

  private static final Logger log = Logger.getLogger(TestMain.class.getName());

  public static void main(String[] args) {
    Network network = new FullyConnectedNetworkBuilder(4, 4)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("Test Network");

    new NetworkWindow(network.getId())
        .setNetwork(network);

    double[] output = network.calculate(new double[] { 1.0, 2.0, 3.0, 4.0 });
    for (double f : output) {
      log.info(Double.toString(f));
    }

  }

}
