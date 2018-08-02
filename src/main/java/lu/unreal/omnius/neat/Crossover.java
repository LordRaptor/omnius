package lu.unreal.omnius.neat;

import java.util.Random;

import lu.unreal.omnius.neat.genome.ConnectionGene;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.genome.NodeGene;

public class Crossover {

  private static final double EPSILON = 0.000001;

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
    Genome child = new Genome();

    parent1.getNodes().values()
        .stream()
        .map(NodeGene::copy)
        .forEach(child::addNode);

    int parent1MaxInnovationNumber = parent1.getConnections()
        .keySet()
        .stream()
        .mapToInt(Integer::intValue)
        .max().orElse(0);

    int parent2MaxInnovationNumber = parent2.getConnections()
        .keySet()
        .stream()
        .mapToInt(Integer::intValue)
        .max().orElse(0);

    int innovationMax;
    boolean equalFitness;
    if (Math.abs(parent1.getAdjustedFitness() - parent2.getAdjustedFitness()) < EPSILON) {
      innovationMax = Math.max(parent1MaxInnovationNumber, parent2MaxInnovationNumber);
      equalFitness = true;
    } else {
      innovationMax = parent1MaxInnovationNumber;
      equalFitness = false;
    }

    for (int i = 0; i <= innovationMax; i++) {
      Integer k = i;
      if (parent1.getConnections().containsKey(k) && parent2.getConnections().containsKey(k)) {
        // Matching genes
        ConnectionGene parent1Node = parent1.getConnections().get(k);
        ConnectionGene parent2Node = parent2.getConnections().get(k);

        ConnectionGene childConnection = rng.nextBoolean() ? parent1Node.copy() : parent2Node.copy();
        if (!parent1Node.isExpressed() || !parent2Node.isExpressed()) {
          childConnection.setExpressed(rng.nextDouble() < disableChance);
        }

        child.addConnection(childConnection);
      } else if (equalFitness) {
        if (parent1.getConnections().containsKey(k)) {
          child.addConnection(parent1.getConnections().get(k).copy());
        } else {
          child.addConnection(parent2.getConnections().get(k).copy());
        }
      } else if (parent1.getConnections().containsKey(k)) {
        child.addConnection(parent1.getConnections().get(k).copy());
      }
    }

    return child;
  }
}
