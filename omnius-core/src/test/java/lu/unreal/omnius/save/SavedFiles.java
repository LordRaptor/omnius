package lu.unreal.omnius.save;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** The files that version 1 of the format wrote. They must never change, as they stand for the files of users. */
final class SavedFiles {
    private SavedFiles() {
    }

    static String read(String name) {
        try (var file = SavedFiles.class.getResourceAsStream("/lu/unreal/omnius/saved/v1/" + name + ".json")) {
            return new String(file.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
