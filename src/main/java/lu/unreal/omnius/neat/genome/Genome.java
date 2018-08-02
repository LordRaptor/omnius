package lu.unreal.omnius.neat.genome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class Genome {

  private Map<Integer, NodeGene> nodes = new HashMap<>();
  private Map<Integer, ConnectionGene> connections = new HashMap<>();

  private double fitness = 0;
  private double adjustedFitness = 0;
  private double selectionFitness = 0;
  private int species;

  public Genome() {

  }

  public Map<Integer, NodeGene> getNodes() {
    return nodes;
  }

  public Genome addNode(NodeGene node) {
    nodes.put(node.getId(), node);
    return this;
  }

  public Map<Integer, ConnectionGene> getConnections() {
    return connections;
  }

  public Genome addConnection(ConnectionGene connection) {
    connections.put(connection.getInnovationNumber(), connection);
    return this;
  }

  public double getFitness() {
    return fitness;
  }

  public Genome setFitness(double fitness) {
    this.fitness = fitness;
    return this;
  }

  public double getAdjustedFitness() {
    return adjustedFitness;
  }

  public Genome setAdjustedFitness(double adjustedFitness) {
    this.adjustedFitness = adjustedFitness;
    return this;
  }

  public double getSelectionFitness() {
    return selectionFitness;
  }

  public Genome setSelectionFitness(double selectionFitness) {
    this.selectionFitness = selectionFitness;
    return this;
  }

  public int getSpecies() {
    return species;
  }

  public void setSpecies(int species) {
    this.species = species;
  }

  public Genome copy() {
    Genome copy = new Genome();
    nodes.values().stream()
        .map(NodeGene::copy)
        .forEach(copy::addNode);

    connections.values().stream()
        .map(ConnectionGene::copy)
        .forEach(copy::addConnection);

    return copy;
  }

  public double compatibilityDistance(Genome other, double c1, double c2, double c3) {
    final int n = Math.max(nodes.size(), other.nodes.size());

    int maxInnovationNumber1 = connections.keySet()
        .stream()
        .mapToInt(Integer::intValue)
        .max()
        .orElse(0);

    int maxInnovationNumber2 = other.connections.keySet()
        .stream()
        .mapToInt(Integer::intValue)
        .max()
        .orElse(0);

    int maxInnovation = Math.max(maxInnovationNumber1, maxInnovationNumber2);

    int matchingGenesCount = 0;
    double summedWeightDifferences = 0;
    int disjointGenesCount = 0;
    int excessGenesCount = 0;

    for (int i = 0; i <= maxInnovation; i++) {
      Integer k = i;
      if (connections.containsKey(k) && other.connections.containsKey(k)) {
        matchingGenesCount++;
        summedWeightDifferences += Math.abs(connections.get(k).getWeight() - other.connections.get(k).getWeight());
      } else if (i <= maxInnovationNumber1 && (connections.containsKey(k) || other.connections.containsKey(k))) {
        disjointGenesCount++;
      } else if (other.connections.containsKey(k)) {
        excessGenesCount++;
      }
    }

    return (c1 * excessGenesCount) / n + (c2 * disjointGenesCount) / n + c3 * (summedWeightDifferences / matchingGenesCount);

  }

  public boolean isConnected(NodeGene node1, NodeGene node2) {
    for (ConnectionGene c : connections.values()) {
      Set<Integer> sourceAndTargetSet = new HashSet<>();
      sourceAndTargetSet.add(c.getSourceNode());
      sourceAndTargetSet.add(c.getTargetNode());
      if (sourceAndTargetSet.contains(node1.getId()) && sourceAndTargetSet.contains(node2.getId())) {
        return true;
      }
    }

    return false;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Genome [nodes=");
    builder.append(nodes);
    builder.append(", connections=");
    builder.append(connections);
    builder.append(", fitness=");
    builder.append(fitness);
    builder.append(", adjustedFitness=");
    builder.append(adjustedFitness);
    builder.append(", species=");
    builder.append(species);
    builder.append("]");
    return builder.toString();
  }

}
