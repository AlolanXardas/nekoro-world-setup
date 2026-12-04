package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.Snow;

/** Snow under trees and snow piling up while it snows (snow.json). */
@Mixin(ServerLevel.class)
public abstract class SnowServerLevelMixin {
    @Inject(method = "tickPrecipitation", at = @At("TAIL"))
    private void nekoroworldsetup$snow(BlockPos column, CallbackInfo ci) {
        Snow.afterPrecipitationTick((ServerLevel) (Object) this, column);
    }
}
