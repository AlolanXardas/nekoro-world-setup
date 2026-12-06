package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.WorldData;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.Permafrost;

/**
 * Reads the permafrost game rule as soon as the server has its world data: Fabric runs its biome modifications at
 * the end of this constructor and NeoForge right after it, and both need to know.
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerPermafrostMixin {
    @Shadow @Final protected WorldData worldData;

    @Inject(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/server/MinecraftServer;worldData:Lnet/minecraft/world/level/storage/WorldData;",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void nekoroworldsetup$permafrost(CallbackInfo ci) {
        Permafrost.onServerCreated(worldData);
    }
}
