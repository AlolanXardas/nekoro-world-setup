package dev.xardas.nekoroworldsetup.mixin;

import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** GameRules.register is private in vanilla; the permafrost game rule needs it on both loaders. */
@Mixin(GameRules.class)
public interface GameRulesAccessor {
    @Invoker("register")
    static <T extends GameRules.Value<T>> GameRules.Key<T> nekoroworldsetup$register(String name, GameRules.Category category, GameRules.Type<T> type) {
        throw new AssertionError();
    }
}
