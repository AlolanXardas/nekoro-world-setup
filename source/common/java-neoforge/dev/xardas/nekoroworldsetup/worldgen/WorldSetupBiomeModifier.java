package dev.xardas.nekoroworldsetup.worldgen;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

import dev.xardas.nekoroworldsetup.Snow;
import dev.xardas.nekoroworldsetup.WsConfig;

/**
 * One biome modifier (data/nekoroworldsetup/neoforge/biome_modifier/config.json) that reads worldgen.json
 * and removes ores, geodes, lava lakes, lava springs and carvers from every biome, vanilla and modded;
 * it also gives the permafrost climate of snow.json.
 */
public final class WorldSetupBiomeModifier implements BiomeModifier {
    public static final WorldSetupBiomeModifier INSTANCE = new WorldSetupBiomeModifier();
    public static final MapCodec<WorldSetupBiomeModifier> CODEC = MapCodec.unit(INSTANCE);

    private WorldSetupBiomeModifier() { }

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase == Phase.MODIFY) {
            permafrost(biome, builder);
            return;
        }
        if (phase != Phase.REMOVE) return;
        WsConfig.Worldgen cfg = WsConfig.get().worldgen;
        BiomeGenerationSettingsBuilder generation = builder.getGenerationSettings();
        // frozen worlds have no waterfalls: the water springs in rock walls never froze
        boolean frozen = WsConfig.get().snow.freezeAllWater && biome.unwrapKey().map(key -> Snow.permafrost(
                tag -> biome.is(TagKey.create(Registries.BIOME, tag)), key.location())).orElse(false);
        if (cfg.removeOres || cfg.removeLavaLakes || cfg.removeLavaSprings || cfg.removeGeodes || frozen) {
            for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
                generation.getFeatures(step).removeIf(feature -> BiomeCleanup.shouldRemove(cfg, step, feature)
                        || frozen && BiomeCleanup.isWaterSpring(feature));
            }
        }
        if (cfg.removeCarvers) {
            for (GenerationStep.Carving step : GenerationStep.Carving.values()) {
                generation.getCarvers(step).clear();
            }
        }
    }

    /** snow.json "permafrost": a cold climate, synced to clients with the biome registry. */
    private static void permafrost(Holder<Biome> biome, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        var key = biome.unwrapKey();
        if (key.isEmpty()) return;
        boolean cold = Snow.permafrost(tag -> biome.is(TagKey.create(Registries.BIOME, tag)), key.get().location());
        if (!cold) return;
        WsConfig.Snow cfg = WsConfig.get().snow;
        var climate = builder.getClimateSettings();
        climate.setTemperature(cfg.permafrostTemperature);
        climate.setTemperatureModifier(Biome.TemperatureModifier.NONE);
        if (cfg.permafrostPrecipitation) climate.setHasPrecipitation(true);
    }

    @Override
    public MapCodec<? extends BiomeModifier> codec() {
        return CODEC;
    }
}
