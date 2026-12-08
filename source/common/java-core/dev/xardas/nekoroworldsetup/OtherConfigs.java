package dev.xardas.nekoroworldsetup;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/** Changes configs of other mods for the play style screen (no client classes, so the test command can use it). */
public final class OtherConfigs {
    private OtherConfigs() { }

    /**
     * A config of another mod made with AutoConfig (Cloth Config), e.g. Fight or Flight: the fields of the loaded
     * config object are set (the mod sees them at once) and AutoConfig saves the file with its comments.
     */
    public static void setAutoConfig(String className, JsonObject values) {
        try {
            Class<?> model = Class.forName(className);
            Class<?> autoConfig = Class.forName("me.shedaniel.autoconfig.AutoConfig");
            Object holder = autoConfig.getMethod("getConfigHolder", Class.class).invoke(null, model);
            Class<?> holderType = Class.forName("me.shedaniel.autoconfig.ConfigHolder");
            Object config = holderType.getMethod("getConfig").invoke(holder);
            for (Map.Entry<String, JsonElement> e : values.entrySet()) {
                java.lang.reflect.Field f = model.getField(e.getKey());
                Class<?> t = f.getType();
                JsonElement v = e.getValue();
                if (t == boolean.class) f.setBoolean(config, v.getAsBoolean());
                else if (t == int.class) f.setInt(config, v.getAsInt());
                else if (t == float.class) f.setFloat(config, v.getAsFloat());
                else if (t == double.class) f.setDouble(config, v.getAsDouble());
                else if (t == String.class) f.set(config, v.getAsString());
                else if (t == String[].class) {
                    List<String> list = new ArrayList<>();
                    v.getAsJsonArray().forEach(x -> list.add(x.getAsString()));
                    f.set(config, list.toArray(new String[0]));
                } else NekoroWorldSetup.LOGGER.warn("Play style: cannot set {} of {} (type {})", e.getKey(), className, t);
            }
            holderType.getMethod("save").invoke(holder);
        } catch (ClassNotFoundException ignored) {
            // the mod is not installed
        } catch (Throwable t) {
            NekoroWorldSetup.LOGGER.warn("Play style: could not change the config {}", className, t);
        }
    }

}
