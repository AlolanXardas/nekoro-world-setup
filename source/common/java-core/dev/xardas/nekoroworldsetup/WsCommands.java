package dev.xardas.nekoroworldsetup;

import com.mojang.brigadier.CommandDispatcher;
import java.util.Locale;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * Operator commands, as /n<command> and /nekoro worldsetup <command> (NekoroCommands).
 * border: shows or changes the wrapping border of this world without editing world.json (saved with the world;
 * "reset" goes back to the config).
 */
public final class WsCommands {
    private WsCommands() { }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        NekoroCommands.register(dispatcher, "worldsetup", "border", false, WsCommands::border);
        SnowSurvey.register(dispatcher);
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

    private static int set(CommandContext<CommandSourceStack> ctx, double radius, double x, double z) {
        WorldEdges.setBorder(ctx.getSource().getServer(), radius, x, z);
        return show(ctx);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) {
        double[] b = WorldEdges.border(ctx.getSource().getServer());
        boolean on = WsConfig.get().world.borderWrap;
        String text = String.format(Locale.ROOT, "Wrapping border: radius %.0f around %.0f %.0f, so from %.0f %.0f to %.0f %.0f.%s",
                b[0], b[1], b[2], b[1] - b[0], b[2] - b[0], b[1] + b[0], b[2] + b[0],
                on ? "" : " It is off: border_wrap in world.json.");
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
