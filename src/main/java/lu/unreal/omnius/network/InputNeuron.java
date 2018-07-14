package lu.unreal.omnius.network;

public class InputNeuron extends Neuron {
  private float value;

  public InputNeuron(String id) {
    super(id);
  }

  public InputNeuron setInput(float value) {
    this.value = value;
    return this;
  }

  @Override
  public float getOutput(long networkHash) {
    return value;
  }
}
