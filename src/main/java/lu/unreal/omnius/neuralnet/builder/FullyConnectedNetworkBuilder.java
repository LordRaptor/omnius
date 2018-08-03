package lu.unreal.omnius.neuralnet.builder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import lu.unreal.omnius.neuralnet.network.Connection;
import lu.unreal.omnius.neuralnet.network.InputNeuron;
import lu.unreal.omnius.neuralnet.network.Layer;
import lu.unreal.omnius.neuralnet.network.Network;
import lu.unreal.omnius.neuralnet.network.Neuron;

public class FullyConnectedNetworkBuilder implements NetworkBuilder {

  final int inputSize;
  final int outputSize;

  List<Integer> hiddenLayerSizes = new LinkedList<>();

  private Function<Double, Double> activationFunction = Neuron.LOGISTIC_CURVE;
  private BiFunction<Collection<Connection>, Long, Double> inputSummingFunction = Neuron.DEFAULT_SUMMING_FUNCTION;

  public FullyConnectedNetworkBuilder(int inputSize, int outputSize) {
    this.inputSize = inputSize;
    this.outputSize = outputSize;
  }

  public FullyConnectedNetworkBuilder addHiddenLayer(int size) {
    hiddenLayerSizes.add(size);
    return this;
  }

  public FullyConnectedNetworkBuilder setActivationFunction(Function<Double, Double> activationFunction) {
    this.activationFunction = activationFunction;
    return this;
  }

  public FullyConnectedNetworkBuilder setInputSummingFunction(BiFunction<Collection<Connection>, Long, Double> inputSummingFunction) {
    this.inputSummingFunction = inputSummingFunction;
    return this;
  }

  @Override
  public Network build(String networkId) {

    Layer<InputNeuron> inputLayer = new Layer<>("input layer");
    for (int i = 0; i < inputSize; i++) {
      inputLayer.addNeuron(new InputNeuron("input-" + i));
    }

    List<Layer<Neuron>> hiddenLayers = new ArrayList<>(hiddenLayerSizes.size());
    int depth = 0;
    for (Integer s : hiddenLayerSizes) {
      Layer<Neuron> hiddenLayer = new Layer<>("hidden layer " + depth);

      // Create neurons
      for (int i = 0; i < s; i++) {
        hiddenLayer.addNeuron(new Neuron("hidden-" + depth + "-" + i, activationFunction, inputSummingFunction));
        // Add connections
        if (hiddenLayers.isEmpty()) {
          fullyConnectLayers(inputLayer, hiddenLayer);
        } else {
          fullyConnectLayers(hiddenLayers.get(depth - 1), hiddenLayer);
        }
      }
      hiddenLayers.add(hiddenLayer);
      depth++;
    }

    Layer<Neuron> outputLayer = new Layer<>("output layer");
    for (int i = 0; i < outputSize; i++) {
      outputLayer.addNeuron(new Neuron("output-" + i, activationFunction, inputSummingFunction));
    }
    if (hiddenLayers.isEmpty()) {
      fullyConnectLayers(inputLayer, outputLayer);
    } else {
      fullyConnectLayers(hiddenLayers.get(depth - 1), outputLayer);
    }

    return new Network(networkId, inputLayer, hiddenLayers, outputLayer);
  }

  private void fullyConnectLayers(Layer<? extends Neuron> source, Layer<? extends Neuron> target) {
    for (Neuron t : target.getNeurons()) {
      for (Neuron s : source.getNeurons()) {
        t.addInputConnection(s);
      }
    }
  }

}
