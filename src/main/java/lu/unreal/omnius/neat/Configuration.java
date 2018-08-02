package lu.unreal.omnius.neat;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;

import com.google.common.collect.Range;

public class Configuration {

  private int populationSize;
  private int stagnantSpeciesThreshold;
  private int elitismNumber;

  private double connectionDisableChance;

  private double mutationChance;

  private double structuralMutationChance;
  private double addNodeMutationChance;
  private double weightStepMutationChance;

  private double weightStep;
  private Range<Double> weightRange;

  private double interspeciesBreedingChance;

  private double speciesCompatibilityThreshold;
  private double c1;
  private double c2;
  private double c3;

  private Random rng;

  private ExecutorService executorService;

  private Configuration() {

  }

  public int getPopulationSize() {
    return populationSize;
  }

  public int getStagnantSpeciesThreshold() {
    return stagnantSpeciesThreshold;
  }

  public int getElitismNumber() {
    return elitismNumber;
  }

  public double getConnectionDisableChance() {
    return connectionDisableChance;
  }

  public double getMutationChance() {
    return mutationChance;
  }

  public double getAddNodeMutationChance() {
    return addNodeMutationChance;
  }

  public double getStructuralMutationChance() {
    return structuralMutationChance;
  }

  public double getWeightStepMutationChance() {
    return weightStepMutationChance;
  }

  public double getWeightStep() {
    return weightStep;
  }

  public Range<Double> getWeightRange() {
    return weightRange;
  }

  public double getInterspeciesBreedingChance() {
    return interspeciesBreedingChance;
  }

  public double getSpeciesCompatibilityThreshold() {
    return speciesCompatibilityThreshold;
  }

  public double getC1() {
    return c1;
  }

  public double getC2() {
    return c2;
  }

  public double getC3() {
    return c3;
  }

  public Random getRng() {
    return rng;
  }

  public ExecutorService getExecutorService() {
    return executorService;
  }

  @Override
  public String toString() {
    StringBuilder builder2 = new StringBuilder();
    builder2.append("Configuration [populationSize=");
    builder2.append(populationSize);
    builder2.append(", stagnantSpeciesThreshold=");
    builder2.append(stagnantSpeciesThreshold);
    builder2.append(", elitismNumber=");
    builder2.append(elitismNumber);
    builder2.append(", connectionDisableChance=");
    builder2.append(connectionDisableChance);
    builder2.append(", mutationChance=");
    builder2.append(mutationChance);
    builder2.append(", structuralMutationChance=");
    builder2.append(structuralMutationChance);
    builder2.append(", addNodeMutationChance=");
    builder2.append(addNodeMutationChance);
    builder2.append(", weightStepMutationChance=");
    builder2.append(weightStepMutationChance);
    builder2.append(", weightStep=");
    builder2.append(weightStep);
    builder2.append(", weightRange=");
    builder2.append(weightRange);
    builder2.append(", interspeciesBreedingChance=");
    builder2.append(interspeciesBreedingChance);
    builder2.append(", speciesCompatibilityThreshold=");
    builder2.append(speciesCompatibilityThreshold);
    builder2.append(", c1=");
    builder2.append(c1);
    builder2.append(", c2=");
    builder2.append(c2);
    builder2.append(", c3=");
    builder2.append(c3);
    builder2.append("]");
    return builder2.toString();
  }

  public static class Builder {
    private int populationSize;
    private int stagnantSpeciesThreshold;
    private int elitismNumber;

    private double connectionDisableChance;

    private double mutationChance;

    private double structuralMutationChance;
    private double addNodeMutationChance;
    private double weightStepMutationChance;

    private double weightStep;
    private Range<Double> weightRange = Range.closed(-2.0, 2.0);

    private double interspeciesBreedingChance;

    private double speciesCompatibilityThreshold;
    private double c1;
    private double c2;
    private double c3;

    private Random rng;

    private ExecutorService executorService;

    private Builder() {

    }

