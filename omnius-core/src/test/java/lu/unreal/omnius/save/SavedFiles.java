package lu.unreal.omnius.save;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * The files that earlier versions of the library or of a format wrote. Those in {@code v1} are of version 1 of every
 * format. In {@code v2}, the trainer contains a Neat of version 2, and the genome and
 * the speciation, which goes with the Neat in {@code v1}, are of version 2 themselves. In {@code v3}, the
 * trainer contains a Neat of version 3. In {@code v2.3.0}, the trainer is the one in {@code v1} with two elites, so it is
 * of version 2 itself. In {@code v2.4.0}, it is the same one with a Neat of version 4,
 * and in {@code v2.5.0} with one of version 5. In {@code v2.6.0}, there is
 * a Neat of version 6, made from genomes, and one of these. They must never change, as they stand for the files of users.
 */
final class SavedFiles {
    private SavedFiles() {
    }

    static String read(String name) {
        return read("v1", name);
    }

    static String read(String folder, String name) {
        try (var file = SavedFiles.class.getResourceAsStream("/lu/unreal/omnius/saved/" + folder + "/" + name + ".json")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
