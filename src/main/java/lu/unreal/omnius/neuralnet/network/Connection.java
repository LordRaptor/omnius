package lu.unreal.omnius.neuralnet.network;

import java.util.Random;

public class Connection {

  private final String id;

  private double weight;
  private final Neuron source;
  private final Neuron target;

  public Connection(Neuron source, Neuron target) {
    this.weight = new Random().nextFloat();
    this.source = source;
    this.target = target;
    this.id = source.getId() + "-" + target.getId();
  }

  public Connection(Neuron source, Neuron target, double weight) {
    this.weight = weight;
    this.source = source;
    this.target = target;
    this.id = source.getId() + "-" + target.getId();
  }

  public double getWeight() {
    return weight;
  }

  public void setWeight(double weight) {
    this.weight = weight;
  }

  public double getInput(long networkHash) {
    return source.getOutput(networkHash);
  }

  public double getOutput(long networkHash) {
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
    result = prime * result + ((source == null) ? 0 : source.getId().hashCode());
    result = prime * result + ((target == null) ? 0 : target.getId().hashCode());
    long temp;
    temp = Double.doubleToLongBits(weight);
    result = prime * result + (int) (temp ^ (temp >>> 32));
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
    if (source == null) {
      if (other.source != null) {
        return false;
      }
    } else if (!source.getId().equals(other.source.getId())) {
      return false;
    }
    if (target == null) {
      if (other.target != null) {
        return false;
      }
    } else if (!target.getId().equals(other.target.getId())) {
      return false;
    }
    if (Double.doubleToLongBits(weight) != Double.doubleToLongBits(other.weight)) {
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
