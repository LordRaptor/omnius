package lu.unreal.omnius.neuralnet.builder;

import lu.unreal.omnius.neuralnet.network.Network;

public interface NetworkBuilder {

  Network build(String networkId) throws BuildException;

  public class BuildException extends Exception {

    private static final long serialVersionUID = 4583700101043469886L;

    public BuildException(String message, Throwable cause, Object... messageArgs) {
      super(String.format(message, messageArgs), cause);
    }

    public BuildException(String message, Object... messageArgs) {
      super(String.format(message, messageArgs));
    }

    public BuildException(Throwable cause) {
      super(cause);
    }

  }
}
