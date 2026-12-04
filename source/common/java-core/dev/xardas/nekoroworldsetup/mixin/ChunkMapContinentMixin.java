package dev.xardas.nekoroworldsetup.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;
import dev.xardas.nekoroworldsetup.worldgen.Continent;

/** A world created with the "Continent" world type uses the noise settings nekoroworldsetup:continent. */
@Mixin(ChunkMap.class)
public abstract class ChunkMapContinentMixin {
    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/RandomState;create(Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/core/HolderGetter;J)Lnet/minecraft/world/level/levelgen/RandomState;"))
    private RandomState nekoroWorldSetup$continent(NoiseGeneratorSettings settings, HolderGetter<NormalNoise.NoiseParameters> noises,
                                                   long seed, Operation<RandomState> original,
                                                   @Local(argsOnly = true) ServerLevel level) {
        ResourceLocation id = level.registryAccess().registryOrThrow(Registries.NOISE_SETTINGS).getKey(settings);
        boolean continent = id != null && id.getNamespace().equals(NekoroWorldSetup.MOD_ID) && id.getPath().equals("continent");
        return Continent.withPreset(continent, () -> original.call(settings, noises, seed));
    }
}
