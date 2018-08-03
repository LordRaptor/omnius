package lu.unreal.omnius.neat.genome;

public class NodeGene implements Comparable<NodeGene> {

  public enum NodeType {
    INPUT,
    BIAS,
    HIDDEN,
    OUTPUT;
  }

  private final Integer id;
  private final NodeType type;

  public NodeGene(int id, NodeType type) {
    this.id = id;
    this.type = type;
  }

  public Integer getId() {
    return id;
  }

  public NodeType getType() {
    return type;
  }

  public boolean canConnectInput() {
    return type != NodeType.INPUT && type != NodeType.BIAS;
  }

  public boolean canConnectOutput() {
    return type != NodeType.OUTPUT;
  }

  public NodeGene copy() {
    return new NodeGene(id, type);
  }

  @Override
  public int compareTo(NodeGene o) {
    return id.compareTo(o.id);
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + id;
    result = prime * result + ((type == null) ? 0 : type.hashCode());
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
    NodeGene other = (NodeGene) obj;
    if (id != other.id) {
      return false;
    }
    if (type != other.type) {
      return false;
    }
    return true;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("[id=");
    builder.append(id);
    builder.append(", type=");
    builder.append(type);
    builder.append("]");
    return builder.toString();
  }

}
