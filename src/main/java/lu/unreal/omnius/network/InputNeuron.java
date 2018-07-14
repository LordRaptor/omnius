package lu.unreal.omnius.network;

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
}
