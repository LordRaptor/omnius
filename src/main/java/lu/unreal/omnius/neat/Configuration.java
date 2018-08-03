package lu.unreal.omnius.neat;

import java.util.Random;

import com.google.common.base.Preconditions;
import com.google.common.collect.Range;

public class Configuration {

  private int populationSize;
  private int stagnantSpeciesThreshold;
  private int elitismThreshold;
  private double mutatedOffspring;

  private int inputNodes;
  private int biasNodes;
  private int outputNodes;

  private double inheritDisabledConnectionProbability;

  private double mutationProbability;

  private double addConnectionPropability;
  private double addNodePropability;

  private double disableConnectionPropability;
  private double perturbateWeightPropability;
  private double mutateConnectionsProbability;

  private double weightStep;
  private Range<Double> weightRange;

  private double interspeciesBreedingProbability;

  private double speciesCompatibilityThreshold;
  private double c1;
  private double c2;
  private double c3;

  private Random rng;

  private Configuration() {

  }

  public static Builder builder() {
    return new Builder();
  }

  public int getPopulationSize() {
    return populationSize;
  }

  public int getStagnantSpeciesThreshold() {
    return stagnantSpeciesThreshold;
  }

  public double getElitismThreshold() {
    return elitismThreshold;
  }

  public double getMutatedOffspring() {
    return mutatedOffspring;
  }

  public int getInputNodes() {
    return inputNodes;
  }

  public int getBiasNodes() {
    return biasNodes;
  }

  public int getOutputNodes() {
    return outputNodes;
  }

  public double getInheritDisabledConnectionProbability() {
    return inheritDisabledConnectionProbability;
  }

  public double getMutationProbability() {
    return mutationProbability;
  }

  public double getAddConnectionPropability() {
    return addConnectionPropability;
  }

  public double getAddNodePropability() {
    return addNodePropability;
  }

  public double getDisableConnectionPropability() {
    return disableConnectionPropability;
  }

  public double getPerturbateWeightPropability() {
    return perturbateWeightPropability;
  }

  public double getMutateConnectionsProbability() {
    return mutateConnectionsProbability;
  }

  public double getInterspeciesBreedingProbability() {
    return interspeciesBreedingProbability;
  }

  public double getWeightStep() {
    return weightStep;
  }

  public Range<Double> getWeightRange() {
    return weightRange;
  }

  public double getSpeciesCompatibilityThreshold() {
    return speciesCompatibilityThreshold;
  }

  public double getExcessGenesFactor() {
    return c1;
  }

  public double getDisjointGenesFactor() {
    return c2;
  }

  public double getWeightDifferencesFactor() {
    return c3;
  }

  public Random getRng() {
    return rng;
  }

  public static class Builder {
    private int populationSize;
    private int stagnantSpeciesThreshold;
    private int elitismThreshold;
    private double mutatedOffspring;

    private int inputNodes;
    private int biasNodes;
    private int outputNodes;

    private double inheritDisabledConnectionProbability;

    private double mutationProbability;

    private double addConnectionPropability;
    private double addNodePropability;

    private double disableConnectionPropability;
    private double perturbateWeightProbability;
    private double mutateConnectionsProbability;

    private double weightStep;
    private Range<Double> weightRange = Range.closed(-2.0, 2.0);

    private double interspeciesBreedingProbability;

    private double speciesCompatibilityThreshold;
    private double c1;
    private double c2;
    private double c3;

    private Random rng;

    private Builder() {

    }

    public Configuration build() {
      Preconditions.checkArgument(inputNodes > 0, "At least 1 input node required");
      Preconditions.checkArgument(outputNodes > 0, "At least 1 output node required");

      Configuration configuration = new Configuration();

      configuration.populationSize = populationSize;
      configuration.stagnantSpeciesThreshold = stagnantSpeciesThreshold;
      configuration.elitismThreshold = elitismThreshold;
      configuration.mutatedOffspring = mutatedOffspring;

      configuration.inputNodes = inputNodes;
      configuration.biasNodes = biasNodes;
      configuration.outputNodes = outputNodes;

      configuration.inheritDisabledConnectionProbability = inheritDisabledConnectionProbability;
      configuration.mutationProbability = mutationProbability;
      configuration.addConnectionPropability = addConnectionPropability;
      configuration.addNodePropability = addNodePropability;
      configuration.disableConnectionPropability = disableConnectionPropability;
      configuration.perturbateWeightPropability = perturbateWeightProbability;
      configuration.mutateConnectionsProbability = mutateConnectionsProbability;
      configuration.interspeciesBreedingProbability = interspeciesBreedingProbability;

      configuration.weightStep = weightStep;
      configuration.weightRange = weightRange;

      configuration.speciesCompatibilityThreshold = speciesCompatibilityThreshold;
      configuration.c1 = c1;
      configuration.c2 = c2;
      configuration.c3 = c3;

      if (rng == null) {
        configuration.rng = new Random();
      } else {
        configuration.rng = rng;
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

    public Builder setElitismThreshold(int elitism) {
      this.elitismThreshold = elitism;
      return this;
    }

    public Builder setMutatedOffspring(double mutatedOffspring) {
      this.mutatedOffspring = mutatedOffspring;
      return this;
    }

    public Builder setInputNodes(int inputNodes) {
      this.inputNodes = inputNodes;
      return this;
    }

    public Builder setBiasNodes(int biasNodes) {
      this.biasNodes = biasNodes;
      return this;
    }

    public Builder setOutputNodes(int outputNodes) {
      this.outputNodes = outputNodes;
      return this;
    }

    public Builder setInheritDisabledConnectionProbability(double inheritDisabledConnectionProbability) {
      this.inheritDisabledConnectionProbability = inheritDisabledConnectionProbability;
      return this;
    }

    public Builder setMutationProbability(double mutationProbability) {
      this.mutationProbability = mutationProbability;
      return this;
    }

    public Builder setAddConnectionPropability(double addConnectionPropability) {
      this.addConnectionPropability = addConnectionPropability;
      return this;
    }

    public Builder setAddNodePropability(double addNodePropability) {
      this.addNodePropability = addNodePropability;
      return this;
    }

    public Builder setDisableConnectionPropability(double disableConnectionPropability) {
      this.disableConnectionPropability = disableConnectionPropability;
      return this;
    }

    public Builder setPerturbateWeightPropability(double perturbateWeightPropability) {
      this.perturbateWeightProbability = perturbateWeightPropability;
      return this;
    }

    public Builder setMutateConnectionsProbability(double prop) {
      this.mutateConnectionsProbability = prop;
      return this;
    }

    public Builder setInterspeciesBreedingProbability(double interspeciesBreedingProbability) {
      this.interspeciesBreedingProbability = interspeciesBreedingProbability;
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

    public Builder setExcessGenesFactor(double c1) {
      this.c1 = c1;
      return this;
    }

    public Builder setDisjointGenesFactor(double c2) {
      this.c2 = c2;
      return this;
    }

    public Builder setWeightDifferencesFactor(double c3) {
      this.c3 = c3;
      return this;
    }

    public Builder setRng(Random rng) {
      this.rng = rng;
      return this;
    }

  }
}
