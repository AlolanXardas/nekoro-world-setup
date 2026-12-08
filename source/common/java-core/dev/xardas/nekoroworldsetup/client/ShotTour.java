package dev.xardas.nekoroworldsetup.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.MinecraftServer;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;
import dev.xardas.nekoroworldsetup.Platform;

/**
 * Test tool for a dev client, only with config/Nekoro/WorldSetup/test_tools and shots.txt (never in a normal setup):
 * once a single player world is open, it runs the lines of shots.txt and closes the game at the end.
 * Lines: "cmd <command>" (server console, no slash), "wait <ticks>", "hud on|off",
 * "shot <name> <x> <y> <z> <yaw> <pitch> [ticks]" (teleports all players, waits for the chunks, then saves
 * screenshots/<name>.png), "view <name> <x> <z> <yaw> <pitch> <distance> [ticks]" (the same, looking at the ground
 * at x z from that far away, never from inside a block), "screen <class>" (opens a screen made with a Screen
 * parent constructor, the parent being null, e.g. another mod's menu), "snap <name> [ticks]" (a screenshot where the
 * player is), "inventory", "mouse <x> <y>" (GUI pixels; the real cursor stays), "hover <inventory slot>",
 * "click <x> <y> [mouse button]", "menu <Nekoro menu id>", "eat <item id> ...", "toasts on|off", "key <GLFW code>", "type <text>", "shift on|off" (Nekoro Item Rarity's tooltips as if Shift were
 * held), "call <class> <static method>" (logs the result), "leave" (to the title screen; later lines
 * run without a world), "createworld", "worldtype <preset id>", "tab <index>", "pause" (game menu), "button <translation key>" (clicks
 * that button of the open screen). Lines starting with # are skipped.
 */
public final class ShotTour {
    private static List<String> lines;
    private static int index;
    private static int wait;
    private static String pendingShot;
    private static boolean started;
    /** After "leave": lines run without a world (no cmd, shot or view lines). */
    private static boolean left;
    /** "toasts off": popups (advancements, other mods' hints) are cleared every tick. */
    private static boolean noToasts;
    /** The faked mouse position in GUI pixels, set again every tick (the real cursor moving over the window resets it). */
    private static double[] forcedMouse;

    private ShotTour() { }

