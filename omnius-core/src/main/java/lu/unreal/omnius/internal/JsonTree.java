package lu.unreal.omnius.internal;

import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;
import java.io.EOFException;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns JSON text into plain objects and back: a {@code Map} for an object, a {@code List} for an array, a
 * {@code String}, a {@code Boolean}, a {@link NumberText} or {@code null}.
 */
final class JsonTree {
    /** A number as it was written, so that nothing is lost before its type is known. */
    record NumberText(String text) {
        @Override
        public String toString() {
            return text;
        }
    }

    private JsonTree() {
    }

    /**
     * Reads text that must follow the JSON standard strictly and contain one value. Gson limits how deeply values can
     * be nested, so the recursion here can't overflow the stack.
     *
     * @throws IllegalArgumentException if the text is malformed or an object has two fields of the same name
     */
    static Object parse(String json) {
        var reader = new JsonReader(new StringReader(json));
        reader.setStrictness(Strictness.STRICT);
        try {
            Object value = read(reader);
            // Throws if there is more text.
            reader.peek();
            return value;
        } catch (EOFException e) {
            throw new IllegalArgumentException("the text ends too early, at " + reader.getPath(), e);
        } catch (IOException e) {
            throw new IllegalArgumentException("malformed or too deeply nested JSON at " + reader.getPath(), e);
        }
    }

    private static Object read(JsonReader reader) throws IOException {
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                var fields = new LinkedHashMap<String, Object>();
                reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if (fields.containsKey(name)) {
                        throw new IllegalArgumentException("a field appears twice: " + reader.getPath());
                    }
                    fields.put(name, read(reader));
                }
                reader.endObject();
                yield fields;
            }
            case BEGIN_ARRAY -> {
                var values = new ArrayList<Object>();
                reader.beginArray();
                while (reader.hasNext()) {
                    values.add(read(reader));
                }
                reader.endArray();
                yield values;
            }
            case STRING -> reader.nextString();
            case NUMBER -> new NumberText(reader.nextString());
            case BOOLEAN -> reader.nextBoolean();
            case NULL -> {
                reader.nextNull();
                yield null;
            }
            case JsonToken other -> throw new IllegalArgumentException("unexpected " + other);
        };
    }

    /** {@return the text of a value that {@link #parse} returned, or of a part of it} */
    static String text(Object value) {
        var text = new StringWriter();
        try {
            write(new JsonWriter(text), value);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return text.toString();
    }

    private static void write(JsonWriter writer, Object value) throws IOException {
        switch (value) {
            case null -> writer.nullValue();
            case Map<?, ?> fields -> {
                writer.beginObject();
                for (Map.Entry<?, ?> field : fields.entrySet()) {
                    writer.name((String) field.getKey());
                    write(writer, field.getValue());
                }
                writer.endObject();
            }
            case List<?> values -> {
                writer.beginArray();
                for (Object element : values) {
                    write(writer, element);
                }
                writer.endArray();
            }
            case Boolean flag -> writer.value(flag);
            case NumberText number -> writer.jsonValue(number.text());
            default -> writer.value((String) value);
        }
    }
}
