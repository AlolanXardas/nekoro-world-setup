package dev.xardas.nekoroworldsetup;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * Operator commands; every one also has a short name with "n" (user, 2026-12-04: all Nekoro commands start with
 * "nekoro", so tab completion lists them together).
 * /nekoroborder (/nborder): shows or changes the wrapping border of this world without editing world.json (saved
 * with the world; "reset" goes back to the config).
 * /nekoroflyspeed (/nflyspeed): flying speed as a multiple of the normal one, for yourself or other players; saved
 * with the player and sent to the client by vanilla, so it works without the mod on the client.
 */
public final class WsCommands {
    private WsCommands() { }

    /** Vanilla flying speed (Abilities). */
    private static final float FLY_SPEED = 0.05F;

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        for (String name : new String[] {"nekoroborder", "nborder"}) dispatcher.register(border(name));
        for (String name : new String[] {"nekoroflyspeed", "nflyspeed"}) dispatcher.register(flySpeed(name));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> border(String name) {
        return Commands.literal(name)
                .requires(source -> source.hasPermission(2))
                .executes(WsCommands::show)
                .then(Commands.literal("reset").executes(ctx -> {
                    WorldEdges.setBorder(ctx.getSource().getServer(), Double.NaN, Double.NaN, Double.NaN);
                    ctx.getSource().sendSuccess(() -> Component.literal("Border back to world.json."), true);
                    return show(ctx);
                }))
                .then(Commands.argument("radius", DoubleArgumentType.doubleArg(16))
                        .executes(ctx -> {
                            double[] old = WorldEdges.border(ctx.getSource().getServer());
                            return set(ctx, DoubleArgumentType.getDouble(ctx, "radius"), old[1], old[2]);
                        })
                        .then(Commands.argument("center_x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("center_z", DoubleArgumentType.doubleArg())
                                        .executes(ctx -> set(ctx, DoubleArgumentType.getDouble(ctx, "radius"),
                                                DoubleArgumentType.getDouble(ctx, "center_x"),
                                                DoubleArgumentType.getDouble(ctx, "center_z"))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> flySpeed(String name) {
        return Commands.literal(name)
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> showFlySpeed(ctx, List.of(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("reset")
                        .executes(ctx -> setFlySpeed(ctx, List.of(ctx.getSource().getPlayerOrException()), 1))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(ctx -> setFlySpeed(ctx, EntityArgument.getPlayers(ctx, "players"), 1))))
                .then(Commands.argument("times", FloatArgumentType.floatArg(0.1F, 10))
                        .executes(ctx -> setFlySpeed(ctx, List.of(ctx.getSource().getPlayerOrException()),
                                FloatArgumentType.getFloat(ctx, "times")))
                        .then(Commands.argument("players", EntityArgument.players())
                                .executes(ctx -> setFlySpeed(ctx, EntityArgument.getPlayers(ctx, "players"),
                                        FloatArgumentType.getFloat(ctx, "times")))));
    }

    private static int setFlySpeed(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, float times) {
        for (ServerPlayer player : players) {
            player.getAbilities().setFlyingSpeed(FLY_SPEED * times);
            player.onUpdateAbilities();
        }
        String text = String.format(Locale.ROOT, "Flying speed x%s for %s.", trim(times), names(players));
        ctx.getSource().sendSuccess(() -> Component.literal(text), true);
        return players.size();
    }

    private static int showFlySpeed(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players) {
        for (ServerPlayer player : players) {
            String text = String.format(Locale.ROOT, "Flying speed of %s: x%s.", player.getGameProfile().getName(),
                    trim(player.getAbilities().getFlyingSpeed() / FLY_SPEED));
            ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        }
        return players.size();
    }

    private static String trim(float times) {
        return String.format(Locale.ROOT, "%.2f", times).replaceAll("\\.?0+$", "");
    }

    private static String names(Collection<ServerPlayer> players) {
        return players.size() == 1 ? players.iterator().next().getGameProfile().getName() : players.size() + " players";
    }

    private static int set(CommandContext<CommandSourceStack> ctx, double radius, double x, double z) {
        WorldEdges.setBorder(ctx.getSource().getServer(), radius, x, z);
        return show(ctx);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) {
        double[] b = WorldEdges.border(ctx.getSource().getServer());
        boolean on = WsConfig.get().world.borderWrap;
        String text = String.format(Locale.ROOT, "Wrapping border: radius %.0f around %.0f %.0f, so from %.0f %.0f to %.0f %.0f.%s",
                b[0], b[1], b[2], b[1] - b[0], b[2] - b[0], b[1] + b[0], b[2] + b[0],
                on ? "" : " It is off in world.json (border_wrap).");
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