    public Configuration build() {
      Configuration configuration = new Configuration();

      configuration.populationSize = populationSize;
      configuration.stagnantSpeciesThreshold = stagnantSpeciesThreshold;
      configuration.elitismNumber = elitismNumber;

      configuration.connectionDisableChance = connectionDisableChance;

      configuration.mutationChance = mutationChance;

      configuration.structuralMutationChance = structuralMutationChance;
      configuration.addNodeMutationChance = addNodeMutationChance;
      configuration.weightStepMutationChance = weightStepMutationChance;

      configuration.weightStep = weightStep;
      configuration.weightRange = weightRange;

      configuration.interspeciesBreedingChance = interspeciesBreedingChance;

      configuration.speciesCompatibilityThreshold = speciesCompatibilityThreshold;
      configuration.c1 = c1;
      configuration.c2 = c2;
      configuration.c3 = c3;

      if (rng == null) {
        configuration.rng = new Random();
      } else {
        configuration.rng = rng;
      }

      if (executorService == null) {
        configuration.executorService = ForkJoinPool.commonPool();
      } else {
        configuration.executorService = executorService;
      }

      return configuration;
    }

    public Builder setPopulationSize(int populationSize) {
      this.populationSize = populationSize;
      return this;
    }

    public Builder setStagnantSpeciesThreshold(int stagnantSpeciesThreshold) {
      this.stagnantSpeciesThreshold = stagnantSpeciesThreshold;
      return this;
    }

    public Builder setElitismNumber(int elitismNumber) {
      this.elitismNumber = elitismNumber;
      return this;
    }

    public Builder setConnectionDisableChance(double mutationDisableChance) {
      this.connectionDisableChance = mutationDisableChance;
      return this;
    }

    public Builder setMutationChance(double mutationChance) {
      this.mutationChance = mutationChance;
      return this;
    }

    public Builder setStructuralMutationChance(double structuralMutationChance) {
      this.structuralMutationChance = structuralMutationChance;
      return this;
    }

    public Builder setAddNodeMutationChance(double addNodeMutationChance) {
      this.addNodeMutationChance = addNodeMutationChance;
      return this;
    }

    public Builder setWeightStepMutationChance(double weightStepMutationChance) {
      this.weightStepMutationChance = weightStepMutationChance;
      return this;
    }

    public Builder setWeightStep(double weightStep) {
      this.weightStep = weightStep;
      return this;
    }

    public Builder setWeightRange(Range<Double> weightRange) {
      this.weightRange = weightRange;
      return this;
    }

    public Builder setSpeciesCompatibilityThreshold(double speciesCompatibilityThreshold) {
      this.speciesCompatibilityThreshold = speciesCompatibilityThreshold;
      return this;
    }

    public Builder setInterspeciesBreedingChance(double interspeciesBreedingChance) {
      this.interspeciesBreedingChance = interspeciesBreedingChance;
      return this;
    }

    public Builder setC1(double c1) {
      this.c1 = c1;
      return this;
    }

    public Builder setC2(double c2) {
      this.c2 = c2;
      return this;
    }

    public Builder setC3(double c3) {
      this.c3 = c3;
      return this;
    }

    public Builder setRng(Random rng) {
      this.rng = rng;
      return this;
    }

    public Builder setExecutorService(ExecutorService executorService) {
      this.executorService = executorService;
      return this;
    }

    @Override
    public String toString() {
      StringBuilder builder = new StringBuilder();
      builder.append("Builder [populationSize=");
      builder.append(populationSize);
      builder.append(", stagnantSpeciesThreshold=");
      builder.append(stagnantSpeciesThreshold);
      builder.append(", elitismNumber=");
      builder.append(elitismNumber);
      builder.append(", connectionDisableChance=");
      builder.append(connectionDisableChance);
      builder.append(", mutationChance=");
      builder.append(mutationChance);
      builder.append(", structuralMutationChance=");
      builder.append(structuralMutationChance);
      builder.append(", addNodeMutationChance=");
      builder.append(addNodeMutationChance);
      builder.append(", weightStepMutationChance=");
      builder.append(weightStepMutationChance);
      builder.append(", weightStep=");
      builder.append(weightStep);
      builder.append(", weightRange=");
      builder.append(weightRange);
      builder.append(", interspeciesBreedingChance=");
      builder.append(interspeciesBreedingChance);
      builder.append(", speciesCompatibilityThreshold=");
      builder.append(speciesCompatibilityThreshold);
      builder.append(", c1=");
      builder.append(c1);
      builder.append(", c2=");
      builder.append(c2);
      builder.append(", c3=");
      builder.append(c3);
      builder.append("]");
      return builder.toString();
    }

  }
}
