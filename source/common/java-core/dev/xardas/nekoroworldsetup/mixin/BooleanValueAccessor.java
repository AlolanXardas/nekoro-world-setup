package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** GameRules.BooleanValue.create is package-private in vanilla. */
@Mixin(GameRules.BooleanValue.class)
public interface BooleanValueAccessor {
    @Invoker("create")
    static GameRules.Type<GameRules.BooleanValue> nekoroworldsetup$create(boolean value) {
        throw new AssertionError();
    }
}
