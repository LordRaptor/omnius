package lu.unreal.omnius.neat.species;

import com.google.common.base.Preconditions;

import lu.unreal.omnius.neat.genome.Genome;

public class Species {

  private final Integer id;
  private final String name;
  private final int birthdate;

  private Genome representative;
  private Genome bestMember;

  private int lastUpdate;

  private double fitness;

  private int offspringCount;

  public Species(Integer id, String name, Genome representative, int date) {
    this.id = id;
    this.name = name;
    this.representative = representative;
    this.bestMember = representative;
    this.birthdate = date;
    this.lastUpdate = date;
  }

  public Species(Integer id, Genome representative, int date) {
    this.id = id;
    this.name = String.format("Species %d-%d", id, date);
    this.representative = representative;
    this.bestMember = representative;
    this.birthdate = date;
    this.lastUpdate = date;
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

  public int getLastUpdate() {
    return lastUpdate;
  }

  public Genome getRepresentative() {
    return representative;
  }

  public Species setRepresentative(Genome representative) {
    Preconditions.checkArgument(representative != null, "Argument 'representative' can not be null");
    this.representative = representative;
    return this;
  }

  public Genome getBestMember() {
    return bestMember;
  }

  public boolean updateBestMember(Genome candidate) {
    Preconditions.checkArgument(candidate != null, "Argument 'candidate' can not be null");
    if (candidate.getAdjustedFitness() > this.bestMember.getAdjustedFitness()) {
      this.bestMember = candidate;
      return true;
    }
    return false;

  }

  public double getFitness() {
    return fitness;
  }

  public Species setFitness(double fitness, int date) {
    if (this.fitness < fitness) {
      this.lastUpdate = date;
    }
    this.fitness = fitness;
    return this;
  }

  public Species addFitness(double f) {
    this.fitness += f;
    return this;
  }

  public boolean isMember(Genome candidate, double c1, double c2, double c3, double compatibilityThreshold) {
    return representative.compatibilityDistance(candidate, c1, c2, c3) < compatibilityThreshold;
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
    builder.append(", lastUpdate=");
    builder.append(lastUpdate);
    builder.append(", fitness=");
    builder.append(fitness);
    builder.append("]");
    return builder.toString();
  }

  public int getOffspringCount() {
    return offspringCount;
  }

  public void setOffspringCount(int offspringCount) {
    this.offspringCount = offspringCount;
  }

}
