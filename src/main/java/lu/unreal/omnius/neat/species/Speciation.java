package lu.unreal.omnius.neat.species;

import java.util.Collection;
import java.util.Collections;
import java.util.DoubleSummaryStatistics;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.HashMultiset;
import com.google.common.collect.LinkedListMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multiset;

import lu.unreal.omnius.neat.Configuration;
import lu.unreal.omnius.neat.genome.ConnectionGene;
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

    genocide(population.getDate(), speciesMap, speciesToGenomeMap);

    assignOffspringCounts(speciesMap.values());

    return speciesMap;
  }

  private Map<Integer, Species> speciateInternal(Population population,
      LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {

    Map<Integer, Species> species = new HashMap<>(population.getSpecies());

    for (Genome g : population.getGenomes()) {
      Optional<Species> maybeSpecies = species.values().stream()
          .filter(s -> compatibilityDistance(s.getRepresentative(), g) <= configuration.getSpeciesCompatibilityThreshold())
          .findFirst();

      if (maybeSpecies.isPresent()) {
        // Existing species
        g.setSpecies(maybeSpecies.get().getId());
      } else {
        // New species
        Species newSpecies = createSpecies(population.getDate(), innovationGenerator.getNextSpeciesNumber(), g);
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

  private void genocide(int date, Map<Integer, Species> speciesMap, LinkedListMultimap<Integer, Genome> speciesToGenomeMap) {

    if (speciesMap.size() <= 3) {
      return;
    }

    DoubleSummaryStatistics fitnessStats = speciesMap.values()
        .stream()
        .mapToDouble(Species::getFitness)
        .summaryStatistics();

    // TODO: Figure out the correct way to identify stagnant species
    double lowerFitnessThreshold = fitnessStats.getAverage() * 0.5;
    double upperFitnessThreshold = fitnessStats.getMax() * 0.9;

    Iterator<Entry<Integer, Species>> speciesIt = speciesMap.entrySet().iterator();
    while (speciesIt.hasNext()) {
      Species sp = speciesIt.next().getValue();

      if (sp.getFitness() >= upperFitnessThreshold) {
        continue;
      } else if (sp.getFitness() < lowerFitnessThreshold) {
        speciesIt.remove();
        speciesToGenomeMap.removeAll(sp.getId());
      } else if (configuration.getStagnantSpeciesThreshold() > 0 && date - sp.getLastUpdate() > configuration.getStagnantSpeciesThreshold()) {
        speciesIt.remove();
        speciesToGenomeMap.removeAll(sp.getId());
      }
    }
  }

  private void assignOffspringCounts(Collection<Species> species) {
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

    offspringCounts.entrySet()
        .stream()
        .forEach(e -> e.getElement().setOffspringCount(e.getCount()));
  }

  private Species createSpecies(int date, int speciesId, Genome g) {
    Species newSpecies = new Species(speciesId, g, date);
    return newSpecies;
  }

  private class MutableDouble {
    double value;
  }

  public double compatibilityDistance(Genome g1, Genome g2) {
    if (g1 == g2) {
      return 0;
    }

    int matching = 0;
    int disjoint = 0;
    int excess = 0;
    float weight = 0;
    int lowMaxInnovation;

    TreeMap<Integer, ConnectionGene> geneMap1 = new TreeMap<>();
    TreeMap<Integer, ConnectionGene> geneMap2 = new TreeMap<>();

    for (ConnectionGene con : g1.getConnections().values()) {
      geneMap1.put(con.getInnovationNumber(), con);
    }

    for (ConnectionGene con : g2.getConnections().values()) {
      geneMap2.put(con.getInnovationNumber(), con);
    }

    if (geneMap1.isEmpty() || geneMap2.isEmpty()) {
      lowMaxInnovation = 0;
    } else {
      lowMaxInnovation = Math.min(geneMap1.lastKey(), geneMap2.lastKey());
    }

    Set<Integer> innovationP1 = geneMap1.keySet();
    Set<Integer> innovationP2 = geneMap2.keySet();

    Set<Integer> allInnovations = new HashSet<Integer>(innovationP1);
    allInnovations.addAll(innovationP2);

    for (Integer key : allInnovations) {

      if (geneMap1.containsKey(key) && geneMap2.containsKey(key)) {
        matching++;
        weight += Math.abs(geneMap1.get(key).getWeight() - geneMap2.get(key).getWeight());
      } else {
        if (key < lowMaxInnovation) {
          disjoint++;
        } else {
          excess++;
        }
      }

    }

    int n = matching + disjoint + excess;

    if (n < 20) {
      n = 1;
    }

    return (configuration.getExcessGenesFactor() * excess / n)
        + (configuration.getDisjointGenesFactor() * disjoint / n)
        + (configuration.getWeightDifferencesFactor() * weight / matching);

  }
}
