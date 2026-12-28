package lu.unreal.omnius.internal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lu.unreal.omnius.internal.JsonTree.NumberText;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * A JSON object in a saved document, whose fields are read by name and type. A field that is missing or has the wrong
 * type gives a {@link SaveFormatException} that says where it is.
 *
 * <p>Fields nobody asks for are ignored. So a later version of the library may add an optional field without raising
 * the version of the format only if ignoring it can't change how the loaded object behaves; otherwise the version goes
 * up. A reader treats a missing optional field as the behaviour from before the field existed.
 */
public final class SavedObject {
    private final String format;
    private final Map<?, ?> fields;
    /** The object that contains this one, or {@code null} for the document itself. */
    private final SavedObject parent;
    /** The field of the parent, and the position in it if that is an array, otherwise -1. */
    private final String field;
    private final int position;

    private SavedObject(String format, Map<?, ?> fields, SavedObject parent, String field, int position) {
        this.format = format;
        this.fields = fields;
        this.parent = parent;
        this.field = field;
        this.position = position;
    }

    /**
     * Reads a whole document.
     *
     * @param <T> the type of the result
     * @param json the text
     * @param format the kind of document it must be
     * @param newestVersion the newest version of that format this library writes; it reads all versions from 1 to this
     *        one, and the reader can ask for the {@link #version()} of the document
     * @param reader makes the result from the document; an {@link IllegalArgumentException} it throws means that the
     *        document is invalid
     * @return what the reader returned
     * @throws IllegalArgumentException if the text is {@code null}
     * @throws SaveFormatException if the document is invalid
     */
    public static <T> T read(String json, String format, int newestVersion, Function<SavedObject, T> reader) {
        if (json == null) {
            throw new IllegalArgumentException("json must not be null");
        }
        try {
            if (!(JsonTree.parse(json) instanceof Map<?, ?> fields)) {
                throw new IllegalArgumentException("it is not a JSON object");
            }
            var document = new SavedObject(format, fields, null, null, -1);
            String actual = document.text("format");
            if (!actual.equals(format)) {
                throw document.invalid("its format is " + actual);
            }
            int version = document.version();
            if (version < 1 || version > newestVersion) {
                throw document.invalid("version " + version + " is unknown; this library reads "
                        + (newestVersion == 1 ? "version 1" : "versions 1 to " + newestVersion)
                        + ", so the document may come from a newer one");
            }
            return reader.apply(document);
        } catch (IllegalArgumentException e) {
            throw new SaveFormatException(message(format, e.getMessage()), e);
        }
    }

    /**
     * The version of the format of the whole document, also for an object within it. Fields that an earlier version did
     * not have must not be read from its documents, even if they are there, because that version ignored them.
     *
     * @return the version
     */
    public int version() {
        return parent == null ? integer("version") : parent.version();
    }

    /**
     * Says whether there is a field, for those that not every document has.
     *
     * @param name the name of the field
     * @return whether it is there
     */
    public boolean has(String name) {
        return fields.containsKey(name);
    }

    /**
     * Reads a whole number.
     *
     * @param name the name of the field
     * @return its value
     */
    public int integer(String name) {
        return integer(value(name), name, -1);
    }

