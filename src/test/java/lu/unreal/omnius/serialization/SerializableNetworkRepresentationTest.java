package lu.unreal.omnius.serialization;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import lu.unreal.omnius.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.builder.NetworkBuilder.BuildException;
import lu.unreal.omnius.network.Network;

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
