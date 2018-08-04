package lu.unreal.omnius.neat.operations;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.genome.GenomeHelper;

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
  public Genome crossover(Genome parent1, Genome parent2, int date) {
    Genome child = new Genome(parent1.getInputNodesCount(), parent1.getBiasNodesCount(), parent1.getOutputNodesCount(), date);

    Set<Integer> innovationP1 = parent1.getConnections().keySet();
    Set<Integer> innovationP2 = parent2.getConnections().keySet();

    Set<Integer> allInnovations = new HashSet<Integer>(innovationP1);
    allInnovations.addAll(innovationP2);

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

      } else {
        trait = parent1.getConnections().get(key);
      }
      if (trait != null) {
        child.addConnection(trait);

        // Skip trait if it causes a cycle
        if (GenomeHelper.hasCycle(child)) {
          child.removeConnection(trait);
        }
      }
    }

    return child;
  }
}
