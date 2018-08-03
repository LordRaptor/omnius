package lu.unreal.omnius.neat;

import lu.unreal.omnius.neat.population.Population;

@FunctionalInterface
public interface Reporter {

  public void report(Population population);
}
