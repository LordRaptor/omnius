package lu.unreal.omnius.examples.survival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.List;
import lu.unreal.omnius.save.SaveFormatException;
import org.junit.jupiter.api.Test;

class WorldSaveTest {
    @Test
    void aLoadedWorldContinuesAsIfItHadNeverStopped() {
        World world = new World(WorldSettings.defaults(), 11);
        // Not a round number: the interval at which the world forgets old innovations goes on, too.
        run(world, 777);
        World loaded = World.fromJson(world.toJson());
        assertEquals(world.toJson(), loaded.toJson());

        run(world, 1500);
        run(loaded, 1500);
        assertEquals(world.statistics(), loaded.statistics());
        assertEquals(world.toJson(), loaded.toJson());
    }

    @Test
    void theDocumentsOfTheLibraryArePartOfTheFile() {
        JsonObject save = JsonParser.parseString(new World(WorldSettings.defaults(), 1).toJson()).getAsJsonObject();
        assertEquals("omnius-neat", save.getAsJsonObject("neat").get("format").getAsString());
        JsonObject creature = save.getAsJsonArray("creatures").get(0).getAsJsonObject();
        assertEquals("omnius-genome", creature.getAsJsonObject("genome").get("format").getAsString());
        assertEquals("omnius-brain", creature.getAsJsonObject("brain").get("format").getAsString());
    }

    @Test
    void rejectsFilesThatAreNotASavedWorld() {
        String save = new World(WorldSettings.defaults(), 1).toJson();
        assertRejected("", "not a saved world");
        assertRejected("[]", "not a saved world");
        assertRejected("{\"format\": \"omnius-neat\", \"version\": 1}", "not a saved world");
        assertRejected(save.substring(0, save.length() / 2), "not a saved world");
    }

    @Test
    void rejectsOtherVersionsAndDamagedFiles() {
        JsonObject save = JsonParser.parseString(new World(WorldSettings.defaults(), 1).toJson()).getAsJsonObject();

        JsonObject newer = save.deepCopy();
        newer.addProperty("version", 2);
        assertRejected(newer.toString(), "version 2");

        JsonObject impossible = save.deepCopy();
        impossible.getAsJsonObject("settings").addProperty("width", -1);
        assertRejected(impossible.toString(), "damaged");

        JsonObject foodOutside = save.deepCopy();
        foodOutside.getAsJsonArray("food").add(80 * 60);
        assertRejected(foodOutside.toString(), "damaged");

        JsonObject crowded = save.deepCopy();
        crowded.getAsJsonArray("creatures").add(crowded.getAsJsonArray("creatures").get(0));
        assertRejected(crowded.toString(), "two creatures");

        JsonObject outside = save.deepCopy();
        outside.getAsJsonArray("creatures").get(0).getAsJsonObject().addProperty("x", 80);
        assertRejected(outside.toString(), "outside");
    }

    @Test
    void rejectsFilesInWhichAnythingIsMissing() {
        JsonObject save = JsonParser.parseString(new World(WorldSettings.defaults(), 1).toJson()).getAsJsonObject();
        assertEveryFieldIsNeeded(save, save);
        assertEveryFieldIsNeeded(save, save.getAsJsonObject("settings"));
        assertEveryFieldIsNeeded(save, save.getAsJsonArray("creatures").get(3).getAsJsonObject());

        JsonObject creature = save.getAsJsonArray("creatures").get(3).getAsJsonObject();
        creature.addProperty("direction", "UP");
        assertRejected(save.toString(), "direction");
        creature.addProperty("direction", "WEST");
        World.fromJson(save.toString());
        creature.addProperty("energy", -1);
        assertRejected(save.toString(), "energy");
    }

    /** Removes each field of a part of the file in turn, and also sets it to null. */
    private static void assertEveryFieldIsNeeded(JsonObject save, JsonObject part) {
        for (String field : List.copyOf(part.keySet())) {
            JsonElement value = part.remove(field);
            // Without its format, a file could be anything.
            String reason = part == save && field.equals("format") ? "not a saved world" : field;
            assertRejected(save.toString(), reason);
            part.add(field, JsonNull.INSTANCE);
            assertRejected(new GsonBuilder().serializeNulls().create().toJson(save), reason);
            part.add(field, value);
        }
    }

    private static void assertRejected(String json, String reason) {
        var problem = assertThrows(SaveFormatException.class, () -> World.fromJson(json));
        assertTrue(problem.getMessage().contains(reason), problem::getMessage);
    }

    private static void run(World world, int ticks) {
        for (int i = 0; i < ticks; i++) {
            world.tick();
        }
    }
}
