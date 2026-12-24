package lu.unreal.omnius.examples.survival;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.List;
import lu.unreal.omnius.brain.Brain;
import lu.unreal.omnius.examples.survival.Creature.Direction;
import lu.unreal.omnius.genome.Genome;
import lu.unreal.omnius.save.SaveFormatException;

/**
 * The save file of a world, as Gson writes and reads it. The library saves its own objects as JSON, and those documents
 * become part of this one.
 *
 * @param format always {@link #FORMAT}
 * @param version the version of this format
 * @param settings the rules
 * @param neat the document of the {@code Neat}, which includes the random generator of the world
 * @param tick see {@link SurvivalStatistics}, like the next four
 * @param births the children so far
 * @param deaths the deaths so far
 * @param newcomers the newcomers so far
 * @param foodEaten the food eaten so far
 * @param nextId the id of the next creature
 * @param food the cells that have food, counted row by row
 * @param creatures the creatures, in the order of the world's list, because the next shuffle starts from it
 */
record WorldSave(String format, int version, WorldSettings settings, JsonObject neat, long tick, long births,
        long deaths, long newcomers, long foodEaten, long nextId, int[] food, List<SavedCreature> creatures) {
    static final String FORMAT = "omnius-survival-world";
    static final int VERSION = 1;

    private static final Gson GSON = new Gson();

    /** A creature with the documents of its genome and of what its brain remembers. */
    record SavedCreature(long id, int generation, int x, int y, Direction direction, double energy, JsonObject genome,
            JsonObject brain) {
        static SavedCreature of(Creature creature) {
            return new SavedCreature(creature.id(), creature.generation(), creature.x(), creature.y(),
                    creature.direction(), creature.energy(), document(creature.genome().toJson()),
                    document(creature.brain().stateToJson()));
        }

        Creature restore() {
            Brain restored = Brain.of(Genome.fromJson(genome.toString()), brain.toString());
            return new Creature(id, generation, restored, x, y, direction, energy);
        }
    }

    /** Turns a document of the library into a part of this one. */
    static JsonObject document(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    String toJson() {
        return GSON.toJson(this);
    }

    static WorldSave fromJson(String json) {
        JsonElement save;
        try {
            save = JsonParser.parseString(json);
        } catch (JsonParseException e) {
            throw new SaveFormatException("this is not a saved world: " + e.getMessage(), e);
        }
        if (!save.isJsonObject() || !new JsonPrimitive(FORMAT).equals(save.getAsJsonObject().get("format"))) {
            throw new SaveFormatException("this is not a saved world");
        }
        int version = save.getAsJsonObject().get("version").getAsInt();
        if (version != VERSION) {
            throw new SaveFormatException("this saved world has version " + version + ", but only version " + VERSION
                    + " can be loaded");
        }
        return GSON.fromJson(save, WorldSave.class);
    }
}
