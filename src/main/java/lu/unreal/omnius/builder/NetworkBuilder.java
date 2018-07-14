package lu.unreal.omnius.builder;

import lu.unreal.omnius.network.Network;

public interface NetworkBuilder {

  Network build(String networkId);
}
