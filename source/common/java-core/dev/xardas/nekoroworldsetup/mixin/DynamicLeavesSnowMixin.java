package dev.xardas.nekoroworldsetup.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.Snow;

/**
 * Dynamic Trees grows leaves into every block that can be replaced, and a single snow layer can: the snow on a crown
 * kept disappearing as the leaves grew back into it. With on_leaves, snow layers are not a place for new leaves.
 * Only applies when Dynamic Trees is installed.
 */
@Pseudo
@Mixin(targets = "com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock", remap = false)
public abstract class DynamicLeavesSnowMixin {
    @Inject(method = "isLocationSuitableForNewLeaves", at = @At("HEAD"), cancellable = true, require = 0)
    private void nekoroworldsetup$keepSnow(CallbackInfoReturnable<Boolean> cir, @Local(argsOnly = true) LevelAccessor level,
                                           @Local(argsOnly = true) BlockPos pos) {
        if (Snow.keepsSnowFromLeaves() && level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.SnowLayerBlock) cir.setReturnValue(false);
    }
}
