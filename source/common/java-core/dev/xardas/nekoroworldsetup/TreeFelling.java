package dev.xardas.nekoroworldsetup;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Breaking a log of a tree with an axe breaks the whole tree (world.json "tree_felling", off by default).
 * <p>
 * Only trees: the logs must touch natural leaves (leaves with persistent = false, which players cannot place), and
 * no log may touch a building block like planks, doors or glass, so log houses and tree houses stay. The search goes
 * through all 26 neighbors (branches of big trees grow diagonally, 2x2 trunks) but never below the cut log, so the
 * stump of a cut 2x2 trunk stays and nothing under it is touched. A tree bigger than max_logs or max_radius is not
 * felled at all, which also stops a search that ran into a large log building.
 * <p>
 * Every log is broken through the player's own block breaking, so claims, tool wear, hunger, statistics and other
 * mods (skills XP) see it like a normal break. The drops are moved to the cut log (BlockDropMixin), so the wood does
 * not stay up in the leaves. Dynamic Trees trees fall by themselves and are left alone.
 */
public final class TreeFelling {
    /** True while the logs of one tree are broken, so their own break events do not start another felling. */
    private static boolean felling;
    private static BlockPos dropAt;

    private TreeFelling() { }

    /** Where a block drop should appear instead of pos: the cut log while a tree falls, otherwise pos itself. */
    public static BlockPos dropPos(BlockPos pos) {
        return dropAt != null ? dropAt : pos;
    }

    /** A player breaks this block; called once per break, before or after the block is gone (loader dependent). */
    public static void onBreak(Level world, Player who, BlockPos pos, BlockState state) {
        if (felling || !(world instanceof ServerLevel level) || !(who instanceof ServerPlayer player)) return;
        WsConfig.World cfg = WsConfig.get().world;
        if (!cfg.treeFelling || player.isShiftKeyDown() || player.isCreative() || player.isSpectator()) return;
        if (!isLog(state)) return;
        ItemStack tool = player.getMainHandItem();
        if (cfg.fellNeedAxe && !tool.is(ItemTags.AXES)) return;

        List<BlockPos> logs = tree(level, pos, cfg);
        if (logs == null || logs.isEmpty()) return;
        // top first: the crown goes before the trunk it hangs on
        logs.sort((a, b) -> Integer.compare(b.getY(), a.getY()));

        felling = true;
        dropAt = cfg.fellDropsAtCut ? pos.immutable() : null;
        try {
            for (BlockPos log : logs) {
                ItemStack held = player.getMainHandItem();
                if (cfg.fellNeedAxe && !held.is(ItemTags.AXES)) break;
                if (cfg.fellKeepTool && held.isDamageableItem() && held.getMaxDamage() - held.getDamageValue() <= 1) break;
                if (!isLog(level.getBlockState(log))) continue;
                player.gameMode.destroyBlock(log);
            }
        } finally {
            felling = false;
            dropAt = null;
        }
    }

    /**
     * The other logs of the tree the cut log belongs to, or null when it is no tree: too few natural leaves, a
     * building block touching it, or bigger than the limits.
     */
    private static List<BlockPos> tree(ServerLevel level, BlockPos start, WsConfig.World cfg) {
        Set<BlockPos> seen = new HashSet<>();
        Set<BlockPos> leaves = new HashSet<>();
        List<BlockPos> logs = new ArrayList<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(start.immutable());
        queue.add(start.immutable());
        while (!queue.isEmpty()) {
            BlockPos log = queue.poll();
            if (!log.equals(start)) logs.add(log);
            if (logs.size() > cfg.fellMaxLogs) return null;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = log.offset(dx, dy, dz);
                        if (next.getY() < start.getY()) continue;
                        BlockState state = level.getBlockState(next);
                        boolean side = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1;
                        if (side && building(state, cfg)) return null;
                        if (isLeaf(state, cfg)) {
                            if (natural(state)) leaves.add(next.immutable());
                            continue;
                        }
                        if (!isLog(state) || !seen.add(next.immutable())) continue;
                        if (Math.abs(next.getX() - start.getX()) > cfg.fellMaxRadius
                                || Math.abs(next.getZ() - start.getZ()) > cfg.fellMaxRadius) return null;
                        queue.add(next.immutable());
                    }
                }
            }
        }
        return leaves.size() >= cfg.fellMinLeaves ? logs : null;
    }

    private static boolean isLog(BlockState state) {
        return state.is(BlockTags.LOGS) && !dynamicTrees(state.getBlock().getClass());
    }

    private static boolean isLeaf(BlockState state, WsConfig.World cfg) {
        return cfg.fellLeaves.matches(BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                tag -> state.is(TagKey.create(Registries.BLOCK, tag)));
    }

    /** Leaves that grew with the tree; blocks without the persistent property (wart blocks) always count. */
    private static boolean natural(BlockState state) {
        return !state.hasProperty(BlockStateProperties.PERSISTENT) || !state.getValue(BlockStateProperties.PERSISTENT);
    }

    private static boolean building(BlockState state, WsConfig.World cfg) {
        return !state.isAir() && cfg.fellBuildingBlocks.matches(BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                tag -> state.is(TagKey.create(Registries.BLOCK, tag)));
    }

    /** Branches of Dynamic Trees and its addons: that mod fells its own trees. */
    private static boolean dynamicTrees(Class<?> type) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("com.dtteam.dynamictrees") || c.getName().startsWith("com.ferreusveritas.dynamictrees")) return true;
        }
        return false;
    }
}
