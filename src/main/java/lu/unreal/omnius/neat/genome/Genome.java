package lu.unreal.omnius.neat.genome;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.google.common.base.Preconditions;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSortedMap;
import com.google.common.collect.Multimap;

import lu.unreal.omnius.neat.genome.NodeGene.NodeType;

public class Genome implements Comparable<Genome> {

  private SortedMap<Integer, NodeGene> nodes = new TreeMap<>();
  private SortedMap<Integer, ConnectionGene> connections = new TreeMap<>();

  private double fitness = 0;
  private double adjustedFitness = 0;
  private double selectionFitness = 0;
  private Integer species;

  private final int inputNodesCount;
  private final int biasNodesCount;
  private final int outputNodesCount;

  public Genome(int inputNodes, int biasNodes, int outputNodes) {
    this.inputNodesCount = inputNodes;
    this.biasNodesCount = biasNodes;
    this.outputNodesCount = outputNodes;
  }

  public int getInputNodesCount() {
    return inputNodesCount;
  }

  public int getBiasNodesCount() {
    return biasNodesCount;
  }

  public int getOutputNodesCount() {
    return outputNodesCount;
  }

  public ImmutableList<NodeGene> getNodes() {
    generateNodes();
    return nodes.values()
        .stream()
        .sorted()
        .collect(ImmutableList.toImmutableList());
  }

  public int getNextNodeId() {
    return connections.values()
        .stream()
        .mapToInt(c -> Math.max(c.getSourceNode(), c.getTargetNode()))
        .max().orElse(0) + 1;
  }

  public ImmutableSortedMap<Integer, ConnectionGene> getConnections() {
    return ImmutableSortedMap.copyOf(connections);
  }

  public Genome addConnection(ConnectionGene connection) {
    connections.put(connection.getInnovationNumber(), connection);
    return this;
  }

  public Genome removeConnection(ConnectionGene connection) {
    connections.remove(connection.getInnovationNumber());
    return this;
  }

  public Genome removeConnection(Integer innovationNumber) {
    connections.remove(innovationNumber);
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

  public Integer getSpecies() {
    return species;
  }

  public void setSpecies(Integer species) {
    this.species = species;
  }

  public Genome copy() {
    Genome copy = new Genome(inputNodesCount, biasNodesCount, outputNodesCount);

    connections.values().stream()
        .map(ConnectionGene::copy)
        .forEach(copy::addConnection);

    return copy;
  }

  public double compatibilityDistance(Genome other, double c1, double c2, double c3) {
    if (other == this) {
      return 0;
    }

    int matching = 0;
    int disjoint = 0;
    int excess = 0;
    float weight = 0;
    int lowMaxInnovation;

    TreeMap<Integer, ConnectionGene> geneMap1 = new TreeMap<>();
    TreeMap<Integer, ConnectionGene> geneMap2 = new TreeMap<>();

    for (ConnectionGene con : connections.values()) {
      geneMap1.put(con.getInnovationNumber(), con);
    }

    for (ConnectionGene con : other.connections.values()) {
      geneMap2.put(con.getInnovationNumber(), con);
    }

    if (geneMap1.isEmpty() || geneMap2.isEmpty()) {
      lowMaxInnovation = 0;
    } else {
      lowMaxInnovation = Math.min(geneMap1.lastKey(), geneMap2.lastKey());
    }

    Set<Integer> innovationP1 = geneMap1.keySet();
    Set<Integer> innovationP2 = geneMap2.keySet();

    Set<Integer> allInnovations = new HashSet<Integer>(innovationP1);
    allInnovations.addAll(innovationP2);

    for (Integer key : allInnovations) {

      if (geneMap1.containsKey(key) && geneMap2.containsKey(key)) {
        matching++;
        weight += Math.abs(geneMap1.get(key).getWeight() - geneMap2.get(key).getWeight());
      } else {
        if (key < lowMaxInnovation) {
          disjoint++;
        } else {
          excess++;
        }
      }

    }

    int n = matching + disjoint + excess;
    if (n < 20) {
      n = 1;
    }

    double disjointAndExcessGenes = (c1 * excess) / n + (c2 * disjoint) / n;
    if (matching > 0) {
      return disjointAndExcessGenes + c3 * (weight / matching);
    }

    return disjointAndExcessGenes;

  }

  public boolean isConnected(NodeGene node1, NodeGene node2) {
    for (ConnectionGene c : connections.values()) {
      if (c.contains(node1) && c.contains(node2)) {
        return true;
      }
    }

    return false;
  }

  public double[] evaluate(double[] input, Function<Double, Double> activationFunction) {
    generateNodes();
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
    double[] output = new double[outputNodesCount];
    index = 0;
    for (NodeGene o : outputNodes) {
      output[index++] = evaluateNode(o.getId(), activationFunction, valuesMap, connectionMap, 100);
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
      Multimap<Integer, ConnectionGene> connectionMap,
      int limit) {
    if (limit <= 0) {
      System.out.println("Limit reached");
      System.out.println("Nodes: " + nodes.values().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connect.ions: " + connections.values().stream()
          .filter(c -> nodes.containsKey(c.getSourceNode()))
          .filter(c -> nodes.containsKey(c.getTargetNode()))
          .map(n -> String.format("[%d, %d]", n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      return 0;
    }
    if (!nodes.containsKey(nodeId)) {
      return 0;
    }
    if (valuesMap.containsKey(nodeId)) {
      return valuesMap.get(nodeId);
    }

    // Sum inputs
    double input = 0;
    for (ConnectionGene c : connectionMap.get(nodeId)) {
      input += c.getWeight() * evaluateNode(c.getSourceNode(), activationFunction, valuesMap, connectionMap, limit - 1);
    }
    double output = activationFunction.apply(input);
    valuesMap.put(nodeId, output);
    return output;

  }

  private void generateNodes() {
    int nodeIndex = 1;
    nodes.clear();

    for (int i = 0; i < inputNodesCount; i++) {
      nodes.put(nodeIndex, new NodeGene(nodeIndex, NodeType.INPUT));
      nodeIndex++;
    }

    for (int i = 0; i < biasNodesCount; i++) {
      nodes.put(nodeIndex, new NodeGene(nodeIndex, NodeType.BIAS));
      nodeIndex++;
    }

    for (int i = 0; i < outputNodesCount; i++) {
      nodes.put(nodeIndex, new NodeGene(nodeIndex, NodeType.OUTPUT));
      nodeIndex++;
    }

    for (ConnectionGene c : connections.values()) {
      int sourceNode = c.getSourceNode();
      if (!nodes.containsKey(sourceNode)) {
        nodes.put(sourceNode, new NodeGene(sourceNode, NodeType.HIDDEN));
      }
      Integer targetNode = c.getTargetNode();
      if (!nodes.containsKey(targetNode)) {
        nodes.put(targetNode, new NodeGene(targetNode, NodeType.HIDDEN));
      }
    }
  }

  @Override
  public int compareTo(Genome o) {
    return -Double.compare(fitness, o.fitness);
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Genome [fitness=");
    builder.append(fitness);
    builder.append(", nodes=");
    builder.append(nodes);
    builder.append(", connections=");
    builder.append(connections);
    builder.append(", selectionFitness=");
    builder.append(selectionFitness);
    builder.append(", adjustedFitness=");
    builder.append(adjustedFitness);
    builder.append(", species=");
    builder.append(species);
    builder.append("]");
    return builder.toString();
  }

}
