package lu.unreal.omnius.network;

import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNot;
import org.junit.Assert;
import org.junit.Test;

import lu.unreal.omnius.builder.FullyConnectedNetworkBuilder;

public class NetworkTest {

  @Test
  public void testNetworkConsistent() {
    Network network = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    double[] input = new double[] { 1f };
    double[] output = network.calculate(input);

    Assert.assertThat(network.calculate(input), IsEqual.equalTo(output));
  }

  @Test
  public void testWeightChangeEffective() {
    Network network = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    double[] input = new double[] { 1f };
    double[] output = network.calculate(input);

    network.getHiddenLayers().get(1).getNeuron(2).getInputs().get(2).setWeight(2f);

    Assert.assertThat(network.calculate(input), IsNot.not(IsEqual.equalTo(output)));
  }
}
