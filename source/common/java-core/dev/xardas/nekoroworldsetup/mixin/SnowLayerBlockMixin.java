package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.Snow;

/** Snow layers melt in warm biomes (snow.json "melting"). */
@Mixin(SnowLayerBlock.class)
public abstract class SnowLayerBlockMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void nekoroworldsetup$melt(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (Snow.meltsInWarmBiome(level, pos)) {
            Snow.meltLayer(level, pos, state);
            ci.cancel();
        }
    }

    /** Snow stays on every kind of leaves (on_leaves), also those with a lower collision box like Dynamic Trees. */
    @Inject(method = "canSurvive", at = @At("RETURN"), cancellable = true)
    private void nekoroworldsetup$leaves(BlockState state, LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && Snow.holdsSnow(level.getBlockState(pos.below()))) cir.setReturnValue(true);
    }
}
