package dev.xardas.nekoroworldsetup;

import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.storage.WorldData;

import dev.xardas.nekoroworldsetup.mixin.BooleanValueAccessor;
import dev.xardas.nekoroworldsetup.mixin.GameRulesAccessor;

/**
 * Permafrost for one world: the game rule nekoroPermafrost, switched in Create World (World tab) or with /gamerule
 * and a restart. snow.json "permafrost" turns it on for every world. The biome climate is set by the biome modifier
 * of each loader when the server starts, so the rule is read once, when the server is built (MinecraftServer
 * constructor, before NeoForge and Fabric run their biome modifiers).
 */
public final class Permafrost {
    public static final String RULE = "nekoroPermafrost";
    private static GameRules.Key<GameRules.BooleanValue> key;
    private static volatile boolean world;

    private Permafrost() { }

    /** Called once by each loader's entry point, before any world exists. */
    public static void registerGameRule() {
        if (key == null) key = GameRulesAccessor.nekoroworldsetup$register(RULE, GameRules.Category.MISC, BooleanValueAccessor.nekoroworldsetup$create(false));
    }

    public static GameRules.Key<GameRules.BooleanValue> key() {
        return key;
    }

    /** MinecraftServerPermafrostMixin: the world that is starting now. */
    public static void onServerCreated(WorldData data) {
        world = key != null && data.getGameRules().getBoolean(key);
        if (world) NekoroWorldSetup.LOGGER.info("Permafrost is on for this world (game rule {})", RULE);
    }

    /** Permafrost for the running world: snow.json or the world's game rule. */
    public static boolean enabled() {
        return world || WsConfig.get().snow.permafrost;
    }
}
