package lu.unreal.omnius.neuralnet.serialization;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import lu.unreal.omnius.neuralnet.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.neuralnet.builder.NetworkBuilder.BuildException;
import lu.unreal.omnius.neuralnet.network.Network;
import lu.unreal.omnius.neuralnet.serialization.SerializableNetworkRepresentation;

public class SerializableNetworkRepresentationTest {

  @Test
  public void testTransform() throws BuildException {
    Network network = new FullyConnectedNetworkBuilder(1, 1)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .addHiddenLayer(8)
        .build("test network");

    SerializableNetworkRepresentation transform = SerializableNetworkRepresentation.transform(network);

    Network actual = transform.buildNetwork();

    assertEquals(network, actual);
  }
}
