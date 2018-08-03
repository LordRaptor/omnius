package lu.unreal.omnius.neat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Random;
import java.util.logging.Logger;
import java.util.stream.Collectors;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.HashMultiset;
import com.google.common.collect.LinkedListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multiset;
import com.google.common.collect.Ordering;

import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.population.InnovationGenerator;
import lu.unreal.omnius.neat.population.Population;
import lu.unreal.omnius.neat.population.Species;

public class NEATRunner {

  private static final Logger log = Logger.getLogger(NEATRunner.class.getName());

  private final Configuration configuration;

  private final InnovationGenerator innovationGenerator;
  private final Mutations mutations;
  private final Crossover crossover;
  private final Random rng;

  private static final Ordering<Genome> FITNESS_ORDERING = Ordering.natural().reverse()
      .onResultOf(Genome::getFitness);

  private static final Ordering<Genome> SELECTED_FITNESS_ORDERING = Ordering.natural().reverse()
      .onResultOf(Genome::getSelectionFitness);

  public NEATRunner(Configuration configuration) {
    this.configuration = configuration;
    this.innovationGenerator = new InnovationGenerator();
    this.mutations = new Mutations(configuration.getRng(), innovationGenerator);
    this.crossover = new Crossover(configuration.getConnectionDisableChance());
    this.rng = configuration.getRng();
  }

  public Population createInitalPopulation(int inputCount, int biasCount, int outputCount) {
    Genome adam = new Genome(inputCount, biasCount, outputCount);

    Population p = new Population(0);

    for (int i = 0; i < configuration.getPopulationSize(); i++) {
      Genome genome = adam.copy();
      mutations.addConnectionMutate(genome, configuration.getWeightRange());
      p.getGenomes().add(genome);
    }

    return p;
  }

  /**
   * All genomes must have their fitness set
   *
   * @param previousPopulation
   * @return next population
   * @throws NEATException
   */
  public Population nextGeneration(Population previousPopulation)
      throws NEATException {

    int date = previousPopulation.getDate() + 1;
    innovationGenerator.reset();

    // Sort genomes
    Collections.sort(previousPopulation.getGenomes(), FITNESS_ORDERING);

    LinkedListMultimap<Integer, Genome> speciesToGenomeMap = LinkedListMultimap.create();

    // Specification
    Map<Integer, Species> speciesMap = specification(previousPopulation, speciesToGenomeMap);

    // Adjusted fitness
    adjustFitnesses(previousPopulation, date, speciesMap, speciesToGenomeMap);

    // Kill stagnant or underperforming species
    genocide(date, speciesMap, speciesToGenomeMap);

    Population childPopulation = birthNewPopulation(date, speciesToGenomeMap, speciesMap);

    return childPopulation;
  }

