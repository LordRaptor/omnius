package lu.unreal.omnius.neat.genome;

public class ConnectionGene implements Comparable<ConnectionGene> {

  private final Integer sourceNode;
  private final Integer targetNode;
  private final int innovationNumber;

  private boolean expressed;
  private double weight;

  public ConnectionGene(int sourceNode, int targetNode, int innovationNumber, boolean expressed, double weight) {
    this.sourceNode = sourceNode;
    this.targetNode = targetNode;
    this.innovationNumber = innovationNumber;
    this.expressed = expressed;
    this.weight = weight;
  }

  public Integer getSourceNode() {
    return sourceNode;
  }

  public Integer getTargetNode() {
    return targetNode;
  }

  public int getInnovationNumber() {
    return innovationNumber;
  }

  public boolean isExpressed() {
    return expressed;
  }

  public ConnectionGene setExpressed(boolean expressed) {
    this.expressed = expressed;
    return this;
  }

  public double getWeight() {
    return weight;
  }

  public ConnectionGene setWeight(double weight) {
    this.weight = weight;
    return this;
  }

  public ConnectionGene copy() {
    return new ConnectionGene(sourceNode, targetNode, innovationNumber, expressed, weight);
  }

  public boolean contains(NodeGene node) {
    return contains(node.getId());
  }

  public boolean contains(Integer node) {
    return sourceNode == node || targetNode == node;
  }

  @Override
  public int compareTo(ConnectionGene o) {
    return Integer.compare(innovationNumber, o.innovationNumber);
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + sourceNode;
    result = prime * result + targetNode;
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
    ConnectionGene other = (ConnectionGene) obj;
    if (sourceNode != other.sourceNode) {
      return false;
    }
    if (targetNode != other.targetNode) {
      return false;
    }
    return true;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("[sourceNode=");
    builder.append(sourceNode);
    builder.append(", targetNode=");
    builder.append(targetNode);
    builder.append(", innovationNumber=");
    builder.append(innovationNumber);
    builder.append(", expressed=");
    builder.append(expressed);
    builder.append(", weight=");
    builder.append(weight);
    builder.append("]");
    return builder.toString();
  }

}
