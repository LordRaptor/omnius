package lu.unreal.omnius.serialization;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import lu.unreal.omnius.simple.builder.FullyConnectedNetworkBuilder;
import lu.unreal.omnius.simple.builder.NetworkBuilder.BuildException;
import lu.unreal.omnius.simple.network.Network;
import lu.unreal.omnius.simple.serialization.SerializableNetworkRepresentation;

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
