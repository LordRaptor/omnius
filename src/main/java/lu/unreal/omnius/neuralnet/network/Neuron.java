package lu.unreal.omnius.neuralnet.network;

import java.util.Collection;
import java.util.LinkedList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

public class Neuron {

  public static final BiFunction<Collection<Connection>, Long, Double> DEFAULT_SUMMING_FUNCTION = (l, i) -> l.stream()
      .mapToDouble(c -> c.getOutput(i))
      .sum();

  public static final Function<Double, Double> LOGISTIC_CURVE = x -> 1.0 / (1.0 + Math.exp(-x));

  private final String id;

  private List<Connection> inputs = new LinkedList<>();

  private final Function<Double, Double> activationFunction;
  private final BiFunction<Collection<Connection>, Long, Double> inputSummingFunction;

  private double value;
  private long lastInputHash = -1;

  public Neuron(String id) {
    this.id = id;
    this.activationFunction = LOGISTIC_CURVE;
    this.inputSummingFunction = DEFAULT_SUMMING_FUNCTION;
  }

  public Neuron(String id, Function<Double, Double> activationFunction) {
    this.id = id;
    this.activationFunction = activationFunction;
    this.inputSummingFunction = DEFAULT_SUMMING_FUNCTION;
  }

  public Neuron(String id, Function<Double, Double> activationFunction, BiFunction<Collection<Connection>, Long, Double> summingFunction) {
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

  double getOutput(long networkHash) {
    if (lastInputHash != networkHash) {
      double input = inputSummingFunction.apply(inputs, networkHash);
      value = activationFunction.apply(input);
      lastInputHash = networkHash;
    }
    return value;

  }

  Function<Double, Double> getActivationFunction() {
    return activationFunction;
  }

  BiFunction<Collection<Connection>, Long, Double> getInputSummingFunction() {
    return inputSummingFunction;
  }

  public List<Connection> getInputs() {
    return inputs;
  }

  public void addInputConnection(Neuron source) {
    addInputConnection(new Connection(source, this));
  }

  public void addInputConnection(Neuron source, double weight) {
    addInputConnection(new Connection(source, this, weight));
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
    result = prime * result + ((inputs == null) ? 0 : inputs.hashCode());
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
    if (inputs == null) {
      if (other.inputs != null) {
        return false;
      }
    } else if (!inputs.equals(other.inputs)) {
      return false;
    }
    return true;
  }

}
