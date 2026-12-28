package lu.unreal.omnius.internal;

import com.google.gson.stream.JsonWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Writes a saved document as compact JSON, field by field. {@link SavedObject} reads it back. */
public final class SaveWriter {
    private final StringWriter text = new StringWriter();
    private final JsonWriter json = new JsonWriter(text);

    private SaveWriter() {
    }

    /**
     * Writes a whole document.
     *
     * @param format the kind of document
     * @param version the version of that format
     * @param fields writes the fields after the format and the version
     * @return the JSON text
     */
    public static String document(String format, int version, Consumer<SaveWriter> fields) {
        var writer = new SaveWriter();
        writer.object(() -> {
            writer.json.name("format").value(format);
            writer.integer("version", version);
            fields.accept(writer);
        });
        return writer.text.toString();
    }

    /**
     * Writes a whole number.
     *
     * @param name the name of the field
     * @param value its value
     */
    public void integer(String name, int value) {
        run(() -> json.name(name).value(value));
    }

    /**
     * Writes several whole numbers.
     *
     * @param name the name of the field
     * @param values its values
     */
    public void integers(String name, int[] values) {
        array(name, () -> {
            for (int value : values) {
                json.value(value);
            }
        });
    }

    /**
     * Writes a number, exactly.
     *
     * @param name the name of the field
     * @param value its value, finite
     */
    public void number(String name, double value) {
        run(() -> json.name(name).value(value));
    }

    /**
     * Writes several numbers, exactly.
     *
     * @param name the name of the field
     * @param values its values, finite
     */
    public void numbers(String name, double[] values) {
        array(name, () -> {
            for (double value : values) {
                json.value(value);
            }
        });
    }

    /**
     * Writes a 64-bit number as a string, because many JSON tools would round it.
     *
     * @param name the name of the field
     * @param value its value
     */
    public void longText(String name, long value) {
        run(() -> json.name(name).value(Long.toString(value)));
    }

    /**
     * Writes several 64-bit numbers as strings.
     *
     * @param name the name of the field
     * @param values its values
     */
    public void longTexts(String name, long[] values) {
        array(name, () -> {
            for (long value : values) {
                json.value(Long.toString(value));
            }
        });
    }

    /**
     * Writes yes or no.
     *
     * @param name the name of the field
     * @param value its value
     */
    public void flag(String name, boolean value) {
        run(() -> json.name(name).value(value));
    }

    /**
     * Writes the name of an enum constant.
     *
     * @param name the name of the field
     * @param value its value
     */
    public void constant(String name, Enum<?> value) {
        run(() -> json.name(name).value(value.name()));
    }

    /**
     * Writes the names of several enum constants.
     *
     * @param name the name of the field
     * @param values its values
     */
    public void constants(String name, List<? extends Enum<?>> values) {
        array(name, () -> {
            for (Enum<?> value : values) {
                json.value(value.name());
            }
        });
    }

    /**
     * Writes an object.
     *
     * @param name the name of the field
     * @param fields writes the fields of the object
     */
    public void object(String name, Consumer<SaveWriter> fields) {
        run(() -> json.name(name));
        object(() -> fields.accept(this));
    }

    /**
     * Writes an array with one object per item.
     *
     * @param <T> the type of the items
     * @param name the name of the field
     * @param items the items
     * @param fields writes the fields of the object for an item
     */
    public <T> void objects(String name, Iterable<T> items, BiConsumer<SaveWriter, T> fields) {
        array(name, () -> {
            for (T item : items) {
                object(() -> fields.accept(this, item));
            }
        });
    }

    /**
     * Writes another document into this one.
     *
     * @param name the name of the field
     * @param document the JSON text of the other document
     */
    public void document(String name, String document) {
        run(() -> json.name(name).jsonValue(document));
    }

    /**
     * Writes an array of other documents.
     *
     * @param name the name of the field
     * @param documents the JSON texts of the other documents
     */
    public void documents(String name, List<String> documents) {
        array(name, () -> {
            for (String document : documents) {
                json.jsonValue(document);
            }
        });
    }

    private void object(Action fields) {
        run(() -> {
            json.beginObject();
            fields.run();
            json.endObject();
        });
    }

    private void array(String name, Action elements) {
        run(() -> {
            json.name(name).beginArray();
            elements.run();
            json.endArray();
        });
    }

    private interface Action {
        void run() throws IOException;
    }

    private static void run(Action action) {
        try {
            action.run();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
