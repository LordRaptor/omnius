package lu.unreal.omnius.neuralnet.network;

public class InputNeuron extends Neuron {
  private double value;

  public InputNeuron(String id) {
    super(id);
  }

  public InputNeuron setInput(double value) {
    this.value = value;
    return this;
  }

  @Override
  public double getOutput(long networkHash) {
    return value;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("InputNeuron [id=");
    builder.append(getId());
    builder.append(", value=");
    builder.append(value);
    builder.append("]");
    return builder.toString();
  }

}
