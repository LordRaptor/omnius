package lu.unreal.omnius.neat.genome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;

import lu.unreal.omnius.neat.genome.NodeGene.NodeType;

public class Genome implements Comparable<Genome> {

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

  public double[] evaluate(double[] input, Function<Double, Double> activationFunction) {
    List<NodeGene> inputNodes = getNodesOfType(NodeType.INPUT);
    Preconditions.checkArgument(input.length == inputNodes.size(), "Argument 'input' must have " + inputNodes.size() + " elements");

    List<NodeGene> biasNodes = getNodesOfType(NodeType.BIAS);

    List<NodeGene> outputNodes = getNodesOfType(NodeType.OUTPUT);

    // Populate values map with inputs and biases
    Map<Integer, Double> valuesMap = new HashMap<>();
    int index = 0;
    for (NodeGene i : inputNodes) {
      valuesMap.put(i.getId(), input[index++]);
    }

    for (NodeGene b : biasNodes) {
      valuesMap.put(b.getId(), 1.0);
    }

    // Create connection map to avoid looping more than once over the
    // connections
    Multimap<Integer, ConnectionGene> connectionMap = HashMultimap.create();
    for (ConnectionGene c : connections.values()) {
      if (c.isExpressed()) {
        connectionMap.put(c.getTargetNode(), c);
      }
    }

    // Calculate output
    double[] output = new double[outputNodes.size()];
    index = 0;
    for (NodeGene o : outputNodes) {
      output[index++] = evaluateNode(o.getId(), activationFunction, valuesMap, connectionMap);
    }

    return output;
  }

  private List<NodeGene> getNodesOfType(NodeType type) {
    return nodes.values()
        .stream()
        .filter(n -> n.getType() == type)
        .sorted()
        .collect(Collectors.toList());
  }

  /**
   * Evaluates nodes recursively, will terminate since valuesMap contains the
   * inputs
   *
   * @param nodeId
   * @param activationFunction
   * @param valuesMap
   * @param connectionMap
   * @return
   */
  private double evaluateNode(Integer nodeId,
      Function<Double, Double> activationFunction,
      Map<Integer, Double> valuesMap,
      Multimap<Integer, ConnectionGene> connectionMap) {
    if (valuesMap.containsKey(nodeId)) {
      return valuesMap.get(nodeId);
    }

    // Sum inputs
    double input = 0;
    for (ConnectionGene c : connectionMap.get(nodeId)) {
      input += c.getWeight() * evaluateNode(c.getSourceNode(), activationFunction, valuesMap, connectionMap);
    }
    double output = activationFunction.apply(input);
    valuesMap.put(nodeId, output);
    return output;

  }

  @Override
  public int compareTo(Genome o) {
    return -Double.compare(fitness, o.fitness);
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
