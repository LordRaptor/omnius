package lu.unreal.omnius.neat.species;

import com.google.common.base.Preconditions;

import lu.unreal.omnius.neat.genome.Genome;

public class Species {

  private final Integer id;
  private final String name;
  private final int birthdate;

  private Genome representative;

  private int staleness;

  private double fitness;

  private int offspringCount;

  public Species(Integer id, String name, Genome representative, int date) {
    this.id = id;
    this.name = name;
    this.representative = representative;
    this.birthdate = date;
  }

  public Species(Integer id, Genome representative, int date) {
    this.id = id;
    this.name = String.format("Species %d-%d", id, date);
    this.representative = representative;
    this.birthdate = date;
  }

  public Integer getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public int getBirthdate() {
    return birthdate;
  }

  public Genome getRepresentative() {
    return representative;
  }

  public Species setRepresentative(Genome representative) {
    Preconditions.checkArgument(representative != null, "Argument 'representative' can not be null");
    this.representative = representative;
    return this;
  }

  public double getFitness() {
    return fitness;
  }

  public Species setFitness(double fitness) {
    if (this.fitness < fitness) {
      this.staleness = 0;
    }
    this.fitness = fitness;
    return this;
  }

  public int getOffspringCount() {
    return offspringCount;
  }

  public Species setOffspringCount(int offspringCount) {
    this.offspringCount = offspringCount;
    return this;
  }

  public int getStaleness() {
    return staleness;
  }

  public Species setStaleness(int staleness) {
    this.staleness = staleness;
    return this;
  }

  public Species increaseStaleness() {
    staleness++;
    return this;
  }

  @Override
  public int hashCode() {
    final int prime = 31;
    int result = 1;
    result = prime * result + id;
    result = prime * result + ((name == null) ? 0 : name.hashCode());
    return result;
  }

  @Override
  public boolean equals(Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj == null) {
      return false;
    }
    if (getClass() != obj.getClass()) {
      return false;
    }
    Species other = (Species) obj;
    if (id != other.id) {
      return false;
    }
    if (name == null) {
      if (other.name != null) {
        return false;
      }
    } else if (!name.equals(other.name)) {
      return false;
    }
    return true;
  }

  @Override
  public String toString() {
    StringBuilder builder = new StringBuilder();
    builder.append("Species [id=");
    builder.append(id);
    builder.append(", name=");
    builder.append(name);
    builder.append(", birthdate=");
    builder.append(birthdate);
    builder.append(", staleness=");
    builder.append(staleness);
    builder.append(", fitness=");
    builder.append(fitness);
    builder.append("]");
    return builder.toString();
  }

}
