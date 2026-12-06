package dev.xardas.nekoroworldsetup.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import dev.xardas.nekoroworldsetup.Snow;

/**
 * A second snow pass when a chunk reaches the spawn step. By then all eight neighbors have placed their features,
 * and those can reach into this chunk after its own freeze_top_layer ran: flower patches and trees near chunk edges
 * were left without snow.
 */
@Mixin(ChunkStatusTasks.class)
public abstract class ChunkSpawnSnowMixin {
    @WrapOperation(method = "generateSpawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;spawnOriginalMobs(Lnet/minecraft/server/level/WorldGenRegion;)V"))
    private static void nekoroworldsetup$snow(ChunkGenerator generator, WorldGenRegion region, Operation<Void> original) {
        Snow.afterNeighborFeatures(region);
        original.call(generator, region);
    }
}
