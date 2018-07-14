package lu.unreal.omnius.network;

import java.util.Random;

public class Connection {

  private final String id;

  private float weight;
  private final Neuron source;
  private final Neuron target;

  public Connection(Neuron source, Neuron target) {
    this.weight = new Random().nextFloat();
    this.source = source;
    this.target = target;
    this.id = source.getId() + "-" + target.getId();
  }

  public Connection(Neuron source, Neuron target, float weight) {
    this.weight = weight;
    this.source = source;
    this.target = target;
    this.id = source.getId() + "-" + target.getId();
  }

  public float getWeight() {
    return weight;
  }

  public void setWeight(float weight) {
    this.weight = weight;
  }

  public float getInput(long networkHash) {
    return source.getOutput(networkHash);
  }

  public float getOutput(long networkHash) {
    return source.getOutput(networkHash) * weight;
  }

  public String getId() {
    return id;
  }

  public Neuron getSource() {
    return source;
  }

  public Neuron getTarget() {
    return target;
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
    Connection other = (Connection) obj;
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
    builder.append("Connection [id=");
    builder.append(id);
    builder.append(", weight=");
    builder.append(weight);
    builder.append("]");
    return builder.toString();
  }

}
