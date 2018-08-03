package lu.unreal.omnius.neat;

import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.google.common.collect.Range;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.genome.NodeGene;
import lu.unreal.omnius.neat.population.InnovationGenerator;

public class Mutations {

  private final Random rng;
  private final InnovationGenerator innovationGenerator;

  public Mutations(Random rng, InnovationGenerator innovationGenerator) {
    this.rng = rng;
    this.innovationGenerator = innovationGenerator;
  }

  public Mutations(InnovationGenerator innovationGenerator) {
    this(new Random(), innovationGenerator);
  }

  public void addConnectionMutate(Genome genome, Range<Double> weightRange) {
    if (genome.hasCycle() || genome.hasDuplicateConnections()) {

      System.out.println("Nodes: " + genome.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + genome.getConnections().values().stream()
          .map(n -> String.format("[%d, %d]", n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      System.out.println("Add connection failure before");
    }

    // Select random nodes
    NodeGene source = getRandomNode(genome);

    if (source == null) {
      return;
    }

    NodeGene target;
    if (source.canConnectOutput()) {
      final NodeGene localSource = source;
      target = getRandomNode(genome, n -> n.canConnectInput() && !genome.isConnected(localSource, n) && !hasPath(genome, n, localSource));
    } else {
      target = source;
      final NodeGene localTarget = target;
      source = getRandomNode(genome, n -> n.canConnectOutput() && !genome.isConnected(n, localTarget) && !hasPath(genome, localTarget, n));
    }

    if (source == null || target == null || source == target) {
      return;
    }

    int sourceId = source.getId();
    int targetId = target.getId();

    double weight = weightRange.lowerEndpoint() + (weightRange.upperEndpoint() - weightRange.lowerEndpoint()) * rng.nextDouble();
    int innovationNumber = innovationGenerator.getNextInnovationNumber(sourceId, targetId);
    genome.addConnection(new ConnectionGene(sourceId, targetId, innovationNumber, true, weight));

    if (genome.hasCycle() || genome.hasDuplicateConnections()) {

      System.out.println("Nodes: " + genome.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + genome.getConnections().values().stream()
          .map(n -> String.format("[%d, %d]", n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      System.out.println("Add connection failure");
    }
  }

  public void addNodeMutate(Genome genome) {
    if (genome.hasCycle() || genome.hasDuplicateConnections()) {
      System.out.println("Nodes: " + genome.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + genome.getConnections().values().stream()
          .map(n -> String.format("[%d, %d]", n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      System.out.println("Add node failure before");
    }

    ConnectionGene connection = getRandomConnection(genome);

    if (connection == null) {
      return;
    }

    connection.setExpressed(false);

    Integer source = connection.getSourceNode();
    Integer target = connection.getTargetNode();

    Integer newNode = genome.getNextNodeId();

    int innovationNumber = innovationGenerator.getNextInnovationNumber(source, newNode);
    genome.addConnection(new ConnectionGene(source, newNode, innovationNumber, true, 1.0));

    innovationNumber = innovationGenerator.getNextInnovationNumber(newNode, target);
    genome.addConnection(new ConnectionGene(newNode, target, innovationNumber, true, connection.getWeight()));

    if (genome.hasCycle() || genome.hasDuplicateConnections()) {
      System.out.println("Nodes: " + genome.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + genome.getConnections().values().stream()
          .map(n -> String.format("[%d, %d]", n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      System.out.println("Add node failure");
    }
  }

  public void connectionWeightMutate(Genome genome, Range<Double> weightRange) {
    ConnectionGene c = getRandomConnection(genome);

    if (c == null) {
      return;
    }

    c.setWeight(weightRange.lowerEndpoint() + (weightRange.upperEndpoint() - weightRange.lowerEndpoint()) * rng.nextDouble());
  }

  public void connectionWeightStepwiseMutable(Genome input, double step) {

    // Randomly select connection
    ConnectionGene c = getRandomConnection(input);

    if (c == null) {
      return;
    }

    c.setWeight(c.getWeight() + (rng.nextBoolean() ? -step : step));
  }

  private ConnectionGene getRandomConnection(Genome genome) {
    List<ConnectionGene> connections = genome.getConnections().values()
        .stream()
        .collect(Collectors.toList());

    if (connections.isEmpty()) {
      return null;
    }

    return connections.get(rng.nextInt(connections.size()));
  }

  private NodeGene getRandomNode(Genome genome) {
    List<NodeGene> nodes = genome.getNodes();

    if (nodes.isEmpty()) {
      return null;
    }

    return nodes.get(rng.nextInt(nodes.size()));
  }

  private NodeGene getRandomNode(Genome genome, Predicate<NodeGene> predicate) {
    List<NodeGene> nodes = genome.getNodes()
        .stream()
        .filter(predicate)
        .collect(Collectors.toList());

    if (nodes.isEmpty()) {
      return null;
    }

    return nodes.get(rng.nextInt(nodes.size()));
  }

  private boolean hasPath(Genome genome, NodeGene source, NodeGene target) {
    LinkedList<Integer> nodesQueue = new LinkedList<>();

    nodesQueue.add(source.getId());

    while (!nodesQueue.isEmpty()) {
      Integer current = nodesQueue.poll();
      if (current == target.getId()) {
        return true;
      }
      genome.getConnections().values()
          .stream()
          .filter(c -> c.getSourceNode() == current)
          .map(ConnectionGene::getTargetNode)
          .filter(n -> !nodesQueue.contains(n))
          .forEach(nodesQueue::add);
    }

    return false;
  }
}
