package lu.unreal.omnius.neat;

import lu.unreal.omnius.neat.population.Population;

@FunctionalInterface
public interface Environment {

  public void evalulateFitness(Population population);
}
