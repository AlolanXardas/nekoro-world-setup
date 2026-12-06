package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.xardas.nekoroworldsetup.TreeFelling;

/** While a tree falls (world.json "tree_felling"), its wood drops at the cut log instead of up in the leaves. */
@Mixin(Block.class)
public abstract class BlockDropMixin {
    @ModifyVariable(method = "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), argsOnly = true)
    private static BlockPos nekoroworldsetup$dropAtCut(BlockPos pos) {
        return TreeFelling.dropPos(pos);
    }
}
