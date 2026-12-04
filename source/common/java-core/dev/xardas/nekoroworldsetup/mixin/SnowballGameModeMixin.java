package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.xardas.nekoroworldsetup.Snow;

/**
 * Sneaking with empty hands on a snow layer gives a snowball (snow.json "sneak_snowball"). Vanilla skips block
 * use when sneaking with empty hands, so this runs before that check.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class SnowballGameModeMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"), cancellable = true)
    private void nekoroworldsetup$snowball(ServerPlayer player, Level level, ItemStack stack, InteractionHand hand,
                                           BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (Snow.takeSnowball(player, level, hand, hit)) cir.setReturnValue(InteractionResult.SUCCESS);
    }
}
