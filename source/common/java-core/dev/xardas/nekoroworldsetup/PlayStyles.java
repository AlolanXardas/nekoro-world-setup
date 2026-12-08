package dev.xardas.nekoroworldsetup;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Play style (playstyles.json): a screen at game start asks a few questions, and the answers change the other config
 * files of this mod. The files themselves stay as they are: the chosen options' values are laid over them when they
 * are read. Two views: "simple" (a few general questions) and "advanced" (the Custom button: single settings).
 */
public final class PlayStyles {
    public record Option(String id, String name, String description, JsonObject changes) { }

    public enum Pick { ONE, MANY, SWITCH }

    /** ONE = exactly one option, MANY = any of them, SWITCH = two options shown as one On/Off button (first = On). */
    public record Question(String id, String name, String description, Pick pick, String view, List<Option> options) {
        /** view "simple", "advanced" or "both" */
        public boolean shownIn(String mode) {
            return view.equals("both") || view.equals(mode);
        }
    }

    public static final String SIMPLE = "simple", ADVANCED = "advanced", FILES = "files";

    public final boolean enabled;
    public final boolean askEveryStart;
    /** simple / advanced: which questions count; files: the answers are ignored, the files are used as they are */
    public final String mode;
    /** question id -> chosen option ids */
    public final Map<String, List<String>> chosen = new LinkedHashMap<>();
    public final List<Question> questions = new ArrayList<>();

    private PlayStyles(JsonObject o) {
        enabled = JsonFile.bool(o, "enabled", false);
        askEveryStart = JsonFile.bool(o, "ask_every_start", true);
        String m = JsonFile.string(o, "mode", SIMPLE);
        mode = m.equals(ADVANCED) || m.equals(FILES) ? m : SIMPLE;
        JsonObject c = JsonFile.obj(o, "chosen");
        for (String key : c.keySet()) chosen.put(key, JsonFile.strings(c, key));
        for (JsonObject q : JsonFile.objects(o, "questions")) {
            List<Option> options = new ArrayList<>();
            for (JsonObject op : JsonFile.objects(q, "options")) {
                String id = JsonFile.string(op, "id", "");
                if (id.isEmpty()) continue;
                options.add(new Option(id, JsonFile.string(op, "name", id), JsonFile.string(op, "description", ""),
                        JsonFile.obj(op, "changes")));
            }
            String id = JsonFile.string(q, "id", "");
            Pick pick = switch (JsonFile.string(q, "pick", "one")) {
                case "many" -> Pick.MANY;
                case "switch" -> Pick.SWITCH;
                default -> Pick.ONE;
            };
            if (id.isEmpty() || options.isEmpty() || (pick == Pick.SWITCH && options.size() != 2)) {
                NekoroWorldSetup.LOGGER.warn("Skipping question \"{}\" in playstyles.json: it needs an id and options (a switch exactly two)", id);
                continue;
            }
            questions.add(new Question(id, JsonFile.string(q, "name", id), JsonFile.string(q, "description", ""), pick,
                    JsonFile.string(q, "view", "both"), options));
        }
    }

    static PlayStyles read(Path dir) {
        return new PlayStyles(JsonFile.read(file(dir), DEFAULT));
    }

    private static Path file(Path dir) {
        return dir.resolve("playstyles.json");
    }

    /** The chosen options of a question; a pick-one question or switch without an answer has its first option. */
    public List<String> answer(Question q) {
        List<String> ids = new ArrayList<>(chosen.getOrDefault(q.id, List.of()));
        ids.removeIf(id -> q.options.stream().noneMatch(o -> o.id.equals(id)));
        if (q.pick != Pick.MANY) {
            if (ids.isEmpty()) ids.add(q.options.get(0).id);
            if (ids.size() > 1) ids.subList(1, ids.size()).clear();
        }
        return ids;
    }

    /** The config file (start.json is "start") with the chosen options' changes laid over it, in the file's order. */
    JsonObject apply(String fileKey, JsonObject base) {
        if (mode.equals(FILES)) return base;
        JsonObject out = null;
        for (Question q : questions) {
            if (!q.shownIn(mode)) continue;
            List<String> answer = answer(q);
            for (Option o : q.options) {
                if (!answer.contains(o.id) || !o.changes.has(fileKey) || !o.changes.get(fileKey).isJsonObject()) continue;
                if (out == null) out = base.deepCopy();
                merge(out, o.changes.getAsJsonObject(fileKey));
            }
        }
        return out == null ? base : out;
    }

    /**
     * Objects are merged key by key; anything else (lists too) replaces the value. "mobs+": [...] adds to the list
     * "mobs", "mobs-": [...] takes out of it.
     */
    private static void merge(JsonObject into, JsonObject changes) {
        for (Map.Entry<String, JsonElement> e : changes.entrySet()) {
            String key = e.getKey();
            if ((key.endsWith("+") || key.endsWith("-")) && e.getValue().isJsonArray()) {
                String list = key.substring(0, key.length() - 1);
                JsonArray a = into.has(list) && into.get(list).isJsonArray() ? into.getAsJsonArray(list) : new JsonArray();
                for (JsonElement v : e.getValue().getAsJsonArray()) {
                    a.remove(v);
                    if (key.endsWith("+")) a.add(v.deepCopy());
                }
                into.add(list, a);
                continue;
            }
            JsonElement old = into.get(key);
            if (old != null && old.isJsonObject() && e.getValue().isJsonObject()) {
                merge(old.getAsJsonObject(), e.getValue().getAsJsonObject());
            } else {
                into.add(key, e.getValue().deepCopy());
            }
        }
    }

