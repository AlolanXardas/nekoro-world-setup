package dev.xardas.nekoroworldsetup.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;

import dev.xardas.nekorolibrary.client.FlatButton;
import dev.xardas.nekoroworldsetup.PlayStyles;
import dev.xardas.nekoroworldsetup.PlayStyles.Pick;
import dev.xardas.nekoroworldsetup.PlayStyles.Question;
import dev.xardas.nekoroworldsetup.WsConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The play style questions (playstyles.json), at game start and from the title screen button. The answers are a
 * draft: ✔ saves them, ← / X / Escape keep the old ones. The "ask at every start" switch is saved at once.
 * The Custom button switches between the simple questions and single settings. Needs Nekoro Library (FlatButton).
 */
public class PlayStyleScreen extends Screen {
    private static final int W = 400, PAD = 8, SQ = 16, ROW = 16, GAP = 2, SWITCH_W = 28;

    private record Label(Component text, int x, int y, int color) { }

    private final Runnable next;
    private final PlayStyles styles;
    private final Map<String, List<String>> draft = new LinkedHashMap<>();
    private final List<Label> labels = new ArrayList<>();
    private String mode;
    private boolean ask;
    private List<FormattedCharSequence> note = List.of();
    private int top, boxH;

    public PlayStyleScreen(Runnable next) {
        super(Component.translatable("nekoroworldsetup.playstyle.title"));
        this.next = next;
        this.styles = WsConfig.get().playStyles;
        this.mode = styles.mode.equals(PlayStyles.ADVANCED) ? PlayStyles.ADVANCED : PlayStyles.SIMPLE;
        this.ask = styles.askEveryStart;
        for (Question q : styles.questions) draft.put(q.id(), styles.answer(q));
    }

    private List<Question> shown(boolean switches) {
        List<Question> out = new ArrayList<>();
        for (Question q : styles.questions) {
            if (q.shownIn(mode) && (q.pick() == Pick.SWITCH) == switches) out.add(q);
        }
        return out;
    }

    @Override
    protected void init() {
        labels.clear();
        int inner = W - 2 * PAD;
        List<Question> rows = shown(false), switches = shown(true);
        note = font.split(Component.translatable("nekoroworldsetup.playstyle.note"), inner);
        int switchRows = (switches.size() + 1) / 2;
        boxH = PAD + SQ + 8 + rows.size() * (10 + ROW + 6) + switchRows * (ROW + GAP) + (switchRows > 0 ? 6 : 0)
                + note.size() * 10 + PAD;
        top = Math.max(4, (height - boxH) / 2);
        int left = (width - W) / 2, right = left + W - PAD, rowY = top + PAD;

        // the square buttons in one row at the top right: X, Cancel, Apply, Custom, then the start switch
        addRenderableWidget(FlatButton.close(FlatButton.fromRight(right, 0, SQ), rowY, SQ,
                Component.translatable("nekoroworldsetup.playstyle.close"), b -> onClose()));
        addRenderableWidget(FlatButton.symbol(FlatButton.fromRight(right, 1, SQ), rowY, SQ, "←",
                Component.translatable("nekoroworldsetup.playstyle.cancel"), b -> onClose()));
        addRenderableWidget(FlatButton.symbol(FlatButton.fromRight(right, 2, SQ), rowY, SQ, "✔",
                Component.translatable("nekoroworldsetup.playstyle.apply"), b -> apply()));
        FlatButton custom = FlatButton.symbol(FlatButton.fromRight(right, 3, SQ), rowY, SQ, "⚙",
                Component.translatable("nekoroworldsetup.playstyle.custom"), b -> {
                    mode = mode.equals(PlayStyles.ADVANCED) ? PlayStyles.SIMPLE : PlayStyles.ADVANCED;
                    rebuildWidgets();
                });
        custom.selected = mode.equals(PlayStyles.ADVANCED);
        addRenderableWidget(custom);
        FlatButton askButton = FlatButton.icon(FlatButton.fromRight(right, 4, SQ), rowY, SQ,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.REPEATER), askText(), b -> {
            ask = !ask;
            b.selected = ask;
            b.setText(askText());
            PlayStyles.saveAsk(ask);
        });
        askButton.selected = ask;
        addRenderableWidget(askButton);

