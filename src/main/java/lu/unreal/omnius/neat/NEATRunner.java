package lu.unreal.omnius.neat;

import java.util.Collections;
import java.util.Map;
import java.util.function.Predicate;

import com.google.common.collect.LinkedListMultimap;

import lu.unreal.omnius.neat.genome.Genome;
import lu.unreal.omnius.neat.population.InnovationGenerator;
import lu.unreal.omnius.neat.population.Population;
import lu.unreal.omnius.neat.population.Reproduction;
import lu.unreal.omnius.neat.species.Speciation;
import lu.unreal.omnius.neat.species.Species;

public class NEATRunner {

  private final Configuration configuration;

  private final InnovationGenerator innovationGenerator;

  private final Speciation speciation;
  private final Reproduction reproduction;

  public NEATRunner(Configuration configuration) {
    this.configuration = configuration;
    this.innovationGenerator = new InnovationGenerator();
    this.speciation = new Speciation(configuration, innovationGenerator);
    this.reproduction = new Reproduction(configuration, innovationGenerator);
  }

  public Population run(Environment environment, Reporter reporter, Predicate<Population> stopCondition) throws NEATException {
    Population population = reproduction.create(configuration.getInputNodes(), configuration.getBiasNodes(), configuration.getOutputNodes());
    environment.evalulateFitness(population);

    do {
      // Sort genomes
      Collections.sort(population.getGenomes());

      LinkedListMultimap<Integer, Genome> speciesToGenomeMap = LinkedListMultimap.create();

      // Specification
      Map<Integer, Species> speciesMap = speciation.speciate(population, speciesToGenomeMap);

      reporter.report(population);

      // New population
      innovationGenerator.reset();
      population = reproduction.reproduce(population.getDate() + 1, speciesToGenomeMap, speciesMap);
      environment.evalulateFitness(population);

    } while (!stopCondition.test(population));
    {

    }

    return population;
  }

  public static class NEATException extends Exception {

    private static final long serialVersionUID = -7126540915774328348L;

    public NEATException(String message, Throwable cause) {
      super(message, cause);
    }

    public NEATException(String message) {
      super(message);
    }

  }

}
