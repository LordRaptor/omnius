package lu.unreal.omnius.neat.population;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.google.common.collect.LinkedListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Ordering;

import lu.unreal.omnius.neat.Configuration;
import lu.unreal.omnius.neat.NEATRunner.NEATException;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.operations.Crossover;
import lu.unreal.omnius.neat.operations.Mutation;
import lu.unreal.omnius.neat.species.Species;

public class Reproduction {

  private final Configuration configuration;

  private final Mutation mutation;
  private final Crossover crossover;

  private final Random rng;

  private static final Ordering<Genome> SELECTED_FITNESS_ORDERING = Ordering.natural().reverse()
      .onResultOf(Genome::getSelectionFitness);

  public Reproduction(Configuration configuration, InnovationGenerator innovationGenerator) {
    this.configuration = configuration;
    this.mutation = new Mutation(configuration.getRng(), innovationGenerator);
    this.crossover = new Crossover(configuration.getInheritDisabledConnectionProbability());
    this.rng = configuration.getRng();
  }

  public Population create(int inputCount, int biasCount, int outputCount) {
    Genome adam = new Genome(inputCount, biasCount, outputCount, 0);

    Population p = new Population(0);

    for (int i = 0; i < configuration.getPopulationSize(); i++) {
      Genome genome = adam.copy(0);
      mutation.addConnection(genome, configuration.getWeightRange());
      p.getGenomes().add(genome);
    }

    return p;
  }

  public Population reproduce(int date, LinkedListMultimap<Integer, Genome> speciesToGenomeMap, Map<Integer, Species> speciesMap)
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
        child = sexualReproduction(species, speciesToGenomeMap, p.getDate());
      } else {
        child = asexualReproduction(species, speciesToGenomeMap, p.getDate());
      }

      p.getGenomes().add(child);

    }

  }

  private Genome sexualReproduction(Species species, Multimap<Integer, Genome> speciesToGenomeMap, int date) throws NEATException {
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

  private Genome asexualReproduction(Species species, Multimap<Integer, Genome> speciesToGenomeMap, int date) throws NEATException {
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
      mutation.addNode(genome);
    }
    if (rng.nextDouble() < configuration.getAddConnectionPropability()) {
      mutation.addConnection(genome, configuration.getWeightRange());
    }
    if (rng.nextDouble() < configuration.getMutateConnectionsProbability()) {
      mutation.mutateConnections(genome, configuration.getPerturbateWeightPropability(),
          configuration.getWeightStep(),
          configuration.getWeightRange());
    }

  }
}
