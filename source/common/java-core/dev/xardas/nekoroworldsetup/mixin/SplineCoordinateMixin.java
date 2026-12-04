package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.worldgen.Continent;

/**
 * The terrain height splines (overworld offset, factor, jaggedness) take the continentalness as their coordinate and
 * unwrap its holder themselves, so DensityHolderMixin never sees it there. Without this the biomes followed the
 * continent while the land itself kept the vanilla shape: land under ocean biomes and sea under land biomes.
 */
@Mixin(DensityFunctions.Spline.Coordinate.class)
public abstract class SplineCoordinateMixin {
    @Shadow @Final private Holder<DensityFunction> function;

    @Inject(method = "mapAll", at = @At("HEAD"), cancellable = true)
    private void nekoroWorldSetup$continent(DensityFunction.Visitor visitor, CallbackInfoReturnable<DensityFunctions.Spline.Coordinate> cir) {
        function.unwrapKey().ifPresent(key -> {
            DensityFunction shape = Continent.replaceContinents(key.location(), function.value());
            if (shape != null) cir.setReturnValue(new DensityFunctions.Spline.Coordinate(new Holder.Direct<>(shape.mapAll(visitor))));
        });
    }
}
