package lu.unreal.omnius.network;

import java.util.Collection;
import java.util.LinkedList;
import java.util.List;

public class Layer<T extends Neuron> {

  private final String id;
  private List<T> neurons;

  public Layer(String id) {
    this.id = id;
    this.neurons = new LinkedList<>();
  }

  public Layer(String id, List<T> neurons) {
    this.id = id;
    this.neurons = neurons;
  }

  public String getId() {
    return id;
  }

  public List<T> getNeurons() {
    return neurons;
  };

  public Layer addNeuron(T neuron) {
    this.neurons.add(neuron);
    return this;
  }

  public Layer setNeurons(Collection<T> neurons) {
    this.neurons.clear();
    this.neurons.addAll(neurons);
    return this;
  }

  public boolean removeNeuron(T neuron) {
    return this.neurons.remove(neuron);
  }

  public int getSize() {
    return neurons.size();
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + ((id == null) ? 0 : id.hashCode());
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
    Layer other = (Layer) obj;
    if (id == null) {
      if (other.id != null) {
        return false;
      }
    } else if (!id.equals(other.id)) {
      return false;
    }
    return true;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Layer [id=");
    builder.append(id);
    builder.append(", neurons=");
    builder.append(neurons);
    builder.append("]");
    return builder.toString();
  }

}
