package lu.unreal.omnius.neat;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;

public class Crossover {

  private static final double EPSILON = 0.0000000001;

  private final Random rng;
  private final double disableChance;

  public Crossover(Random rng, double disableChance) {
    this.rng = rng;
    this.disableChance = disableChance;
  }

  public Crossover(double disableChance) {
    this(new Random(), disableChance);
  }

  /**
   * Assumes parent1.fitness >= parent2.fitness
   *
   * @param parent1
   * @param parent2
   * @return child
   */
  public Genome crossover(Genome parent1, Genome parent2) {
    Genome child = new Genome(parent1.getInputNodesCount(), parent1.getBiasNodesCount(), parent1.getOutputNodesCount());

    Set<Integer> innovationP1 = parent1.getConnections().keySet();
    Set<Integer> innovationP2 = parent2.getConnections().keySet();

    Set<Integer> allInnovations = new HashSet<Integer>(innovationP1);
    allInnovations.addAll(innovationP2);

    boolean equalFitness = false;// Math.abs(parent1.getAdjustedFitness() -
                                 // parent2.getAdjustedFitness()) < EPSILON;

    for (Integer key : allInnovations) {
      ConnectionGene trait;

      if (parent1.getConnections().containsKey(key) && parent2.getConnections().containsKey(key)) {
        // Matching genes
        ConnectionGene parent1Node = parent1.getConnections().get(key);
        ConnectionGene parent2Node = parent2.getConnections().get(key);

        trait = rng.nextBoolean() ? parent1Node.copy() : parent2Node.copy();
        if (parent1Node.isExpressed() != parent2Node.isExpressed()) {
          trait.setExpressed(rng.nextDouble() > disableChance);
        }

      } else if (equalFitness) {
        if (parent1.getConnections().containsKey(key)) {
          trait = parent1.getConnections().get(key);
        } else {
          trait = parent2.getConnections().get(key);
        }
      } else {
        trait = parent1.getConnections().get(key);
      }
      if (trait != null) {
        child.addConnection(trait);
      }
    }

    if (child.hasCycle() || child.hasDuplicateConnections()) {
      System.out.println("Equal fitness = " + equalFitness);
      System.out.println("Nodes: " + parent1.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + parent1.getConnections().values().stream()
          .sorted()
          .map(n -> String.format("%d - [%d, %d]", n.getInnovationNumber(), n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));

      System.out.println("Nodes: " + parent2.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + parent2.getConnections().values().stream()
          .sorted()
          .map(n -> String.format("%d - [%d, %d]", n.getInnovationNumber(), n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));

      System.out.println("Nodes: " + child.getNodes().stream()
          .map(n -> String.format("%d:%s", n.getId(), n.getType()))
          .collect(Collectors.joining(", ")));
      System.out.println("Connections: " + child.getConnections().values().stream()
          .sorted()
          .map(n -> String.format("%d - [%d, %d]", n.getInnovationNumber(), n.getSourceNode(), n.getTargetNode()))
          .collect(Collectors.joining(", ")));
      if (child.hasDuplicateConnections()) {
        System.err.println("Retarded child");
      } else {
        System.err.println("Braindead child");
      }
      System.exit(1);
    }

    return child;
  }
}
