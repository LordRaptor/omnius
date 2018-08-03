package lu.unreal.omnius.neuralnet.serialization;

import java.io.Serializable;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.common.collect.ImmutableList;

import lu.unreal.omnius.neuralnet.builder.NetworkBuilder;
import lu.unreal.omnius.neuralnet.builder.NetworkBuilder.BuildException;
import lu.unreal.omnius.neuralnet.network.Connection;
import lu.unreal.omnius.neuralnet.network.InputNeuron;
import lu.unreal.omnius.neuralnet.network.Layer;
import lu.unreal.omnius.neuralnet.network.Network;
import lu.unreal.omnius.neuralnet.network.Neuron;

/**
 * Represent the network in a way it can easily be serialized by any serializer
 *
 * @author Christopher Schank
 *
 */
public class SerializableNetworkRepresentation implements Serializable {

  private static final long serialVersionUID = 3268335245268188365L;

  private String id;

  private SerializableLayer inputLayer = new SerializableLayer();

  private List<SerializableLayer> hiddenLayers = new LinkedList<>();

  private SerializableLayer outputLayer = new SerializableLayer();

  private List<SerializableConnection> connections = new LinkedList<>();

  public static SerializableNetworkRepresentation transform(Network network) {
    SerializableNetworkRepresentation serializableNetworkRepresentation = new SerializableNetworkRepresentation();
    serializableNetworkRepresentation.initFromNetwork(network);
    return serializableNetworkRepresentation;
  }

  public SerializableNetworkRepresentation() {

  }

  public Network buildNetwork() throws BuildException {
    return new Builder(this).build(id);
  }

  public Network buildNetwork(Function<Double, Double> activationFunction, BiFunction<Collection<Connection>, Long, Double> inputSummingFunction)
      throws BuildException {
    return new Builder(this)
        .setActivationFunction(activationFunction)
        .setInputSummingFunction(inputSummingFunction)
        .build(id);
  }

  public String getId() {
    return id;
  }

  public SerializableLayer getInputLayer() {
    return inputLayer;
  }

  public ImmutableList<SerializableLayer> getHiddenLayers() {
    return ImmutableList.copyOf(hiddenLayers);
  }

  public SerializableLayer getOutputLayer() {
    return outputLayer;
  }

  public ImmutableList<SerializableConnection> getConnections() {
    return ImmutableList.copyOf(connections);
  }

  private void initFromNetwork(Network network) {
    this.id = network.getId();

    inputLayer.id = network.getInputLayer().getId();
    inputLayer.neuronIds = network.getInputLayer().stream()
        .map(Neuron::getId)
        .collect(Collectors.toList());

    for (Layer<Neuron> l : network.getHiddenLayers()) {
      SerializableLayer hl = new SerializableLayer();
      hl.id = l.getId();

      for (Neuron n : l) {
        hl.neuronIds.add(n.getId());

        for (Connection c : n.getInputs()) {
          SerializableConnection sc = new SerializableConnection();
          sc.sourceId = c.getSource().getId();
          sc.targetId = c.getTarget().getId();
          sc.weight = c.getWeight();
          connections.add(sc);

        }
      }
      hiddenLayers.add(hl);

    }

    outputLayer.id = network.getOutputLayer().getId();
    for (Neuron n : network.getOutputLayer()) {
      outputLayer.neuronIds.add(n.getId());

      for (Connection c : n.getInputs()) {
        SerializableConnection sc = new SerializableConnection();
        sc.sourceId = c.getSource().getId();
        sc.targetId = c.getTarget().getId();
        sc.weight = c.getWeight();
        connections.add(sc);

      }
    }
  }

  public class SerializableLayer implements Serializable {

    private static final long serialVersionUID = -8466390126662938273L;
    @SuppressWarnings("hiding")
    private String id;
    private List<String> neuronIds = new LinkedList<>();

    public String getId() {
      return id;
    }

    public ImmutableList<String> getNeuronIds() {
      return ImmutableList.copyOf(neuronIds);
    }

  }

  public class SerializableConnection implements Serializable {

    private static final long serialVersionUID = 8469315417321768220L;
    private String sourceId;
    private String targetId;
    private double weight;

    public String getId() {
      return id;
    }

    public String getSourceId() {
      return sourceId;
    }

    public String getTargetId() {
      return targetId;
    }

    public double getWeight() {
      return weight;
    }

  }

  private class Builder implements NetworkBuilder {

    private final SerializableNetworkRepresentation networkRepresentation;

    private Function<Double, Double> activationFunction = Neuron.LOGISTIC_CURVE;
    private BiFunction<Collection<Connection>, Long, Double> inputSummingFunction = Neuron.DEFAULT_SUMMING_FUNCTION;

    public Builder(SerializableNetworkRepresentation networkRepresentation) {
      this.networkRepresentation = networkRepresentation;
    }

    public Builder setActivationFunction(Function<Double, Double> activationFunction) {
      this.activationFunction = activationFunction;
      return this;
    }

    public Builder setInputSummingFunction(BiFunction<Collection<Connection>, Long, Double> inputSummingFunction) {
      this.inputSummingFunction = inputSummingFunction;
      return this;
    }

    @SuppressWarnings("hiding")
    @Override
    public Network build(String networkId) throws BuildException {
      Map<String, Neuron> neuronMap = new HashMap<>();

      // Input Layer
      Layer<InputNeuron> inputLayer = new Layer<>(networkRepresentation.getInputLayer().getId());
      for (String nId : networkRepresentation.getInputLayer().getNeuronIds()) {
        InputNeuron inputNeuron = new InputNeuron(nId);
        inputLayer.addNeuron(inputNeuron);
        neuronMap.put(nId, inputNeuron);
      }

      // Hidden Layers
      List<Layer<Neuron>> hiddenLayers = new LinkedList<>();
      for (SerializableLayer l : networkRepresentation.getHiddenLayers()) {
        Layer<Neuron> hiddenLayer = new Layer<>(l.getId());
        for (String nId : l.getNeuronIds()) {
          Neuron neuron = new Neuron(nId, activationFunction, inputSummingFunction);
          hiddenLayer.addNeuron(neuron);
          neuronMap.put(nId, neuron);
        }
        hiddenLayers.add(hiddenLayer);
      }

      // Output Layer
      Layer<Neuron> outputLayer = new Layer<>(networkRepresentation.getOutputLayer().getId());
      for (String nId : networkRepresentation.getOutputLayer().getNeuronIds()) {
        Neuron neuron = new Neuron(nId, activationFunction, inputSummingFunction);
        outputLayer.addNeuron(neuron);
        neuronMap.put(nId, neuron);
      }

      // Connections
      for (SerializableConnection sc : networkRepresentation.getConnections()) {
        Neuron source = neuronMap.get(sc.getSourceId());
        Neuron target = neuronMap.get(sc.getTargetId());
        if (source == null) {
          throw new BuildException("Could not find source node %s", sc.getSourceId());
        }
        if (target == null) {
          throw new BuildException("Could not find target node %s", sc.getTargetId());
        }
        Connection connection = new Connection(source, target, sc.weight);
        target.addInputConnection(connection);
      }

      return new Network(networkId, inputLayer, hiddenLayers, outputLayer);
    }

  }

}
