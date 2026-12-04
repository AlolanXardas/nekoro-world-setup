package dev.xardas.nekoroworldsetup.mixin;

import java.util.Set;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.DensityFunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.worldgen.Continent;

/**
 * Biome size (worldgen.json "biome_size", and smaller zones on a continent): the temperature and vegetation (humidity) noises of the overworld are
 * written inline in its noise router as shifted_noise; they are sampled at x * climate_scale, z * climate_scale.
 */
@Mixin(targets = "net.minecraft.world.level.levelgen.DensityFunctions$ShiftedNoise")
public abstract class ShiftedNoiseMixin {
    @Unique
    private static final Set<ResourceLocation> NEKORO_WORLD_SETUP$CLIMATE = Set.of(
            ResourceLocation.withDefaultNamespace("temperature"), ResourceLocation.withDefaultNamespace("vegetation"),
            ResourceLocation.withDefaultNamespace("temperature_large"), ResourceLocation.withDefaultNamespace("vegetation_large"));

    @Shadow
    public abstract DensityFunction.NoiseHolder noise();

    @Inject(method = "mapAll", at = @At("HEAD"), cancellable = true)
    private void nekoroWorldSetup$climate(DensityFunction.Visitor visitor, CallbackInfoReturnable<DensityFunction> cir) {
        if (Continent.MAPPING.get()) return;
        double scale = Continent.climateScale();
        boolean gradient = Continent.gradient();
        if (scale == 1.0 && !gradient) return;
        noise().noiseData().unwrapKey().ifPresent(key -> {
            if (!NEKORO_WORLD_SETUP$CLIMATE.contains(key.location())) return;
            boolean temperature = key.location().getPath().startsWith("temperature");
            if (scale == 1.0 && !(gradient && temperature)) return;
            Continent.MAPPING.set(true);
            try {
                DensityFunction mapped = ((DensityFunction) this).mapAll(visitor);
                if (scale != 1.0) mapped = new Continent.ScaleXZ(mapped, scale);
                if (gradient && temperature) mapped = Continent.Gradient.of(mapped);
                cir.setReturnValue(visitor.apply(mapped));
            } finally {
                Continent.MAPPING.set(false);
            }
        });
    }
}
