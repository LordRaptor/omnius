package lu.unreal.omnius.viewer;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.HeadlessException;
import org.junit.jupiter.api.Test;

/** The tests run without a screen, so they can't open a window. */
class GenomeWindowTest {
    @Test
    void needsAScreen() {
        assertThrows(HeadlessException.class, () -> GenomeWindow.open("Omnius"));
    }

    @Test
    void needsATitle() {
        assertThrows(IllegalArgumentException.class, () -> GenomeWindow.open(null));
    }
}