    private static void view(MinecraftServer server, double tx, double tz, float yaw, float pitch, double dist) {
        net.minecraft.server.level.ServerLevel level = server.overworld();
        int ty = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(tx), (int) Math.floor(tz));
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        double h = dist * Math.cos(pr);
        double x = tx + Math.sin(yr) * h;
        double z = tz - Math.cos(yr) * h;
        double y = ty + dist * Math.sin(pr);
        // never inside a block
        net.minecraft.core.BlockPos.MutableBlockPos pos = net.minecraft.core.BlockPos.containing(x, y, z).mutable();
        while (!level.getBlockState(pos).isAir() && pos.getY() < level.getMaxBuildHeight()) pos.move(net.minecraft.core.Direction.UP);
        double cy = Math.max(y, pos.getY() + 0.1);
        NekoroWorldSetup.LOGGER.info("Shot tour: view of {} {} {} from {} {} {}", (int) tx, ty, (int) tz, (int) x, (int) cy, (int) z);
        for (net.minecraft.server.level.ServerPlayer player : server.getPlayerList().getPlayers()) {
            player.teleportTo(level, x, cy, z, yaw, pitch);
        }
    }

    /** Moves the game's idea of the mouse (GUI pixels) without moving the real cursor. */
    private static void mouse(Minecraft mc, double x, double y) {
        forcedMouse = new double[] {x, y};
        applyMouse(mc, x, y);
    }

    private static void applyMouse(Minecraft mc, double x, double y) {
        double scale = mc.getWindow().getGuiScale();
        try {
            var xpos = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            var ypos = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(mc.mouseHandler, x * scale);
            ypos.setDouble(mc.mouseHandler, y * scale);
        } catch (ReflectiveOperationException | RuntimeException e) {
            NekoroWorldSetup.LOGGER.warn("Shot tour: cannot move the mouse: {}", e.toString());
        }
    }

    private static int field(Object screen, String name) {
        try {
            var f = net.minecraft.client.gui.screens.inventory.AbstractContainerScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            return f.getInt(screen);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    private static int startupTicks;

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (lines == null) {
            Path dir = Platform.INSTANCE.configDir().resolve("Nekoro/WorldSetup");
            Path file = dir.resolve("shots.txt");
            if (!Files.exists(dir.resolve("test_tools")) || !Files.exists(file)) {
                lines = List.of();
                return;
            }
            try {
                lines = new ArrayList<>(Files.readAllLines(file));
            } catch (IOException e) {
                lines = List.of();
                return;
            }
        }
        if (lines.isEmpty() || index > lines.size()) return;
        if (forcedMouse != null) applyMouse(mc, forcedMouse[0], forcedMouse[1]);
        if (noToasts) mc.getToasts().clear();
        MinecraftServer server = mc.getSingleplayerServer();
        // the play style screen at game start: a screenshot, then it is closed so quick play goes on
        if (!started && startupTicks >= 0 && mc.screen != null && mc.screen.getClass().getSimpleName().equals("PlayStyleScreen")) {
            if (++startupTicks == 40) {
                Screenshot.grab(mc.gameDirectory, "playstyle_startup.png", mc.getMainRenderTarget(),
                        msg -> NekoroWorldSetup.LOGGER.info("Shot tour: playstyle_startup saved"));
            } else if (startupTicks == 60) {
                startupTicks = -1;
                mc.screen.onClose();
            }
            return;
        }
        // the tour starts in a world; after "leave" it goes on in the title screens
        if (!started && (mc.level == null || mc.player == null || server == null || mc.screen != null)) return;
        if (started && mc.level == null && !left) return;
        if (!started) {
            started = true;
            wait = 100;
            NekoroWorldSetup.LOGGER.info("Shot tour: {} lines", lines.size());
        }
        if (wait > 0) {
            wait--;
            return;
        }
        if (pendingShot != null) {
            String name = pendingShot;
            pendingShot = null;
            Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(),
                    msg -> NekoroWorldSetup.LOGGER.info("Shot tour: {} saved", name));
            return;
        }
        if (index == lines.size()) {
            index++;
            NekoroWorldSetup.LOGGER.info("Shot tour: done");
            mc.stop();
            return;
        }
        String line = lines.get(index++).trim();
        if (line.isEmpty() || line.startsWith("#")) return;
        String[] p = line.split("\\s+");
        switch (p[0]) {
            case "eat" -> {
                // eat <item id> ...: every player eats these, as if finishing them (fills Nekoro Vitals' meals for shots)
                String[] items = java.util.Arrays.copyOfRange(p, 1, p.length);
                server.execute(() -> {
                    for (net.minecraft.server.level.ServerPlayer player : server.getPlayerList().getPlayers()) {
                        for (String id : items) {
                            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(id));
                            // a full player's meals may not count: hungry before each one
                            player.getFoodData().setFoodLevel(0);
                            new net.minecraft.world.item.ItemStack(item).finishUsingItem(player.serverLevel(), player);
                        }
                    }
                });
                wait = 20;
            }
            case "toasts" -> noToasts = "off".equals(p[1]);
            case "menu" -> {
                // menu <id>: opens a Nekoro menu (Nekoro Library), also the container ones (shop, collection)
                try {
                    Class.forName("dev.xardas.nekorolibrary.client.NekoroMenus")
                            .getMethod("open", String.class, net.minecraft.client.gui.screens.Screen.class).invoke(null, p[1], null);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    NekoroWorldSetup.LOGGER.warn("Shot tour: cannot open menu {}: {}", p[1], e.toString());
                }
                wait = 40;
            }
            case "leave" -> {
                // back to the title screen, like the pause menu's button
                left = true;
                mc.level.disconnect();
                mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("Saving")));
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                wait = 60;
            }
            case "createworld" -> {
                net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, new net.minecraft.client.gui.screens.TitleScreen());
                wait = 40;
            }
            case "worldtype" -> {
                // worldtype <preset id>: picks that world type in the open Create World screen
                if (mc.screen instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen) {
                    var ui = screen.getUiState();
                    for (var entry : ui.getNormalPresetList()) {
                        if (entry.preset() != null && entry.preset().is(net.minecraft.resources.ResourceLocation.parse(p[1]))) ui.setWorldType(entry);
                    }
                }
                wait = 10;
            }
            case "tab" -> {
                // tab <index>: selects a tab of the open screen (Create World: 0 Game, 1 World, 2 More)
                try {
                    for (var f : mc.screen.getClass().getDeclaredFields()) {
                        if (!net.minecraft.client.gui.components.tabs.TabNavigationBar.class.isAssignableFrom(f.getType())) continue;
                        f.setAccessible(true);
                        ((net.minecraft.client.gui.components.tabs.TabNavigationBar) f.get(mc.screen)).selectTab(Integer.parseInt(p[1]), false);
                    }
                } catch (ReflectiveOperationException | RuntimeException e) {
                    NekoroWorldSetup.LOGGER.warn("Shot tour: cannot select tab: {}", e.toString());
                }
                wait = 10;
            }
            case "cmd" -> {
                String command = line.substring(4).trim();
                server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
                wait = 5;
            }
            case "wait" -> wait = Integer.parseInt(p[1]);
            case "hud" -> mc.options.hideGui = !"on".equals(p[1]);
            case "shot" -> {
                String tp = String.format("tp @a %s %s %s %s %s", p[2], p[3], p[4], p[5], p[6]);
                server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), tp));
                pendingShot = p[1];
                wait = p.length > 7 ? Integer.parseInt(p[7]) : 200;
            }
            case "view" -> {
                // view <name> <x> <z> <yaw> <pitch> <distance> [ticks]: looks at the ground at x z from that far away
                double tx = Double.parseDouble(p[2]) + 0.5, tz = Double.parseDouble(p[3]) + 0.5;
                float yaw = Float.parseFloat(p[4]), pitch = Float.parseFloat(p[5]);
                double dist = Double.parseDouble(p[6]);
                server.execute(() -> view(server, tx, tz, yaw, pitch, dist));
                pendingShot = p[1];
                wait = p.length > 7 ? Integer.parseInt(p[7]) : 200;
            }
            case "screen" -> {
                try {
                    var constructor = Class.forName(p[1]).getDeclaredConstructor(net.minecraft.client.gui.screens.Screen.class);
                    constructor.setAccessible(true);
                    Object screen = constructor.newInstance((Object) null);
                    mc.setScreen((net.minecraft.client.gui.screens.Screen) screen);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    NekoroWorldSetup.LOGGER.warn("Shot tour: cannot open {}: {}", p[1], e.toString());
                }
                wait = 20;
            }
            case "snap" -> {
                pendingShot = p[1];
                wait = p.length > 2 ? Integer.parseInt(p[2]) : 20;
            }
            case "call" -> {
                // call <class> <static method>: logs what it returns, and the player's permission level
                try {
                    var method = Class.forName(p[1]).getDeclaredMethod(p[2]);
                    method.setAccessible(true);
                    NekoroWorldSetup.LOGGER.info("Shot tour: {}.{} = {} (permission level {})", p[1], p[2], method.invoke(null),
                            mc.player.hasPermissions(4) ? 4 : mc.player.hasPermissions(2) ? 2 : mc.player.hasPermissions(1) ? 1 : 0);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    NekoroWorldSetup.LOGGER.warn("Shot tour: cannot call {}: {}", line, e.toString());
                }
            }
            case "inventory" -> {
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                wait = 10;
            }
            case "mouse" -> {
                mouse(mc, Double.parseDouble(p[1]), Double.parseDouble(p[2]));
                wait = 5;
            }
            case "hover" -> {
                // hover <inventory slot>: points at that slot of the player's inventory in the open container screen
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen) {
                    int wanted = Integer.parseInt(p[1]);
                    for (net.minecraft.world.inventory.Slot slot : screen.getMenu().slots) {
                        if (slot.container != mc.player.getInventory() || slot.getContainerSlot() != wanted) continue;
                        mouse(mc, field(screen, "leftPos") + slot.x + 8, field(screen, "topPos") + slot.y + 8);
                        break;
                    }
                }
                wait = 5;
            }
            case "click" -> {
                if (mc.screen != null) {
                    double x = Double.parseDouble(p[1]), y = Double.parseDouble(p[2]);
                    int button = p.length > 3 ? Integer.parseInt(p[3]) : 0;
                    mouse(mc, x, y);
                    mc.screen.mouseClicked(x, y, button);
                    mc.screen.mouseReleased(x, y, button);
                }
                wait = 10;
            }
            case "drag" -> {
                // drag x1 y1 x2 y2: press, move, release (GUI pixels)
                if (mc.screen != null) {
                    double x1 = Double.parseDouble(p[1]), y1 = Double.parseDouble(p[2]);
                    double x2 = Double.parseDouble(p[3]), y2 = Double.parseDouble(p[4]);
                    mouse(mc, x1, y1);
                    mc.screen.mouseClicked(x1, y1, 0);
                    mc.screen.mouseDragged(x2, y2, 0, x2 - x1, y2 - y1);
                    mouse(mc, x2, y2);
                    mc.screen.mouseReleased(x2, y2, 0);
                }
                wait = 10;
            }
            case "pause" -> {
                // pause: opens the game menu, as Escape does in a world
                mc.pauseGame(false);
                wait = 10;
            }
            case "button" -> {
                // button <translation key>: clicks the button of the open screen with that text (e.g. menu.options)
                if (mc.screen != null) {
                    for (var child : mc.screen.children()) {
                        if (child instanceof net.minecraft.client.gui.components.AbstractWidget w
                                && w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                                && t.getKey().equals(p[1])) {
                            double x = w.getX() + w.getWidth() / 2.0, y = w.getY() + w.getHeight() / 2.0;
                            mc.screen.mouseClicked(x, y, 0);
                            mc.screen.mouseReleased(x, y, 0);
                            break;
                        }
                    }
                }
                wait = 10;
            }
            case "key" -> {
                if (mc.screen != null) mc.screen.keyPressed(Integer.parseInt(p[1]), 0, 0);
                wait = 10;
            }
            case "type" -> {
                if (mc.screen != null) for (char c : line.substring(5).toCharArray()) mc.screen.charTyped(c, 0);
                wait = 5;
            }
            case "shift" -> {
                // shift on|off: Nekoro Item Rarity's tooltips act as if Shift were held (a real key cannot be faked)
                boolean on = "on".equals(p[1]);
                try {
                    Class.forName("dev.xardas.nekoroitemrarity.Hooks").getMethod("setShift", java.util.function.BooleanSupplier.class)
                            .invoke(null, (java.util.function.BooleanSupplier) () -> on);
                } catch (ReflectiveOperationException | RuntimeException e) {
                    NekoroWorldSetup.LOGGER.warn("Shot tour: no Item Rarity shift: {}", e.toString());
                }
            }
            default -> NekoroWorldSetup.LOGGER.warn("Shot tour: unknown line \"{}\"", line);
        }
    }
}
