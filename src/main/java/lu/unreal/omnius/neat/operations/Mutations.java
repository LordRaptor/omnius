package lu.unreal.omnius.neat.operations;

import java.util.LinkedList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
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

  public void addConnection(Genome genome, Range<Double> weightRange) {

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
  }

  public void addNode(Genome genome) {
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

  }

  public void mutateConnections(Genome genome, double perturbationProp, double step, Range<Double> weightRange) {
    for (ConnectionGene c : genome.getConnections().values()) {
      if (!c.isExpressed()) {
        continue;
      }
      if (rng.nextDouble() < perturbationProp) {
        c.setWeight(c.getWeight() + (rng.nextBoolean() ? -step : step));
        if (c.getWeight() < weightRange.lowerEndpoint()) {
          c.setWeight(weightRange.lowerEndpoint());
        } else if (c.getWeight() > weightRange.upperEndpoint()) {
          c.setWeight(weightRange.upperEndpoint());
        }
      } else {
        c.setWeight(weightRange.lowerEndpoint() + (weightRange.upperEndpoint() - weightRange.lowerEndpoint()) * rng.nextDouble());
      }
    }
  }

  private ConnectionGene getRandomConnection(Genome genome) {
    List<ConnectionGene> connections = genome.getConnections().values()
        .stream()
        .filter(ConnectionGene::isExpressed)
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

    TreeSet<Integer> visited = new TreeSet<>();

    while (!nodesQueue.isEmpty()) {
      Integer current = nodesQueue.poll();
      visited.add(current);
      if (current == target.getId()) {
        return true;
      }

      genome.getConnections().values()
          .stream()
          .filter(c -> c.getSourceNode() == current)
          .map(ConnectionGene::getTargetNode)
          .filter(n -> !visited.contains(n))
          .filter(n -> !nodesQueue.contains(n))
          .forEach(nodesQueue::add);
    }

    return false;
  }
}
