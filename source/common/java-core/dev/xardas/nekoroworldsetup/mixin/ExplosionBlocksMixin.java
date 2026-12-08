package dev.xardas.nekoroworldsetup.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.WsConfig;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;

/**
 * world.json "explosions_break_blocks": false empties the list of blocks to destroy before the server breaks them.
 * The list also decides where fire starts and is sent to the clients afterwards, so nothing breaks there either.
 */
@Mixin(Explosion.class)
public abstract class ExplosionBlocksMixin {
    @Shadow @Final private Level level;

    @Inject(method = "finalizeExplosion", at = @At("HEAD"))
    private void nekoroworldsetup$keepBlocks(boolean spawnParticles, CallbackInfo ci) {
        if (!level.isClientSide() && !WsConfig.get().world.explosionsBreakBlocks) {
            ((Explosion) (Object) this).getToBlow().clear();
        }
    }
}
