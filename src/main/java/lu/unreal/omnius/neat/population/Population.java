package lu.unreal.omnius.neat.population;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.species.Species;

public class Population {

  private List<Genome> genomes = new LinkedList<>();
  private Map<Integer, Species> species = new HashMap<>();
  private int date;

  public Population(int date) {
    this.date = date;
  }

  public List<Genome> getGenomes() {
    return genomes;
  }

  public Map<Integer, Species> getSpecies() {
    return species;
  }

  public Optional<Species> getSpecies(int id) {
    return Optional.ofNullable(species.get(id));
  }

  public Population addSpecies(Species s) {
    this.species.put(s.getId(), s);
    return this;
  }

  public Population setSpecies(Collection<Species> s) {
    this.species.clear();
    s.forEach(this::addSpecies);
    return this;
  }

  public Population setSpecies(Map<Integer, Species> s) {
    this.species.clear();
    this.species.putAll(s);
    return this;
  }

  public int getDate() {
    return date;
  }

  public double getFitness() {
    return genomes.stream()
        .mapToDouble(Genome::getFitness)
        .sum();
  }

  public double getMaxFitness() {
    return genomes.stream()
        .mapToDouble(Genome::getFitness)
        .max().orElse(0);
  }

  public Optional<Genome> getChampion() {
    return genomes.stream()
        .sorted()
        .findFirst();
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Population [species=");
    builder.append(species);
    builder.append(", date=");
    builder.append(date);
    builder.append(", fitness=");
    builder.append(getFitness());
    builder.append("]");
    return builder.toString();
  }

}