    /**
     * Reads an array of whole numbers.
     *
     * @param name the name of the field
     * @return its values
     */
    public int[] integers(String name) {
        List<?> values = array(name);
        int[] numbers = new int[values.size()];
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = integer(values.get(i), name, i);
        }
        return numbers;
    }

    private int integer(Object value, String name, int index) {
        if (value instanceof NumberText(String text)) {
            try {
                return Integer.parseInt(text);
            } catch (NumberFormatException e) {
                // Some JSON tools turn 2 into 2.0, which is the same number.
                double number = Double.parseDouble(text);
                if ((int) number == number) {
                    return (int) number;
                }
            }
        }
        throw wrong(name, index, "a whole number in the range of an int", value);
    }

    /**
     * Reads a number.
     *
     * @param name the name of the field
     * @return its value, finite
     */
    public double number(String name) {
        return number(value(name), name, -1);
    }

    /**
     * Reads an array of numbers.
     *
     * @param name the name of the field
     * @return its values, finite
     */
    public double[] numbers(String name) {
        List<?> values = array(name);
        double[] numbers = new double[values.size()];
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = number(values.get(i), name, i);
        }
        return numbers;
    }

    private double number(Object value, String name, int index) {
        if (value instanceof NumberText(String text)) {
            double number = Double.parseDouble(text);
            if (Double.isFinite(number)) {
                return number;
            }
        }
        throw wrong(name, index, "a number in the range of a double", value);
    }

    /**
     * Reads a 64-bit number that was written as a string.
     *
     * @param name the name of the field
     * @return its value
     */
    public long longText(String name) {
        return longText(value(name), name, -1);
    }

    /**
     * Reads an array of 64-bit numbers that were written as strings.
     *
     * @param name the name of the field
     * @return its values
     */
    public long[] longTexts(String name) {
        List<?> values = array(name);
        long[] numbers = new long[values.size()];
        for (int i = 0; i < numbers.length; i++) {
            numbers[i] = longText(values.get(i), name, i);
        }
        return numbers;
    }

    private long longText(Object value, String name, int index) {
        String expected = "a 64-bit whole number in quotes";
        if (value instanceof String text) {
            try {
                return Long.parseLong(text);
            } catch (NumberFormatException e) {
                SaveFormatException failure = wrong(name, index, expected, value);
                failure.initCause(e);
                throw failure;
            }
        }
        throw wrong(name, index, expected, value);
    }

    /**
     * Reads yes or no.
     *
     * @param name the name of the field
     * @return its value
     */
    public boolean flag(String name) {
        if (value(name) instanceof Boolean flag) {
            return flag;
        }
        throw wrong(name, -1, "true or false", value(name));
    }

    /**
     * Reads the name of an enum constant.
     *
     * @param <E> the type of the constant
     * @param name the name of the field
     * @param type the class of the constant
     * @return the constant
     */
    public <E extends Enum<E>> E constant(String name, Class<E> type) {
        return constant(value(name), name, -1, type);
    }

    /**
     * Reads an array of names of enum constants.
     *
     * @param <E> the type of the constants
     * @param name the name of the field
     * @param type the class of the constants
     * @return the constants
     */
    public <E extends Enum<E>> List<E> constants(String name, Class<E> type) {
        List<?> values = array(name);
        var constants = new ArrayList<E>(values.size());
        for (int i = 0; i < values.size(); i++) {
            constants.add(constant(values.get(i), name, i, type));
        }
        return constants;
    }

    private <E extends Enum<E>> E constant(Object value, String name, int index, Class<E> type) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equals(value)) {
                return constant;
            }
        }
        throw wrong(name, index, "one of " + List.of(type.getEnumConstants()), value);
    }

    /**
     * Reads an object.
     *
     * @param name the name of the field
     * @return the object
     */
    public SavedObject object(String name) {
        return object(value(name), name, -1);
    }

    /**
     * Reads an array of objects.
     *
     * @param <T> the type of the results
     * @param name the name of the field
     * @param reader makes a result from one object
     * @return the results
     */
    public <T> List<T> objects(String name, Function<SavedObject, T> reader) {
        List<?> values = array(name);
        var results = new ArrayList<T>(values.size());
        for (int i = 0; i < values.size(); i++) {
            results.add(reader.apply(object(values.get(i), name, i)));
        }
        return results;
    }

    /**
     * Reads another document inside this one.
     *
     * @param <T> the type of the result
     * @param name the name of the field
     * @param loader makes the result from the JSON text of the other document
     * @return the result
     */
    public <T> T document(String name, Function<String, T> loader) {
        return document(object(name), loader);
    }

    /**
     * Reads an array of other documents.
     *
     * @param <T> the type of the results
     * @param name the name of the field
     * @param loader makes a result from the JSON text of one document
     * @return the results
     */
    public <T> List<T> documents(String name, Function<String, T> loader) {
        return objects(name, object -> document(object, loader));
    }

    private static <T> T document(SavedObject object, Function<String, T> loader) {
        try {
            return loader.apply(JsonTree.text(object.fields));
        } catch (SaveFormatException e) {
            throw new SaveFormatException(message(object.format,
                    object.parent.path(object.field, object.position) + ": " + e.getMessage()), e);
        }
    }

    private SavedObject object(Object value, String name, int index) {
        if (value instanceof Map<?, ?> object) {
            return new SavedObject(format, object, this, name, index);
        }
        throw wrong(name, index, "an object", value);
    }

    /**
     * Creates the exception for a document whose fields are readable, but don't fit together.
     *
     * @param problem what is wrong
     * @return the exception, to be thrown
     */
    public SaveFormatException invalid(String problem) {
        return new SaveFormatException(message(format, problem));
    }

    private String text(String name) {
        if (value(name) instanceof String text) {
            return text;
        }
        throw wrong(name, -1, "a string", value(name));
    }

    private List<?> array(String name) {
        if (value(name) instanceof List<?> values) {
            return values;
        }
        throw wrong(name, -1, "an array", value(name));
    }

    private Object value(String name) {
        Object value = fields.get(name);
        if (value == null && !fields.containsKey(name)) {
            throw invalid(path(name, -1) + " is missing");
        }
        return value;
    }

    private SaveFormatException wrong(String name, int index, String expected, Object value) {
        String found = switch (value) {
            case Map<?, ?> object -> "an object";
            case List<?> array -> "an array";
            case String text -> '"' + shortened(text) + '"';
            case null -> "null";
            default -> shortened(value.toString());
        };
        return invalid(path(name, index) + " must be " + expected + ", not " + found);
    }

    private static String shortened(String text) {
        return text.length() <= 50 ? text : text.substring(0, 50) + "...";
    }

    /** {@return where a field of this object is in the document, such as {@code nodes[3].id}} */
    private String path(String name, int index) {
        return (parent == null ? "" : parent.path(field, position) + ".") + name + (index < 0 ? "" : "[" + index + "]");
    }

    private static String message(String format, String problem) {
        return "invalid " + format + " document: " + problem;
    }
}
