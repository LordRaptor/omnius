package lu.unreal.omnius.viewer;

import java.util.ArrayList;
import java.util.List;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.genome.SplitOrigin;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;

/** Genomes for the tests. */
public final class Networks {
    private Networks() { }

    /** A genome with memory, hidden nodes numbered after the outputs, and a connection for each pair of node ids. */
    public static Genome of(int inputs, int outputs, int hidden, int[]... connections) {
        var nodes = new ArrayList<NodeGene>();
        for (int id = 0; id < inputs + 1 + outputs + hidden; id++) {
            if (id <= inputs) {
                nodes.add(new NodeGene(id, id < inputs ? NodeType.INPUT : NodeType.BIAS, Activation.IDENTITY, null));
            } else if (id <= inputs + outputs) {
                nodes.add(new NodeGene(id, NodeType.OUTPUT, Activation.TANH, null));
            } else {
                nodes.add(new NodeGene(id, NodeType.HIDDEN, Activation.RELU, new SplitOrigin(id, 0)));
            }
        }
        List<ConnectionGene> genes = new ArrayList<>();
        for (int[] ends : connections) {
            genes.add(new ConnectionGene(genes.size(), ends[0], ends[1], 1, true));
        }
        return Genome.of(BrainKind.withMemory(), nodes, genes);
    }

    /** Mutates a new genome until it has the given number of hidden nodes. */
    public static Genome evolved(BrainKind kind, int inputs, int outputs, int hidden, long seed) {
        Settings settings = Settings.builder(inputs, outputs, kind)
                .addNodeProbability(0.3).addConnectionProbability(0.4).build();
        Neat neat = Neat.create(settings, seed);
        Genome genome = neat.newGenome();
        while (genome.nodes().size() < inputs + 1 + outputs + hidden) {
            genome = neat.mutate(genome);
        }
        return genome;
    }
}