        int y = rowY + SQ + 8;
        for (Question q : rows) {
            labels.add(new Label(name(q), left + PAD, y, 0xC0C0C0));
            y += 10;
            int n = q.options().size(), w = (inner - (n - 1) * GAP) / n;
            for (int i = 0; i < n; i++) {
                PlayStyles.Option o = q.options().get(i);
                int x = left + PAD + i * (w + GAP);
                FlatButton b = new FlatButton(x, y, i == n - 1 ? left + PAD + inner - x : w, ROW,
                        Component.literal(o.name()), btn -> pick(q, o.id()));
                if (!o.description().isEmpty()) b.setTooltip(Tooltip.create(Component.literal(o.description())));
                b.selected = draft.get(q.id()).contains(o.id());
                addRenderableWidget(b);
            }
            y += ROW + 6;
        }
        // single settings: two columns of "name  [On]"
        int colW = (inner - 8) / 2;
        for (int i = 0; i < switches.size(); i++) {
            Question q = switches.get(i);
            int x = left + PAD + (i % 2) * (colW + 8), sy = y + (i / 2) * (ROW + GAP);
            boolean on = draft.get(q.id()).contains(q.options().get(0).id());
            labels.add(new Label(name(q), x, sy + (ROW - 8) / 2, 0xE0E0E0));
            FlatButton b = new FlatButton(x + colW - SWITCH_W, sy, SWITCH_W, ROW,
                    Component.translatable(on ? "nekoroworldsetup.playstyle.on" : "nekoroworldsetup.playstyle.off"),
                    btn -> pick(q, q.options().get(on ? 1 : 0).id()));
            b.selected = on;
            if (!q.description().isEmpty()) b.setTooltip(Tooltip.create(Component.literal(q.description())));
            addRenderableWidget(b);
        }
    }

    private static Component name(Question q) {
        return Component.literal(q.name());
    }

    private void pick(Question q, String id) {
        List<String> ids = draft.get(q.id());
        if (q.pick() != Pick.MANY) {
            ids.clear();
            ids.add(id);
        } else if (!ids.remove(id)) {
            ids.add(id);
        }
        rebuildWidgets();
    }

    private Component askText() {
        return Component.translatable(ask ? "nekoroworldsetup.playstyle.ask.on" : "nekoroworldsetup.playstyle.ask.off");
    }

    private void apply() {
        // client settings (options.txt, Sodium, shaders) only for options that were not chosen before, so the
        // player's own video settings are not reset at every start
        List<JsonObject> client = new ArrayList<>();
        for (Question q : styles.questions) {
            if (!q.shownIn(mode)) continue;
            boolean counted = !styles.mode.equals(PlayStyles.FILES) && q.shownIn(styles.mode);
            List<String> before = counted ? styles.answer(q) : List.of();
            for (PlayStyles.Option o : q.options()) {
                if (draft.get(q.id()).contains(o.id()) && !before.contains(o.id()) && o.changes().has("client")
                        && o.changes().get("client").isJsonObject()) {
                    client.add(o.changes().getAsJsonObject("client"));
                }
            }
        }
        ClientSettings.apply(client);
        PlayStyles.save(mode, draft, ask);
        next.run();
    }

    @Override
    public void onClose() {
        next.run();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int left = (width - W) / 2;
        FlatButton.box(g, FlatButton.DIALOG, left, top, W, boxH);
        Component heading = mode.equals(PlayStyles.ADVANCED)
                ? Component.translatable("nekoroworldsetup.playstyle.title.custom") : title;
        g.drawString(font, heading, left + PAD, top + PAD + (SQ - 8) / 2, 0xFFFFFF);
        for (Label l : labels) g.drawString(font, l.text, l.x, l.y, l.color);
        int y = top + boxH - PAD - note.size() * 10;
        for (FormattedCharSequence line : note) {
            g.drawString(font, line, left + PAD, y, 0x909090);
            y += 10;
        }
    }
}
