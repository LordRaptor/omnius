package lu.unreal.omnius.neuralnet.network;

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import com.google.common.base.Preconditions;
import com.google.common.collect.ImmutableList;
import com.google.common.hash.HashCode;
import com.google.common.hash.HashFunction;
import com.google.common.hash.Hasher;
import com.google.common.hash.Hashing;

public class Network {

  private final String id;

  private final Layer<InputNeuron> inputLayer;
  private final ImmutableList<Layer<Neuron>> hiddenLayers;
  private final Layer<Neuron> outputLayer;

  public Network(String id, Layer<InputNeuron> inputLayer, List<Layer<Neuron>> hiddenLayers, Layer<Neuron> outputLayer) {
    this.id = id;
    this.inputLayer = inputLayer;
    this.hiddenLayers = ImmutableList.copyOf(hiddenLayers);
    this.outputLayer = outputLayer;
  }

  public String getId() {
    return id;
  }

  public Layer<InputNeuron> getInputLayer() {
    return inputLayer;
  }

  public ImmutableList<Layer<Neuron>> getHiddenLayers() {
    return hiddenLayers;
  }

  public Layer<Neuron> getOutputLayer() {
    return outputLayer;
  }

  public double[] calculate(double[] input) {
    Preconditions.checkArgument(input.length == inputLayer.getNeurons().size(), "Input size does not match input layer");

    int index = 0;
    for (InputNeuron n : inputLayer) {
      n.setInput(input[index]);
      index++;
    }
    long inputHash = networkHash(input).asLong();
    List<Neuron> outputNeurons = outputLayer.getNeurons();
    double[] output = new double[outputNeurons.size()];
    index = 0;
    for (Neuron n : outputNeurons) {
      output[index] = n.getOutput(inputHash);
      index++;
    }

    return output;
  }

  private HashCode networkHash(double[] input) {
    HashFunction hf = Hashing.sha256();
    Hasher hasher = hf.newHasher();

    for (double i : input) {
      hasher.putDouble(i);
    }

    for (Neuron n : outputLayer) {
      hasher.putString(n.getId(), Charset.defaultCharset());
      for (Connection c : n.getInputs()) {
        hasher.putDouble(c.getWeight());
        hasher.putString(c.getSource().getId(), Charset.defaultCharset());
      }
    }

    for (Layer<Neuron> l : hiddenLayers) {
      for (Neuron n : l) {
        hasher.putString(n.getId(), Charset.defaultCharset());
        for (Connection c : n.getInputs()) {
          hasher.putDouble(c.getWeight());
          hasher.putString(c.getSource().getId(), Charset.defaultCharset());
        }
      }
    }

    for (Neuron n : inputLayer) {
      hasher.putString(n.getId(), Charset.defaultCharset());
    }

    return hasher.hash();
  }

  public Network copy() {
    Map<String, Neuron> neuronMap = new HashMap<>();

    Layer<InputNeuron> inputLayerCopy = new Layer<>(inputLayer.getId());
    for (InputNeuron in : inputLayer) {
      InputNeuron inCp = new InputNeuron(in.getId());
      inputLayerCopy.addNeuron(inCp);
      neuronMap.put(in.getId(), inCp);
    }

    List<Layer<Neuron>> hiddenLayersCopy = new LinkedList<>();
    for (Layer<Neuron> hiddenLayer : hiddenLayers) {
      Layer<Neuron> hiddenLayerCopy = new Layer<>(hiddenLayer.getId());
      for (Neuron n : hiddenLayer) {
        Neuron c = new Neuron(n.getId(), n.getActivationFunction(), n.getInputSummingFunction());
        hiddenLayerCopy.addNeuron(c);
        neuronMap.put(n.getId(), c);

        for (Connection con : n.getInputs()) {
          c.addInputConnection(neuronMap.get(con.getSource().getId()), con.getWeight());
        }
      }
      hiddenLayersCopy.add(hiddenLayerCopy);
    }

    Layer<Neuron> outputLayerCopy = new Layer<>(outputLayer.getId());
    for (Neuron n : outputLayer) {
      Neuron c = new Neuron(n.getId(), n.getActivationFunction(), n.getInputSummingFunction());
      outputLayerCopy.addNeuron(c);
      neuronMap.put(n.getId(), c);

      for (Connection con : n.getInputs()) {
        c.addInputConnection(neuronMap.get(con.getSource().getId()), con.getWeight());
      }
    }

    return new Network(id, inputLayerCopy, hiddenLayersCopy, outputLayerCopy);
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + ((hiddenLayers == null) ? 0 : hiddenLayers.hashCode());
    result = prime * result + ((id == null) ? 0 : id.hashCode());
    result = prime * result + ((inputLayer == null) ? 0 : inputLayer.hashCode());
    result = prime * result + ((outputLayer == null) ? 0 : outputLayer.hashCode());
    return result;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj == null) {
      return false;
    }
    if (getClass() != obj.getClass()) {
      return false;
    }
    Network other = (Network) obj;
    if (hiddenLayers == null) {
      if (other.hiddenLayers != null) {
        return false;
      }
    } else if (!hiddenLayers.equals(other.hiddenLayers)) {
      return false;
    }
    if (id == null) {
      if (other.id != null) {
        return false;
      }
    } else if (!id.equals(other.id)) {
      return false;
    }
    if (inputLayer == null) {
      if (other.inputLayer != null) {
        return false;
      }
    } else if (!inputLayer.equals(other.inputLayer)) {
      return false;
    }
    if (outputLayer == null) {
      if (other.outputLayer != null) {
        return false;
      }
    } else if (!outputLayer.equals(other.outputLayer)) {
      return false;
    }
    return true;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Network [id=");
    builder.append(id);
    builder.append(", inputLayer=");
    builder.append(inputLayer);
    builder.append(", hiddenLayers=");
    builder.append(hiddenLayers);
    builder.append(", outputLayer=");
    builder.append(outputLayer);
    builder.append("]");
    return builder.toString();
  }

}
