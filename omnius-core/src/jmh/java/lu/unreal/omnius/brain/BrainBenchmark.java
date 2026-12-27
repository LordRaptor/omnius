package lu.unreal.omnius.brain;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.ToLongFunction;
import java.util.random.RandomGenerator;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.ConnectionGene;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.genome.NodeGene;
import lu.unreal.omnius.genome.NodeType;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.SeededRandom;
import lu.unreal.omnius.neat.Settings;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;

/**
 * Time to tick 10,000 brains once on one thread, as a simulation does with its creatures. Every brain has its own
 * genome, of about 20 nodes and 50 enabled connections, that grew by mutation.
 */
@State(Scope.Benchmark)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.MILLISECONDS)
public class BrainBenchmark {
    private static final int BRAINS = 10_000;
    private static final int INPUTS = 8;
    private static final int OUTPUTS = 3;
    private static final int ENABLED_CONNECTIONS = 50;
    /** Every brain gets other inputs, taken from different places in one array. */
    private static final int DIFFERENT_INPUTS = 1021;

    @Param({"without memory", "with memory", "with memory and keep"})
    String kind;

    private Brain[] brains;
    private double[] senses;
    private final double[] inputs = new double[INPUTS];
    private final double[] outputs = new double[OUTPUTS];
    private int offset;

    @Setup
    public void setUp() {
        BrainKind brainKind = kind.equals("without memory") ? BrainKind.withoutMemory() : BrainKind.withMemory();
        // Ten times the usual rates give networks of the same shape in a tenth of the mutations.
        Settings settings = Settings.builder(INPUTS, OUTPUTS, brainKind)
                .addNodeProbability(0.3)
                .addConnectionProbability(0.5)
                .build();
        Neat neat = Neat.create(settings, 1);
        brains = new Brain[BRAINS];
        RandomGenerator keeps = new SeededRandom(3);
        for (int i = 0; i < BRAINS; i++) {
            Genome genome = grow(neat);
            brains[i] = Brain.of(kind.equals("with memory and keep") ? withKeep(genome, keeps) : genome);
        }
        System.out.printf("average: %.1f nodes, %.1f connections, %.1f of them enabled%n",
                average(genome -> genome.nodes().size()), average(genome -> genome.connections().size()),
                average(BrainBenchmark::enabledConnections));

        // Creatures aren't visited in the order in which they were born and lie in memory.
        RandomGenerator random = new SeededRandom(2);
        Collections.shuffle(Arrays.asList(brains), random);
        senses = random.doubles(DIFFERENT_INPUTS + INPUTS, -1, 1).toArray();
    }

    private static Genome grow(Neat neat) {
        Genome genome = neat.newGenome();
        while (enabledConnections(genome) < ENABLED_CONNECTIONS) {
            genome = neat.mutate(genome);
        }
        return genome;
    }

    /** The same genome, but all hidden and output nodes forget slowly. No genome has more to compute for keep. */
    private static Genome withKeep(Genome genome, RandomGenerator random) {
        List<NodeGene> nodes = genome.nodes().stream()
                .map(node -> node.type() == NodeType.HIDDEN || node.type() == NodeType.OUTPUT
                        ? node.withKeep(random.nextDouble(0.01, 0.99)) : node)
                .toList();
        return Genome.of(genome.brainKind(), nodes, genome.connections());
    }

    private static long enabledConnections(Genome genome) {
        return genome.connections().stream().filter(ConnectionGene::enabled).count();
    }

    private double average(ToLongFunction<Genome> size) {
        return Arrays.stream(brains).map(Brain::genome).mapToLong(size).average().orElseThrow();
    }

    @Benchmark
    public double tickAll() {
        double sum = 0;
        for (Brain brain : brains) {
            offset = (offset + 1) % DIFFERENT_INPUTS;
            System.arraycopy(senses, offset, inputs, 0, INPUTS);
            brain.tick(inputs, outputs);
            sum += outputs[0];
        }
        return sum;
    }
}
