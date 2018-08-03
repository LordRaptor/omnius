package lu.unreal.omnius.neuralnet.network;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;

import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNot;
import org.junit.Assert;
import org.junit.Test;

import lu.unreal.omnius.neuralnet.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.neuralnet.network.Network;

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

  @Test
  public void testEquals() {
    Network network = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    assertEquals(network, network.copy());
  }

  @Test
  public void testNotEquals() {
    Network network1 = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    Network network2 = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    assertNotEquals(network1, network2);
  }

  @Test
  public void testCopy() {
    Network network = new FullyConnectedNetworkBuilder(1, 1)

        .build("test network");

    Network copy = network.copy();

    assertFalse(network == copy);
    assertEquals(network, copy);

    double[] input = new double[] { 1f };
    double[] output = network.calculate(input);

    Assert.assertThat(copy.calculate(input), IsEqual.equalTo(output));
  }
}
