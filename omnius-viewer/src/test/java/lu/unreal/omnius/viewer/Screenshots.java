package lu.unreal.omnius.viewer;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Activation;
import lu.unreal.omnius.genome.BrainKind;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.neat.Settings;
import lu.unreal.omnius.training.Trainer;
import lu.unreal.omnius.training.TrainerSettings;

/** Draws the pictures for the documentation into a folder. Not a test: run it with {@code gradlew screenshots}. */
final class Screenshots {
    private static final double[][] XOR = {{0, 0}, {0, 1}, {1, 0}, {1, 1}};

    private Screenshots() { }

    public static void main(String[] args) throws IOException {
        Path folder = Path.of(args[0]);
        Files.createDirectories(folder);

        var small = new GenomeView();
        small.showGenome(trainedOnXor());
        small.setInputLabels(List.of("a", "b"));
        small.setOutputLabels(List.of("a xor b"));
        save(small, 480, 300, folder.resolve("viewer-small.png"));

        var medium = new GenomeView();
        medium.showGenome(Networks.evolved(BrainKind.withoutMemory(), 6, 3, 9, 4));
        medium.setInputLabels(List.of("food left", "food ahead", "food right", "wall left", "wall right", "energy"));
        medium.setOutputLabels(List.of("turn", "move", "eat"));
        save(medium, 760, 480, folder.resolve("viewer-medium.png"));

        Genome creature = creature(1);
        var memory = new GenomeView();
        memory.setInputLabels(List.of("food left", "food right", "energy", "touch"));
        memory.setOutputLabels(List.of("turn", "move", "eat"));
        Brain brain = Brain.of(creature);
        for (int i = 0; i < 12; i++) {
            brain.tick(0.9, 0.1, 0.6 - 0.02 * i, i % 4 == 0 ? 1 : 0);
        }
        memory.showBrain(brain);
        save(memory, 760, 480, folder.resolve("viewer-memory.png"));
    }

    /** A creature whose ancestors mutated a few dozen times. */
    private static Genome creature(long seed) {
        Settings settings = Settings.builder(4, 3, BrainKind.withMemory())
                .hiddenActivations(List.of(Activation.TANH, Activation.RELU)).outputActivation(Activation.TANH)
                .addNodeProbability(0.2).addConnectionProbability(0.3).build();
        Neat neat = Neat.create(settings, seed);
        Genome genome = neat.newGenome();
        for (int i = 0; i < 28; i++) {
            genome = neat.mutate(genome);
        }
        return genome;
    }

    /** Trains until the network solves XOR and has grown a little beyond the smallest solution. */
    private static Genome trainedOnXor() {
        Settings settings = Settings.builder(2, 1, BrainKind.withoutMemory()).build();
        Trainer trainer = Trainer.create(Neat.create(settings, 3), TrainerSettings.builder().build());
        for (int i = 0; i < 60; i++) {
            trainer.evolve((genome, random) -> score(genome));
        }
        return trainer.best();
    }

    private static double score(Genome genome) {
        Brain brain = Brain.of(genome);
        double error = 0;
        for (double[] input : XOR) {
            error += Math.abs(brain.tick(input)[0] - (input[0] == input[1] ? 0 : 1));
        }
        return (4 - error) * (4 - error);
    }

    private static void save(GenomeView view, int width, int height, Path file) throws IOException {
        view.setSize(width, height);
        double scale = 1.5;
        var image = new BufferedImage((int) (width * scale), (int) (height * scale), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.scale(scale, scale);
        view.paint(g);
        g.dispose();

        ImageWriter writer = ImageIO.getImageWritersByFormatName("png").next();
        ImageWriteParam smallest = writer.getDefaultWriteParam();
        smallest.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        smallest.setCompressionQuality(0);
        Files.deleteIfExists(file);
        try (ImageOutputStream out = ImageIO.createImageOutputStream(file.toFile())) {
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), smallest);
        } finally {
            writer.dispose();
        }
    }
}
