package lu.unreal.omnius.network;

import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

public class Neuron {

  public static final BiFunction<Collection<Connection>, Long, Float> DEFAULT_SUMMING_FUNCTION = (l, i) -> (float) l.stream()
      .mapToDouble(c -> c.getOutput(i))
      .sum();

  public static final Function<Float, Float> LOGISTIC_CURVE = x -> 1f / (1f + (float) Math.exp(-x));

  private final String id;

  private List<Connection> inputs = new LinkedList<>();

  private final Function<Float, Float> activationFunction;
  private final BiFunction<Collection<Connection>, Long, Float> inputSummingFunction;

  private float value;
  private long lastInputHash = -1;

  public Neuron(String id) {
    this.id = id;
    this.activationFunction = LOGISTIC_CURVE;
    this.inputSummingFunction = DEFAULT_SUMMING_FUNCTION;
  }

  public Neuron(String id, Function<Float, Float> activiationFunction) {
    this.id = id;
    this.activationFunction = activiationFunction;
    this.inputSummingFunction = DEFAULT_SUMMING_FUNCTION;
  }

  public Neuron(String id, Function<Float, Float> activationFunction, BiFunction<Collection<Connection>, Long, Float> summingFunction) {
    this.id = id;
    this.activationFunction = activationFunction;
    this.inputSummingFunction = summingFunction;
  }

  public String getId() {
    return id;
  }

  void reset() {
    lastInputHash = -1;
  }

  float getOutput(long networkHash) {
    if (lastInputHash != networkHash) {
      float input = inputSummingFunction.apply(inputs, networkHash);
      value = activationFunction.apply(input);
      lastInputHash = networkHash;
    }
    return value;

  }

  public List<Connection> getInputs() {
    return inputs;
  }

  public void addInputConnection(Neuron source, Neuron target) {
    addInputConnection(new Connection(source, target));
  }

  public void addInputConnection(Neuron source, Neuron target, float weight) {
    addInputConnection(new Connection(source, target, weight));
  }

  public void addInputConnection(Connection input) {
    this.inputs.add(input);
  }

  public boolean removeInputConnection(Connection input) {
    return this.inputs.remove(input);
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Neuron [id=");
    builder.append(id);
    builder.append(", value=");
    builder.append(value);
    builder.append(", lastInputHash=");
    builder.append(lastInputHash);
    builder.append("]");
    return builder.toString();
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
    Neuron other = (Neuron) obj;
    if (id == null) {
      if (other.id != null) {
        return false;
      }
    } else if (!id.equals(other.id)) {
      return false;
    }
    return true;
  }

}
