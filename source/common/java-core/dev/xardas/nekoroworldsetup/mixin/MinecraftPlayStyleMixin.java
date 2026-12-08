package dev.xardas.nekoroworldsetup.mixin;

import java.util.List;
import java.util.function.Function;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.client.PlayStyleHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The play style screen joins the screens shown once the game has loaded, after the narrator question. */
@Mixin(Minecraft.class)
public abstract class MinecraftPlayStyleMixin {
    @Inject(method = "addInitialScreens", at = @At("TAIL"))
    private void nekoroworldsetup$playStyle(List<Function<Runnable, Screen>> screens, CallbackInfo ci) {
        PlayStyleHooks.addInitialScreen(screens);
    }
}
