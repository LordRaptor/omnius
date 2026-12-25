package lu.unreal.omnius.examples.xor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;
import org.junit.jupiter.api.Test;

class XorTest {
    @Test
    void trainsANetworkThatSolvesXorAndShowsTheProgress() {
        var text = new ByteArrayOutputStream();
        Genome genome = Xor.train(1, new PrintStream(text, true, StandardCharsets.UTF_8));

        Brain brain = Brain.of(genome);
        assertTrue(brain.tick(0, 0)[0] < 0.5);
        assertTrue(brain.tick(0, 1)[0] > 0.5);
        assertTrue(brain.tick(1, 0)[0] > 0.5);
        assertTrue(brain.tick(1, 1)[0] < 0.5);
        assertTrue(text.toString(StandardCharsets.UTF_8).contains("solved in generation"), text::toString);
    }

    @Test
    void theSameSeedTrainsTheSameNetwork() {
        var silent = new PrintStream(PrintStream.nullOutputStream());
        assertEquals(Xor.train(2, silent), Xor.train(2, silent));
    }

    @Test
    void rejectsUnknownOptions() {
        var problem = assertThrows(IllegalArgumentException.class, () -> Xor.main("--sead", "1"));
        assertTrue(problem.getMessage().contains("--sead"), problem::getMessage);
    }
}
