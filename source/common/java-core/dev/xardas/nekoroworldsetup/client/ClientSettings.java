package dev.xardas.nekoroworldsetup.client;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;
import net.minecraft.client.Minecraft;

/**
 * The "client" part of a play style option, applied once when the option is newly chosen (so the player's own
 * changes made later stay): "options" sets lines of options.txt, "files" changes files in the config folder
 * (.json files key by key, .properties files line by line). Sodium and Iris read their files again at once.
 */
public final class ClientSettings {
    private ClientSettings() { }

    public static void apply(List<JsonObject> changes) {
        if (changes.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Path config = mc.gameDirectory.toPath().resolve("config");
        boolean options = false;
        for (JsonObject c : changes) {
            if (c.has("options") && c.get("options").isJsonObject()) {
                setOptions(mc.gameDirectory.toPath().resolve("options.txt"), c.getAsJsonObject("options"));
                options = true;
            }
            if (c.has("files") && c.get("files").isJsonObject()) {
                for (Map.Entry<String, JsonElement> f : c.getAsJsonObject("files").entrySet()) {
                    if (!f.getValue().isJsonObject() || f.getKey().contains("..")) continue;
                    Path file = config.resolve(f.getKey());
                    if (f.getKey().endsWith(".properties")) setProperties(file, f.getValue().getAsJsonObject());
                    else setJson(file, f.getValue().getAsJsonObject());
                }
            }
        }
        for (JsonObject c : changes) {
            if (c.has("autoconfig") && c.get("autoconfig").isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : c.getAsJsonObject("autoconfig").entrySet()) {
                    if (e.getValue().isJsonObject()) dev.xardas.nekoroworldsetup.OtherConfigs.setAutoConfig(e.getKey(), e.getValue().getAsJsonObject());
                }
            }
        }
        if (options) {
            mc.options.load();
            mc.options.save();
            mc.getWindow().setFramerateLimit(mc.options.framerateLimit().get());
            mc.getWindow().updateVsync(mc.options.enableVsync().get());
        }
        reloadSodium();
        reloadIris();
    }

    /** options.txt lines are "key:value"; strings keep the quotes written in the config ("\"fast\""). */
    private static void setOptions(Path file, JsonObject values) {
        try {
            List<String> lines = Files.exists(file) ? new ArrayList<>(Files.readAllLines(file, StandardCharsets.UTF_8)) : new ArrayList<>();
            for (Map.Entry<String, JsonElement> e : values.entrySet()) {
                String line = e.getKey() + ":" + e.getValue().getAsString();
                boolean found = false;
                for (int i = 0; i < lines.size(); i++) {
                    if (lines.get(i).startsWith(e.getKey() + ":")) {
                        lines.set(i, line);
                        found = true;
                    }
                }
                if (!found) lines.add(line);
            }
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            NekoroWorldSetup.LOGGER.error("Could not change {}", file, ex);
        }
    }

    private static void setProperties(Path file, JsonObject values) {
        try {
            Properties p = new Properties();
            if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file, StandardCharsets.ISO_8859_1)) { p.load(r); }
            for (Map.Entry<String, JsonElement> e : values.entrySet()) p.setProperty(e.getKey(), e.getValue().getAsString());
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.ISO_8859_1)) { p.store(w, null); }
        } catch (Exception ex) {
            NekoroWorldSetup.LOGGER.error("Could not change {}", file, ex);
        }
    }

    private static void setJson(Path file, JsonObject values) {
        try {
            JsonObject o = new JsonObject();
            if (Files.exists(file)) try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                JsonElement e = JsonParser.parseReader(r);
                if (e.isJsonObject()) o = e.getAsJsonObject();
            }
            merge(o, values);
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(o), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            NekoroWorldSetup.LOGGER.error("Could not change {}", file, ex);
        }
    }

    private static void merge(JsonObject into, JsonObject changes) {
        for (Map.Entry<String, JsonElement> e : changes.entrySet()) {
            JsonElement old = into.get(e.getKey());
            if (old != null && old.isJsonObject() && e.getValue().isJsonObject()) merge(old.getAsJsonObject(), e.getValue().getAsJsonObject());
            else into.add(e.getKey(), e.getValue().deepCopy());
        }
    }

    /** Sodium keeps its options in SodiumClientMod.OPTIONS, read once at start. */
    private static void reloadSodium() {
        try {
            Class<?> mod = Class.forName("net.caffeinemc.mods.sodium.client.SodiumClientMod");
            Class<?> opts = Class.forName("net.caffeinemc.mods.sodium.client.gui.SodiumOptions");
            var field = mod.getDeclaredField("OPTIONS");
            field.setAccessible(true);
            field.set(null, opts.getMethod("loadFromDisk").invoke(null));
        } catch (ClassNotFoundException ignored) {
            // no Sodium
        } catch (Throwable t) {
            NekoroWorldSetup.LOGGER.warn("Could not reload the Sodium options; they apply after a restart", t);
        }
    }

    /** Iris reads iris.properties again and loads the shader pack it names, or none. */
    private static void reloadIris() {
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris");
            Object config = iris.getMethod("getIrisConfig").invoke(null);
            config.getClass().getMethod("initialize").invoke(config);
            iris.getMethod("reload").invoke(null);
        } catch (ClassNotFoundException ignored) {
            // no Iris
        } catch (Throwable t) {
            NekoroWorldSetup.LOGGER.warn("Could not reload Iris; the shader setting applies after a restart", t);
        }
    }
}
