package dev.xardas.nekoroworldsetup.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.SpacerElement;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.xardas.nekoroworldsetup.Permafrost;

/**
 * A "Permafrost" switch under Generate Structures and Bonus Chest in the World tab of Create World. It sets the
 * game rule nekoroPermafrost of the new world (also listed under More > Game Rules), so it combines with any world
 * type. Built like vanilla's switch rows: the label on the left, a 44 px On/Off button on the right, 310 px wide.
 */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
public abstract class CreateWorldTabMixin {
    private static final int WIDTH = 310;
    private static final int BUTTON = 44;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void nekoroworldsetup$permafrost(CreateWorldScreen screen, CallbackInfo ci, @Local GridLayout.RowHelper rows) {
        GameRules.Key<GameRules.BooleanValue> key = Permafrost.key();
        if (key == null) return;
        WorldCreationUiState state = screen.getUiState();
        CycleButton<Boolean> button = CycleButton.onOffBuilder(state.getGameRules().getBoolean(key))
                .displayOnlyValue()
                .create(0, 0, BUTTON, 20, Component.translatable("nekoroworldsetup.create_world.permafrost"),
                        (b, on) -> {
                            GameRules rules = state.getGameRules().copy();
                            rules.getRule(key).set(on, null);
                            state.setGameRules(rules);
                        });
        button.setTooltip(Tooltip.create(Component.translatable("nekoroworldsetup.create_world.permafrost.info")));
        // the Game Rules screen may change the rule too
        state.addListener(s -> button.setValue(s.getGameRules().getBoolean(key)));

        GridLayout row = new GridLayout();
        row.addChild(SpacerElement.width(WIDTH - BUTTON), 0, 0);
        row.addChild(new StringWidget(Component.translatable("nekoroworldsetup.create_world.permafrost"), Minecraft.getInstance().font)
                .alignLeft(), 0, 0, row.newCellSettings().alignVerticallyMiddle());
        row.addChild(button, 0, 1);
        // both columns like vanilla's switch rows (one column pushed Customize to the right), 4 px closer like them
        rows.addChild(row, 2, rows.newCellSettings().paddingTop(-4));
    }
}
