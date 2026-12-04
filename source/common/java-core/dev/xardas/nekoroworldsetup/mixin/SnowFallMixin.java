package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.xardas.nekoroworldsetup.Snow;

/** Snow layers soften falls (snow.json "fall_damage_per_layer"). */
@Mixin(LivingEntity.class)
public abstract class SnowFallMixin {
    @ModifyVariable(method = "causeFallDamage", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float nekoroworldsetup$snow(float distance) {
        return Snow.fallDistance((LivingEntity) (Object) this, distance);
    }
}
