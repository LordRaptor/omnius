package lu.unreal.omnius.save;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.List;
import java.util.function.Consumer;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.neat.Neat;
import lu.unreal.omnius.species.BehaviourDistance;
import lu.unreal.omnius.species.Speciation;
import lu.unreal.omnius.training.Trainer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Damages the saved files in many ways, each of which must be noticed when loading. */
class DamagedFilesTest {
    private static final List<JsonElement> WRONG_VALUES = List.of(new JsonPrimitive("x"), JsonNull.INSTANCE);

    private static Consumer<String> loader(String name) {
        return switch (name) {
            case "genome" -> Genome::fromJson;
            case "neat" -> Neat::fromJson;
            case "brain" -> {
                var genome = Genome.fromJson(SavedFiles.read("genome"));
                yield json -> Brain.fromJson(genome, json);
            }
            case "speciation" -> {
                var neat = Neat.fromJson(SavedFiles.read("neat"));
                // Version 2 needs one, and version 1 accepts it.
                var behaviour = BehaviourDistance.of(genome -> new double[] {genome.nodes().size()}, 1.5);
                yield json -> Speciation.fromJson(neat, json, behaviour);
            }
            default -> Trainer::fromJson;
        };
    }

    private static void assertRejected(String name, Consumer<String> loader, String json, String damage) {
        var failure = assertThrows(SaveFormatException.class, () -> loader.accept(json), damage);
        assertTrue(failure.getMessage().contains("omnius-" + name), failure.getMessage());
    }

    @ParameterizedTest
    @CsvSource({"v1, genome", "v1, neat", "v1, brain", "v1, speciation", "v1, trainer", "v2, genome", "v2, speciation",
            "v2.3.0, trainer", "v2.4.0, trainer", "v2.5.0, trainer", "v2.6.0, neat", "v3, trainer"})
    void noticesAMissingEnd(String folder, String name) {
        String json = SavedFiles.read(folder, name);
        var loader = loader(name);
        for (int tenth = 0; tenth < 10; tenth++) {
            assertRejected(name, loader, json.substring(0, json.length() * tenth / 10), tenth + " tenths");
        }
        assertRejected(name, loader, json.substring(0, json.length() - 1), "all but the last character");
    }

    @ParameterizedTest
    @CsvSource({"v1, genome", "v1, neat", "v1, brain", "v1, speciation", "v1, trainer", "v2, genome", "v2, speciation",
            "v2.3.0, trainer", "v2.4.0, trainer", "v2.5.0, trainer", "v2.6.0, neat", "v3, trainer"})
    void noticesEveryMissingOrWrongValue(String folder, String name) {
        var document = JsonParser.parseString(SavedFiles.read(folder, name));
        var loader = loader(name);
        loader.accept(document.toString());
        damage(document, name, damage -> assertRejected(name, loader, document.toString(), damage));
        // Everything was put back, so only the damage was rejected.
        loader.accept(document.toString());
    }

    @ParameterizedTest
    @CsvSource({"v1, genome", "v1, neat", "v1, brain", "v1, speciation", "v1, trainer", "v2, genome", "v2, speciation",
            "v2.3.0, trainer", "v2.4.0, trainer", "v2.5.0, trainer", "v2.6.0, neat", "v3, trainer"})
    void noticesAnUnknownVersion(String folder, String name) {
        for (String version : List.of("0", "99", "-1", "1.5", "\"1\"")) {
            String json = SavedFiles.read(folder, name).replaceFirst("\"version\":\\d", "\"version\":" + version);
            assertRejected(name, loader(name), json, "version " + version);
        }
    }

    /** Changes one thing after the other, at any depth, and puts it back after calling the check. */
    private static void damage(JsonElement element, String path, Consumer<String> check) {
        if (element instanceof JsonObject object) {
            for (String field : List.copyOf(object.keySet())) {
                JsonElement value = object.get(field);
                String place = path + "." + field;
                object.remove(field);
                // A node without this field is valid.
                if (!field.equals("keep")) {
                    check.accept(place + " removed");
                }
                for (JsonElement wrong : WRONG_VALUES) {
                    object.add(field, wrong);
                    check.accept(place + " replaced by " + wrong);
                }
                object.add(field, value);
                damage(value, place, check);
            }
        } else if (element instanceof JsonArray array) {
            // The elements of an array are alike, so the first two and the last one stand for all.
            for (int i = 0; i < array.size(); i = i == 1 ? Math.max(2, array.size() - 1) : i + 1) {
                JsonElement value = array.get(i);
                String place = path + "[" + i + "]";
                for (JsonElement wrong : WRONG_VALUES) {
                    array.set(i, wrong);
                    check.accept(place + " replaced by " + wrong);
                }
                array.set(i, value);
                damage(value, place, check);
            }
        }
    }
}
