package dev.xardas.nekoroworldsetup;

import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Test tool for headless servers, only when config/Nekoro/WorldSetup/test_tools exists (never in a normal setup):
 * /nwstest snow <radius> counts the places in cold columns around the source that have no snow, by block, with one
 * example position each, and water left under ice. Written to the log.
 */
final class SnowSurvey {
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> DT_BRANCHES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("dynamictrees", "branches"));

    private SnowSurvey() { }

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        if (!Files.exists(Platform.INSTANCE.configDir().resolve("Nekoro/WorldSetup/test_tools"))) return;
        dispatcher.register(Commands.literal("nwstest").requires(s -> s.hasPermission(2))
                .then(Commands.literal("snow").then(Commands.argument("radius", IntegerArgumentType.integer(1, 512))
                        .executes(ctx -> survey(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))))
                // nwstest playstyle <question> <option>: applies that option's "client" "autoconfig" part (other mods'
                // configs, e.g. Fight or Flight) on a server, where the play style screen cannot be used
                .then(Commands.literal("playstyle").then(Commands.argument("question", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .then(Commands.argument("option", com.mojang.brigadier.arguments.StringArgumentType.word()).executes(ctx -> {
                            String q = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "question");
                            String o = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "option");
                            for (PlayStyles.Question question : WsConfig.get().playStyles.questions) {
                                if (!question.id().equals(q)) continue;
                                for (PlayStyles.Option option : question.options()) {
                                    if (!option.id().equals(o)) continue;
                                    com.google.gson.JsonObject c = JsonFile.obj(JsonFile.obj(option.changes(), "client"), "autoconfig");
                                    for (String cls : c.keySet()) OtherConfigs.setAutoConfig(cls, c.getAsJsonObject(cls));
                                    NekoroWorldSetup.LOGGER.info("Play style test: applied {} {}", q, o);
                                    return 1;
                                }
                            }
                            NekoroWorldSetup.LOGGER.info("Play style test: no option {} {}", q, o);
                            return 0;
                        }))))
                // /execute as <player> run nwstest fell <pos>: the player breaks that block like with the mouse
                // (tree_felling test), then the logs and dropped items left around it are counted
                .then(Commands.literal("fell").then(Commands.argument("pos",
                        net.minecraft.commands.arguments.coordinates.BlockPosArgument.blockPos())
                        .executes(ctx -> fell(ctx.getSource(),
                                net.minecraft.commands.arguments.coordinates.BlockPosArgument.getLoadedBlockPos(ctx, "pos"))))));
    }

    private static int fell(CommandSourceStack source, BlockPos pos) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = source.getLevel();
        boolean broken = player.gameMode.destroyBlock(pos);
        int logs = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-20, 0, -20), pos.offset(20, 40, 20))) {
            if (level.getBlockState(p).is(BlockTags.LOGS)) logs++;
        }
        int items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(24)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        int near = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2)).stream().mapToInt(e -> e.getItem().getCount()).sum();
        String text = "Fell test at " + pos.toShortString() + ": broken " + broken + ", logs left " + logs
                + ", items dropped " + items + ", of them at the cut " + near;
        NekoroWorldSetup.LOGGER.info(text);
        source.sendSuccess(() -> Component.literal(text), false);
        return logs;
    }

    private static int survey(CommandSourceStack source, int radius) {
        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());
        Map<String, int[]> open = new HashMap<>();
        Map<String, BlockPos> example = new HashMap<>();
        int cold = 0;
        int snowy = 0;
        int water = 0;
        int plants = 0;
        int empty = 0;
        int walls = 0;
        int dirt = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = center.getX() - radius; x <= center.getX() + radius; x++) {
            for (int z = center.getZ() - radius; z <= center.getZ() + radius; z++) {
                pos.set(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
                BlockState top = level.getBlockState(pos);
                if (!level.getBiome(pos.above()).value().coldEnoughToSnow(pos.above())) continue;
                if (level.getBrightness(LightLayer.BLOCK, pos.above()) >= 10) continue;
                cold++;
                if (top.is(Blocks.ICE)) water += waterBelow(level, pos);
                if (top.getBlock() instanceof dev.xardas.nekoroworldsetup.block.SnowyPlantBlock) {
                    if (dev.xardas.nekoroworldsetup.block.SnowyPlantBlockEntity.plantAt(level, pos) == null) empty++;
                    else plants++;
                }
                // the first blocks of the ground: snowy dirt, and dirt with an open side left brown
                BlockPos.MutableBlockPos g = pos.mutable();
                for (int i = 0; i < 12; i++, g.move(Direction.DOWN)) {
                    BlockState s = level.getBlockState(g);
                    if (s.getBlock() instanceof dev.xardas.nekoroworldsetup.block.SnowCoveredDirtBlock) walls++;
                    else if (s.is(BlockTags.DIRT) && i < 6 && openSide(level, g)) dirt++;
                }
                // Dynamic Trees surface roots in this column: the soil under them should be a snow block
                BlockPos.MutableBlockPos r = pos.mutable();
                for (int i = 0; i < 40; i++, r.move(Direction.DOWN)) {
                    BlockState s = level.getBlockState(r);
                    if (Snow.isSurfaceRoot(s)) {
                        BlockState soil = level.getBlockState(r.below());
                        String key = soil.is(Blocks.SNOW_BLOCK) ? "root ok" : "root over " + id(soil);
                        open.computeIfAbsent(key, k -> new int[1])[0]++;
                        example.putIfAbsent(key, r.immutable());
                        break;
                    }
                    if (!s.isAir() && s.isCollisionShapeFullBlock(level, r) && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) break;
                }
                String miss = missing(level, pos, top);
                if (miss != null && miss.startsWith("block dynamictrees:") && miss.endsWith("_root")) miss = null;
                if (miss == null) {
                    snowy++;
                } else {
                    open.computeIfAbsent(miss, k -> new int[1])[0]++;
                    example.putIfAbsent(miss, pos.immutable());
                }
            }
        }
        StringBuilder out = new StringBuilder(String.format("Snow survey r=%d at %d %d: %d cold columns, %d covered, %d water blocks under ice,"
                        + " %d snowy plants, %d without a plant, %d snowy dirt, %d brown dirt in walls",
                radius, center.getX(), center.getZ(), cold, snowy, water, plants, empty, walls, dirt));
        open.entrySet().stream().sorted((a, b) -> b.getValue()[0] - a.getValue()[0]).limit(30).forEach(e -> {
            BlockPos p = example.get(e.getKey());
            out.append(String.format("%n  %5d %s (e.g. %d %d %d)", e.getValue()[0], e.getKey(), p.getX(), p.getY(), p.getZ()));
        });
        NekoroWorldSetup.LOGGER.info(out.toString());
        source.sendSuccess(() -> Component.literal("Snow survey written to the log."), false);
        return open.size();
    }

    /** Why this column has no snow ("plant minecraft:fern", "under tree ...") or null when it is covered. */
    private static String missing(ServerLevel level, BlockPos.MutableBlockPos pos, BlockState top) {
        if (covered(top)) return null;
        if (top.getFluidState().is(FluidTags.LAVA)) return null;
        if (top.getFluidState().is(FluidTags.WATER)) return "water " + id(top);
        if (top.is(BlockTags.LEAVES) || top.getBlock() instanceof LeavesBlock) {
            // on a crown: is there snow on the ground below?
            BlockPos.MutableBlockPos p = pos.mutable();
            int depth = 0;
            for (; depth < 120; depth++) {
                p.move(Direction.DOWN);
                BlockState s = level.getBlockState(p);
                if (covered(s) || s.getFluidState().is(FluidTags.WATER)) return null;
                if (s.isAir() || s.is(BlockTags.LEAVES) || s.getBlock() instanceof LeavesBlock || s.is(BlockTags.LOGS)
                        || s.getCollisionShape(level, p).isEmpty() || s.is(DT_BRANCHES)) continue;
                break;
            }
            BlockState ground = level.getBlockState(p);
            BlockState above = level.getBlockState(p.above());
            return "under tree, " + (above.isAir() ? "" : "on it " + id(above) + ", ") + "ground " + id(ground) + (depth > 40 ? " (deep)" : "");
        }
        if (top.getCollisionShape(level, pos).isEmpty()) {
            // hanging vines: the snow may be on the ground below them
            BlockPos.MutableBlockPos p = pos.mutable();
            for (int i = 0; i < 40; i++) {
                p.move(Direction.DOWN);
                BlockState s = level.getBlockState(p);
                if (covered(s)) return null;
                if (!s.getCollisionShape(level, p).isEmpty() || !s.getFluidState().isEmpty()) break;
            }
            return "plant " + id(top);
        }
        return "block " + id(top);
    }

    private static boolean covered(BlockState s) {
        return s.getBlock() instanceof net.minecraft.world.level.block.SnowLayerBlock || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.POWDER_SNOW) || s.is(BlockTags.ICE);
    }

    private static boolean openSide(ServerLevel level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(dir);
            BlockState s = level.getBlockState(n);
            if (s.isSolidRender(level, n) || !s.getFluidState().isEmpty()) continue;
            if (n.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, n.getX(), n.getZ()) - 1) return true;
        }
        return false;
    }

    private static int waterBelow(ServerLevel level, BlockPos ice) {
        int n = 0;
        BlockPos.MutableBlockPos p = ice.mutable();
        for (int i = 0; i < 128; i++) {
            p.move(Direction.DOWN);
            BlockState s = level.getBlockState(p);
            if (s.is(BlockTags.ICE)) continue;
            if (!s.getFluidState().is(FluidTags.WATER)) break;
            n++;
        }
        return n;
    }

    private static String id(BlockState s) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
    }
}
