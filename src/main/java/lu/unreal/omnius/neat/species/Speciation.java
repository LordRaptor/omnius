package lu.unreal.omnius.neat.species;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;

import com.google.common.collect.LinkedListMultimap;

import lu.unreal.omnius.neat.Configuration;
import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.population.InnovationGenerator;
import lu.unreal.omnius.neat.population.Population;

public class Speciation {

  private final Configuration configuration;
  private final InnovationGenerator innovationGenerator;

  public Speciation(Configuration configuration, InnovationGenerator innovationGenerator) {
    this.configuration = configuration;
    this.innovationGenerator = innovationGenerator;
  }

  public Map<Integer, Species> speciate(Population population,
      LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {
    Map<Integer, Species> speciesMap = speciateInternal(population, speciesToGenomeMap);
    adjustFitnesses(population, speciesMap, speciesToGenomeMap);
    return speciesMap;
  }

  private Map<Integer, Species> speciateInternal(Population population,
      LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {

    Map<Integer, Species> species = new HashMap<>(population.getSpecies());

    for (Genome g : population.getGenomes()) {
      Optional<Species> maybeSpecies = species.values().stream()
          .filter(s -> s.isMember(g, configuration.getExcessGenesFactor(), configuration.getDisjointGenesFactor(), configuration.getWeightDifferencesFactor(),
              configuration.getSpeciesCompatibilityThreshold()))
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
        iterator.remove();
      } else {
        // Update representatives and best member
        Species s = entry.getValue();
        List<Genome> genomes = speciesToGenomeMap.get(s.getId());
        Collections.sort(genomes);
        s.setRepresentative(genomes.get(0));
        s.updateBestMember(genomes.get(0));
      }

    }

    population.setSpecies(species);

    return species;

  }

  private void adjustFitnesses(Population population, Map<Integer, Species> species, LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {
    // Reset species fitness

    Map<Integer, MutableDouble> speciesFitnesses = new HashMap<>();
    for (Genome g : population.getGenomes()) {
      g.setAdjustedFitness(g.getFitness() / (speciesToGenomeMap.get(g.getSpecies()).size()));

      speciesFitnesses.computeIfAbsent(g.getSpecies(), i -> new MutableDouble()).value += g.getAdjustedFitness();
    }

    for (Map.Entry<Integer, Species> e : species.entrySet()) {
      e.getValue().setFitness(speciesFitnesses.computeIfAbsent(e.getKey(), i -> new MutableDouble()).value, population.getDate());
    }
  }

  private Species birthSpecies(int date, int speciesId, Genome g) {
    Species newSpecies = new Species(speciesId, g, date);
    return newSpecies;
  }

  private class MutableDouble {
    double value;
  }
}
