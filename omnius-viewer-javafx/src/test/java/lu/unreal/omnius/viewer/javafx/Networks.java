package lu.unreal.omnius.viewer.javafx;

import java.util.List;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;

/** Genomes for the tests. */
final class Networks {
    private Networks() { }

    /** One input connected to one output. */
    static Genome single(double weight, boolean enabled) {
        return Genome.of(BrainKind.withMemory(), List.of(
                new NodeGene(0, NodeType.INPUT, Activation.IDENTITY, null),
                new NodeGene(1, NodeType.BIAS, Activation.IDENTITY, null),
                new NodeGene(2, NodeType.OUTPUT, Activation.TANH, null)),
                List.of(new ConnectionGene(0, 0, 2, weight, enabled)));
    }

    /** A new genome after some mutations. */
    static Genome evolved(int inputs, int outputs, int mutations, long seed) {
        Settings settings = Settings.builder(inputs, outputs, BrainKind.withMemory())
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU)).outputActivation(Activation.TANH)
                .addNodeProbability(0.2).addConnectionProbability(0.3).build();
        Neat neat = Neat.create(settings, seed);
        Genome genome = neat.newGenome();
        for (int i = 0; i < mutations; i++) {
            genome = neat.mutate(genome);
        }
        return genome;
    }
}
