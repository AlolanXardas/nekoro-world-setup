package dev.xardas.nekoroworldsetup.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.client.PlayStyleHooks;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** The square play style button next to Singleplayer. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenPlayStyleMixin extends Screen {
    protected TitleScreenPlayStyleMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void nekoroworldsetup$playStyleButton(CallbackInfo ci) {
        net.minecraft.client.gui.components.AbstractWidget button = PlayStyleHooks.titleButton(this, children());
        if (button != null) addRenderableWidget(button);
    }
}