  public Map<Integer, Species> specification(Population population,
      LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {

    Map<Integer, Species> species = new HashMap<>(population.getSpecies());

    for (Genome g : population.getGenomes()) {
      Optional<Species> maybeSpecies = species.values().stream()
          .filter(s -> s.isMember(g, configuration.getC1(), configuration.getC2(), configuration.getC3(), configuration.getSpeciesCompatibilityThreshold()))
          .findFirst();

      if (maybeSpecies.isPresent()) {
        // Existing species
        g.setSpecies(maybeSpecies.get().getId());
      } else {
        // New species
        Species newSpecies = birthSpecies(population.getDate(), innovationGenerator.getNextSpeciesNumber(), g);
        species.put(newSpecies.getId(), newSpecies);
        g.setSpecies(newSpecies.getId());

      }
      speciesToGenomeMap.put(g.getSpecies(), g);
    }

    Iterator<Entry<Integer, Species>> iterator = species.entrySet().iterator();
    while (iterator.hasNext()) {
      Entry<Integer, Species> entry = iterator.next();
      if (!speciesToGenomeMap.containsKey(entry.getKey())) {
        log.fine(String.format("Species '%s' went extinct", entry.getValue()));
        iterator.remove();
      } else {
        // Update representatives and best member
        Species s = entry.getValue();
        List<Genome> genomes = speciesToGenomeMap.get(s.getId());
        Collections.sort(genomes, FITNESS_ORDERING);
        s.setRepresentative(genomes.get(0));
        s.updateBestMember(genomes.get(0), population.getDate());
      }

    }

    population.setSpecies(species);

    return species;
  }

  private Species birthSpecies(int date, int speciesId, Genome g) {
    Species newSpecies = new Species(speciesId, "Species " + date + "-" + speciesId, g, date);
    log.fine("Birthed new species :" + newSpecies);
    return newSpecies;
  }

  private void adjustFitnesses(Population previousPopulation, int date, Map<Integer, Species> species, LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {
    // Reset species fitness
    species.values()
        .forEach(c -> c.setFitness(0));

    for (Genome g : previousPopulation.getGenomes()) {
      g.setAdjustedFitness(g.getFitness() / (speciesToGenomeMap.get(g.getSpecies()).size()));
      species.get(g.getSpecies()).addFitness(g.getAdjustedFitness());
    }
  }

  private void genocide(int date, Map<Integer, Species> speciesMap, LinkedListMultimap<Integer, Genome> speciesToGenomeMap) throws NEATException {

    if (speciesMap.size() <= 3) {
      return;
    }

    double averageSpeciesFitness = speciesMap.values()
        .stream()
        .mapToDouble(Species::getFitness)
        .average().orElse(0);

    double fitnessThreshhold = averageSpeciesFitness * 0.8;

    Iterator<Entry<Integer, Species>> speciesIt = speciesMap.entrySet().iterator();
    while (speciesIt.hasNext()) {
      Species sp = speciesIt.next().getValue();
      if (configuration.getStagnantSpeciesThreshold() > 0 && date - sp.getLastUpdate() > configuration.getStagnantSpeciesThreshold()) {
        log.fine(String.format("Annihilated stagnating species '%s'", sp));
        speciesIt.remove();
        speciesToGenomeMap.removeAll(sp.getId());
      } else if (sp.getFitness() < fitnessThreshhold) {
        log.fine(String.format("Annihilated underperforming species '%s'", sp));
        speciesIt.remove();
        speciesToGenomeMap.removeAll(sp.getId());
      }
    }

    if (speciesMap.isEmpty()) {
      throw new NEATException("All species were killed");
    }
  }

  private Population birthNewPopulation(int date, LinkedListMultimap<Integer, Genome> speciesToGenomeMap, Map<Integer, Species> speciesMap)
      throws NEATException {
    Multiset<Species> offspringCounts = assignOffspringCounts(speciesMap.values());

    Population childPopulation = new Population(date);
    childPopulation.setSpecies(speciesMap);

    prepareFitnessProportionateSelection(speciesMap.values(), speciesToGenomeMap);

    for (Multiset.Entry<Species> e : offspringCounts.entrySet()) {
      createOffspring(childPopulation, e.getElement(), e.getCount(), speciesToGenomeMap);
    }

    return childPopulation;
  }

  private Multiset<Species> assignOffspringCounts(Collection<Species> species) {
    Multimap<Double, Species> quotients = HashMultimap.create();

    for (int i = 1; i <= configuration.getPopulationSize(); i++) {
      for (Species s : species) {
        double q = s.getFitness() / i;
        quotients.put(q, s);
      }
    }

    Multiset<Species> offspringCounts = HashMultiset.create();

    quotients.entries()
        .stream()
        .sorted((o1, o2) -> -o1.getKey().compareTo(o2.getKey()))
        .limit(configuration.getPopulationSize())
        .forEach(c -> offspringCounts.add(c.getValue()));

    return offspringCounts;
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
        if (g.getSelectionFitness() == 0) {
          break;
        }
      }
    }
  }

  private void createOffspring(Population p, Species species, int offsprings, Multimap<Integer, Genome> speciesToGenomeMap) throws NEATException {
    List<Genome> elites = speciesToGenomeMap.get(species.getId())
        .stream()
        .limit(Math.min(configuration.getElitismNumber(), offsprings))
        .map(Genome::copy)
        .collect(Collectors.toList());
    p.getGenomes().addAll(elites);

    for (int i = 0; i < offsprings - elites.size(); i++) {
      Genome child = birthChild(species, speciesToGenomeMap);
      p.getGenomes().add(child);
    }

  }

  private Genome birthChild(Species species, Multimap<Integer, Genome> speciesToGenomeMap) throws NEATException {
    Genome parent1 = selectParent(speciesToGenomeMap.get(species.getId()));

    Genome parent2;
    if (rng.nextDouble() < configuration.getInterspeciesBreedingChance() || speciesToGenomeMap.get(species.getId()).size() == 1) {
      // Random other species
      List<Integer> speciesIds = new ArrayList<>(speciesToGenomeMap.keySet());

      parent2 = selectParent(speciesToGenomeMap.get(speciesIds.get(rng.nextInt(speciesIds.size()))));
    } else {
      parent2 = selectParent(speciesToGenomeMap.get(species.getId()));
    }

    // Crossover
    Genome child;
    if (parent1.getAdjustedFitness() >= parent2.getAdjustedFitness()) {
      child = crossover.crossover(parent1, parent2);
    } else {
      child = crossover.crossover(parent2, parent1);
    }

    // Mutate
    if (rng.nextDouble() < configuration.getMutationChance()) {
      mutate(child);
    }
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
    if (rng.nextDouble() < configuration.getStructuralMutationChance()) {
      if (rng.nextDouble() < configuration.getAddNodeMutationChance()) {
        mutations.addNodeMutate(genome);
      } else {
        mutations.addConnectionMutate(genome, configuration.getWeightRange());
      }
    } else {
      if (rng.nextDouble() < configuration.getWeightStepMutationChance()) {
        mutations.connectionWeightStepwiseMutable(genome, configuration.getWeightStep());
      } else {
        mutations.connectionWeightMutate(genome, configuration.getWeightRange());
      }
    }

  }

  public static class NEATException extends Exception {

    public NEATException(String message, Throwable cause) {
      super(message, cause);
    }

    public NEATException(String message) {
      super(message);
    }

  }

}
