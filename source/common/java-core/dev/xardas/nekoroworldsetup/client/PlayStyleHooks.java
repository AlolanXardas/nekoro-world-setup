package dev.xardas.nekoroworldsetup.client;

import java.util.List;
import java.util.function.Function;

import dev.xardas.nekoroworldsetup.PlayStyles;
import dev.xardas.nekoroworldsetup.WsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Where the play style screen comes in: after the vanilla first-start screens (the narrator question) and from a
 * square button next to Singleplayer. Only with playstyles.json enabled and Nekoro Library installed (the screen is
 * drawn with its buttons); this class itself does not touch the library.
 */
public final class PlayStyleHooks {
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath("nekoroworldsetup", "icon/play_style");
    private static final int SIZE = 20, ICON_SIZE = 16;

    private PlayStyleHooks() { }

    private static boolean libraryPresent() {
        return PlayStyleHooks.class.getClassLoader().getResource("dev/xardas/nekorolibrary/client/FlatButton.class") != null;
    }

    private static boolean on() {
        return WsConfig.get().playStyles.enabled && libraryPresent();
    }

    /** Minecraft.addInitialScreens: each entry builds a screen that runs the given action when it is done. */
    public static void addInitialScreen(List<Function<Runnable, Screen>> screens) {
        PlayStyles styles = WsConfig.get().playStyles;
        if (on() && styles.askEveryStart) screens.add(PlayStyleScreen::new);
    }

    /** TitleScreen.init: the button right of Singleplayer, or of the next free row if something is there already. */
    public static AbstractWidget titleButton(Screen title, List<? extends GuiEventListener> children) {
        if (!on()) return null;
        AbstractWidget single = null;
        for (GuiEventListener c : children) {
            if (c instanceof Button b && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals("menu.singleplayer")) {
                single = b;
            }
        }
        if (single == null) return null;
        int x = single.getX() + single.getWidth() + 4, y = single.getY();
        for (int i = 0; i < 5 && taken(children, x, y); i++) y += 24;
        if (taken(children, x, y)) return null;

        Component text = Component.translatable("nekoroworldsetup.playstyle.button");
        SpriteIconButton button = SpriteIconButton.builder(text,
                b -> Minecraft.getInstance().setScreen(new PlayStyleScreen(() -> Minecraft.getInstance().setScreen(title))), true)
                .width(SIZE).sprite(ICON, ICON_SIZE, ICON_SIZE).build();
        button.setPosition(x, y);
        button.setTooltip(Tooltip.create(text));
        return button;
    }

    private static boolean taken(List<? extends GuiEventListener> children, int x, int y) {
        for (GuiEventListener c : children) {
            if (c instanceof AbstractWidget w && w.getX() < x + SIZE && x < w.getX() + w.getWidth()
                    && w.getY() < y + SIZE && y < w.getY() + w.getHeight()) return true;
        }
        return false;
    }
}
