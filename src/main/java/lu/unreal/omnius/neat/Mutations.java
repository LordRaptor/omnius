package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.google.common.collect.Range;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.genome.InnovationGenerator;
import lu.unreal.omnius.neat.genome.NodeGene;
import lu.unreal.omnius.neat.genome.NodeGene.NodeType;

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

    // Select random nodes
    NodeGene node1 = getRandomNode(genome);
    NodeGene node2 = getRandomNode(genome);

    if (genome.isConnected(node1, node2)) {
      return;
    }

    int sourceNode;
    int targetNode;

    if (node1.canConnectOutput() && node2.canConnectInput()) {
      sourceNode = node1.getId();
      targetNode = node2.getId();
    } else if (node1.canConnectInput() && node2.canConnectOutput()) {
      sourceNode = node2.getId();
      targetNode = node1.getId();
    } else {
      return;
    }

    double weight = weightRange.lowerEndpoint() + (weightRange.upperEndpoint() - weightRange.lowerEndpoint()) * rng.nextDouble();
    int innovationNumber = innovationGenerator.getNextInnovationNumber(sourceNode, targetNode);
    genome.addConnection(new ConnectionGene(sourceNode, targetNode, innovationNumber, true, weight));
  }

  public void addNodeMutate(Genome genome) {
    ConnectionGene connection = getRandomConnection(genome);
    connection.setExpressed(false);

    NodeGene source = genome.getNodes().get(connection.getSourceNode());
    NodeGene target = genome.getNodes().get(connection.getTargetNode());

    int newNodeId = genome.getNodes().keySet()
        .stream()
        .mapToInt(Integer::intValue)
        .max()
        .orElse(0) + 1;
    NodeGene newNode = new NodeGene(newNodeId, NodeType.HIDDEN);
    genome.addNode(newNode);

    int innovationNumber = innovationGenerator.getNextInnovationNumber(source.getId(), newNodeId);
    genome.addConnection(new ConnectionGene(source.getId(), newNodeId, innovationNumber, true, 1.0));

    innovationNumber = innovationGenerator.getNextInnovationNumber(newNodeId, target.getId());
    genome.addConnection(new ConnectionGene(newNodeId, target.getId(), innovationNumber, true, connection.getWeight()));
  }

  public void connectionWeightMutate(Genome genome, Range<Double> weightRange) {
    ConnectionGene c = getRandomConnection(genome);

    c.setWeight(weightRange.lowerEndpoint() + (weightRange.upperEndpoint() - weightRange.lowerEndpoint()) * rng.nextDouble());
  }

  public void connectionWeightStepwiseMutable(Genome input, double step) {

    // Randomly select connection
    ConnectionGene c = getRandomConnection(input);

    c.setWeight(c.getWeight() + (rng.nextBoolean() ? -step : step));
  }

  private ConnectionGene getRandomConnection(Genome genome) {
    List<ConnectionGene> connections = new ArrayList<>(genome.getConnections().values());

    return connections.get(rng.nextInt(connections.size()));
  }

  private NodeGene getRandomNode(Genome genome) {
    ArrayList<NodeGene> nodes = new ArrayList<>(genome.getNodes().values());

    return nodes.get(rng.nextInt(nodes.size()));
  }
}
