package lu.unreal.omnius.neat.genome;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import lu.unreal.omnius.neat.GenomeHelper;

public class GenomeHelperTest {

  @Test
  public void testHasCycle() {
    Genome genome = new Genome(2, 0, 1);

    genome.addConnection(new ConnectionGene(0, 3, 1, true, 1));
    genome.addConnection(new ConnectionGene(3, 4, 2, true, 1));
    genome.addConnection(new ConnectionGene(4, 3, 3, true, 1));

    assertTrue(GenomeHelper.hasCycle(genome));

  }
}