    /** Saves the answers (only these values change in the file, comments stay) and reads the configs again. */
    public static void save(String mode, Map<String, List<String>> chosen, boolean askEveryStart) {
        JsonObject c = new JsonObject();
        chosen.forEach((q, ids) -> {
            JsonArray a = new JsonArray();
            ids.forEach(a::add);
            c.add(q, a);
        });
        String answers = c.toString().replace(",", ", ").replace(":", ": ");
        edit(text -> set(set(set(text, "mode", "\"" + mode + "\""), "chosen", answers),
                "ask_every_start", Boolean.toString(askEveryStart)));
    }

    public static void saveAsk(boolean askEveryStart) {
        edit(text -> set(text, "ask_every_start", Boolean.toString(askEveryStart)));
    }

    private static void edit(UnaryOperator<String> change) {
        Path file = file(WsConfig.dir());
        try {
            String text = Files.exists(file) ? Files.readString(file, StandardCharsets.UTF_8) : DEFAULT;
            Files.createDirectories(file.getParent());
            Files.writeString(file, change.apply(text), StandardCharsets.UTF_8);
        } catch (Exception e) {
            NekoroWorldSetup.LOGGER.error("Could not save the play style into {}", file, e);
        }
        WsConfig.load();
    }

    /** The first value of this key in the file: true/false, a word in quotes or a flat object ("chosen"). */
    private static final String VALUE = "(true|false|\"[a-z_]*\"|\\{[^{}]*\\})";

    private static String set(String text, String key, String value) {
        Matcher m = Pattern.compile("(\"" + key + "\"\\s*:\\s*)" + VALUE).matcher(text);
        if (m.find()) return text.substring(0, m.start(2)) + value + text.substring(m.end(2));
        int brace = text.indexOf('{');
        return text.substring(0, brace + 1) + "\n  \"" + key + "\": " + value + "," + text.substring(brace + 1);
    }

    private static final String DEFAULT = """
            // Nekoro World Setup: play style. When enabled, a screen at game start asks the questions below, and the
            // answers change the other files of this folder. A square button next to Singleplayer on the title screen
            // opens it again. Needs Nekoro Library. Off by default.
            {
              "enabled": false,
              // show the screen at every game start (the screen has a switch for it)
              "ask_every_start": true,
              // "simple": the questions of the simple view count; "advanced": those of the Custom view;
              // "files": the answers are ignored and the files of this folder are used exactly as they are
              "mode": "simple",
              // the answers: question id -> chosen option ids. On a dedicated server write them here by hand.
              "chosen": {"mobs": ["every_mob"], "start": [], "keep_inventory": ["off"]},
              // Each question: an id, the name shown, a description (shown when pointing at it), "view": "simple",
              // "advanced" (the Custom view) or "both", "pick": "one" (exactly one option), "many" (any of them) or
              // "switch" (two options as one On/Off button, the first is On), and options with an id, a name, a
              // description and "changes": per file (start, world, mobs, worldgen, recipes, snow) the values that replace
              // the ones in that file. Objects are changed key by key, lists and other values are replaced whole;
              // "mobs+": [...] adds to a list, "mobs-": [...] takes out of it. The files themselves are never rewritten.
              // Everything works in existing worlds too (game rules when the world starts next), except worldgen
              // changes, which only reach parts of the world generated afterwards.
              // In mobs.json lists, "@monster", "@creature", "@ambient", "@water_creature" and the other spawn groups
              // mean every mob of that group.
              // "client" changes the player's own game once, when the option is newly chosen (later changes by the
              // player stay): "options" sets lines of options.txt ({"renderDistance": 8, "renderClouds": "\\"fast\\""}),
              // "files" changes files in the config folder: .json key by key, .properties line by line
              // ({"iris.properties": {"enableShaders": "true"}}). Sodium and Iris read their files again at once.
              "questions": [
                {
                  "id": "mobs",
                  "name": "Mobs",
                  "view": "both",
                  "pick": "one",
                  "options": [
                    {
                      "id": "no_monsters",
                      "name": "No monsters",
                      "description": "Animals and other friendly mobs, but no monsters.",
                      "changes": { "mobs": { "enabled": true, "mode": "block", "mobs": ["@monster"] } }
                    },
                    {
                      "id": "every_mob",
                      "name": "Every mob",
                      "description": "Every mob of the game and the mods.",
                      "changes": { "mobs": { "enabled": false } }
                    }
                  ]
                },
                {
                  "id": "start",
                  "name": "New worlds",
                  "view": "simple",
                  "pick": "many",
                  "options": [
                    {
                      "id": "keep_inventory",
                      "name": "Keep inventory",
                      "description": "Items stay with you when you die.",
                      "changes": { "start": { "gamerules": { "enabled": true, "rules": { "keepInventory": true } } } }
                    }
                  ]
                },
                {
                  "id": "keep_inventory",
                  "name": "Keep inventory",
                  "description": "Items stay with you when you die.",
                  "view": "advanced",
                  "pick": "switch",
                  "options": [
                    { "id": "on", "changes": { "start": { "gamerules": { "enabled": true, "rules": { "keepInventory": true } } } } },
                    { "id": "off", "changes": { "start": { "gamerules": { "enabled": true, "rules": { "keepInventory": false } } } } }
                  ]
                }
              ]
            }
            """;
}
