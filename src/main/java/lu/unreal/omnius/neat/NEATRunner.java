package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;
import java.util.logging.Logger;

import com.google.common.collect.LinkedListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Ordering;

import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.operations.Crossover;
import lu.unreal.omnius.neat.operations.Mutations;
import lu.unreal.omnius.neat.population.InnovationGenerator;
import lu.unreal.omnius.neat.population.Population;
import lu.unreal.omnius.neat.species.Speciation;
import lu.unreal.omnius.neat.species.Species;

public class NEATRunner {

  private static final Logger log = Logger.getLogger(NEATRunner.class.getName());

  private final Configuration configuration;

  private final InnovationGenerator innovationGenerator;
  private final Mutations mutations;
  private final Crossover crossover;
  private final Speciation speciation;
  private final Random rng;

  private static final Ordering<Genome> SELECTED_FITNESS_ORDERING = Ordering.natural().reverse()
      .onResultOf(Genome::getSelectionFitness);

  public NEATRunner(Configuration configuration) {
    this.configuration = configuration;
    this.innovationGenerator = new InnovationGenerator();
    this.mutations = new Mutations(configuration.getRng(), innovationGenerator);
    this.crossover = new Crossover(configuration.getInheritDisabledConnectionProbability());
    this.speciation = new Speciation(configuration, innovationGenerator);
    this.rng = configuration.getRng();
  }

  public Population run(Environment environment, Reporter reporter, Predicate<Population> stopCondition) throws NEATException {
    Population population = createInitalPopulation(configuration.getInputNodes(), configuration.getBiasNodes(), configuration.getOutputNodes());
    environment.evalulateFitness(population);

    do {
      // Sort genomes
      Collections.sort(population.getGenomes());

      LinkedListMultimap<Integer, Genome> speciesToGenomeMap = LinkedListMultimap.create();

      // Specification
      Map<Integer, Species> speciesMap = speciation.speciate(population, speciesToGenomeMap);

      reporter.report(population);

      // New population
      innovationGenerator.reset();
      population = birthNewPopulation(population.getDate() + 1, speciesToGenomeMap, speciesMap);
      environment.evalulateFitness(population);

    } while (!stopCondition.test(population));
    {

    }

    return population;
  }

  private Population createInitalPopulation(int inputCount, int biasCount, int outputCount) {
    Genome adam = new Genome(inputCount, biasCount, outputCount, 0);

    Population p = new Population(0);

    for (int i = 0; i < configuration.getPopulationSize(); i++) {
      Genome genome = adam.copy(0);
      mutations.addConnection(genome, configuration.getWeightRange());
      p.getGenomes().add(genome);
    }

    return p;
  }

  private Population birthNewPopulation(int date, LinkedListMultimap<Integer, Genome> speciesToGenomeMap, Map<Integer, Species> speciesMap)
      throws NEATException {

    Population childPopulation = new Population(date);
    childPopulation.setSpecies(speciesMap);

    prepareFitnessProportionateSelection(speciesMap.values(), speciesToGenomeMap);

    for (Species s : speciesMap.values()) {
      createOffspring(childPopulation, s, speciesToGenomeMap);
    }

    return childPopulation;
  }

  private void prepareFitnessProportionateSelection(Collection<Species> species, LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {
    for (Species s : species) {
      // Normalize fitness
      speciesToGenomeMap.get(s.getId())
          .forEach(g -> g.setSelectionFitness(g.getAdjustedFitness() / s.getFitness()));

      // Sort
      Collections.sort(speciesToGenomeMap.get(s.getId()), SELECTED_FITNESS_ORDERING);

      // Accumulate fitness
      double accumulatedFitness = 0;
      for (Genome g : speciesToGenomeMap.get(s.getId())) {
        accumulatedFitness += g.getSelectionFitness();
        g.setSelectionFitness(accumulatedFitness);
      }
    }
  }

  private void createOffspring(Population p, Species species, Multimap<Integer, Genome> speciesToGenomeMap) throws NEATException {
    int offsprings = species.getOffspringCount();
    if (speciesToGenomeMap.get(species.getId()).size() > configuration.getElitismThreshold()) {
      speciesToGenomeMap.get(species.getId())
          .stream()
          .sorted()
          .limit(1)
          .map(g -> g.copy(g.getBirthDate()))
          .forEach(g -> p.getGenomes().add(g));
      offsprings--;
    }

    for (int i = 0; i < offsprings; i++) {
      Genome child;
      if (rng.nextDouble() < configuration.getCrossoverProbability()) {
        child = crossover(species, speciesToGenomeMap, p.getDate());
      } else {
        child = birthMutatedOffspring(species, speciesToGenomeMap, p.getDate());
      }

      p.getGenomes().add(child);

    }

  }

  private Genome crossover(Species species, Multimap<Integer, Genome> speciesToGenomeMap, int date) throws NEATException {
    Genome parent1 = selectParent(speciesToGenomeMap.get(species.getId()));

    Genome parent2;
    if (rng.nextDouble() < configuration.getInterspeciesBreedingProbability() || speciesToGenomeMap.get(species.getId()).size() == 1) {
      // Random other species
      List<Integer> speciesIds = new ArrayList<>(speciesToGenomeMap.keySet());

      parent2 = selectParent(speciesToGenomeMap.get(speciesIds.get(rng.nextInt(speciesIds.size()))));
    } else {
      parent2 = selectParent(speciesToGenomeMap.get(species.getId()));
    }

    // Crossover
    Genome child;
    if (parent1.getAdjustedFitness() >= parent2.getAdjustedFitness()) {
      child = crossover.crossover(parent1, parent2, date);
    } else {
      child = crossover.crossover(parent2, parent1, date);
    }

    // Mutate
    if (rng.nextDouble() < configuration.getMutationProbability()) {
      mutate(child);
    }
    return child;
  }

  private Genome birthMutatedOffspring(Species species, Multimap<Integer, Genome> speciesToGenomeMap, int date) throws NEATException {
    Genome child = selectParent(speciesToGenomeMap.get(species.getId())).copy(date);

    mutate(child);

    return child;
  }

  private Genome selectParent(Collection<Genome> genomes) throws NEATException {
    double threshold = rng.nextDouble();
    for (Genome g : genomes) {
      if (threshold < g.getSelectionFitness()) {
        return g;
      }
    }

    throw new NEATException("No genome found for fitness " + threshold);
  }

  private void mutate(Genome genome) {
    if (rng.nextDouble() < configuration.getAddNodePropability()) {
      mutations.addNode(genome);
    }
    if (rng.nextDouble() < configuration.getAddConnectionPropability()) {
      mutations.addConnection(genome, configuration.getWeightRange());
    }
    if (rng.nextDouble() < configuration.getMutateConnectionsProbability()) {
      mutations.mutateConnections(genome, configuration.getPerturbateWeightPropability(),
          configuration.getWeightStep(),
          configuration.getWeightRange());
    }

  }

  public static class NEATException extends Exception {

    private static final long serialVersionUID = -7126540915774328348L;

    public NEATException(String message, Throwable cause) {
      super(message, cause);
    }

    public NEATException(String message) {
      super(message);
    }

  }

}
