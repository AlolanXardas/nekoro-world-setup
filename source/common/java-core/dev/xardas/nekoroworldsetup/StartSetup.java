package dev.xardas.nekoroworldsetup;

import java.util.Map;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Game rules and commands when a world starts or a player joins. */
public final class StartSetup {
    private StartSetup() { }

    public static void onServerStarted(MinecraftServer server) {
        dev.xardas.nekoroworldsetup.worldgen.BiomeCleanup.logSummary();
        WsConfig.Start cfg = WsConfig.get().start;
        SetupData data = SetupData.get(server);
        boolean firstStart = !data.worldSetupDone;
        CommandSourceStack source = server.createCommandSourceStack();

        if (cfg.gamerules) {
            // First start: every rule. Later: only rules whose value in start.json (or a play style answer) changed
            // since this world last got them, so /gamerule changes made in game stay until then. Worlds from
            // before this was kept only remember the current values.
            boolean all = firstStart || cfg.gamerulesEveryStart;
            int set = 0;
            for (Map.Entry<String, String> rule : cfg.rules.entrySet()) {
                boolean changed = data.rulesKnown && !rule.getValue().equals(data.appliedRules.get(rule.getKey()));
                if (all || changed) {
                    run(server, source, "gamerule " + rule.getKey() + " " + rule.getValue());
                    set++;
                }
                data.appliedRules.put(rule.getKey(), rule.getValue());
            }
            data.rulesKnown = true;
            data.setDirty();
            if (set > 0) NekoroWorldSetup.LOGGER.info("Set {} game rules", set);
        }
        if (cfg.commands) {
            for (WsConfig.StartCommand cmd : cfg.commandList) {
                if (cmd.when() == WsConfig.When.SERVER_START || (firstStart && cmd.when() == WsConfig.When.WORLD_CREATED)) {
                    run(server, source, cmd.command());
                }
            }
        }
        if (firstStart) {
            data.worldSetupDone = true;
            data.setDirty();
        }
        // after the start commands, so the wrapping edge wins over a "worldborder" command there
        WorldEdges.applyWorldBorder(server);
    }

    public static void onPlayerJoin(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) return;
        SetupData data = SetupData.get(server);
        // players are remembered even while commands are off, so turning them on later does not
        // treat everyone as new
        boolean firstJoin = data.joined.add(player.getUUID());
        if (firstJoin) data.setDirty();

        WsConfig.Start cfg = WsConfig.get().start;
        if (!cfg.commands) return;
        CommandSourceStack source = player.createCommandSourceStack().withPermission(4);
        for (WsConfig.StartCommand cmd : cfg.commandList) {
            if (cmd.when() == WsConfig.When.PLAYER_JOIN || (firstJoin && cmd.when() == WsConfig.When.PLAYER_FIRST_JOIN)) {
                run(server, source, cmd.command());
            }
        }
    }

    private static void run(MinecraftServer server, CommandSourceStack source, String command) {
        if (command.isBlank()) return;
        server.getCommands().performPrefixedCommand(source, command);
    }
}
