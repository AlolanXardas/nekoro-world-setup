package dev.xardas.nekoroworldsetup;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.BlockHitResult;

/**
 * snow.json: snow under trees, deeper snow when the world generates, snow that piles up during storms,
 * melting in warm biomes, softer falls into snow and snowballs from snow layers. Permafrost (cold biomes
 * everywhere) is a biome modifier in each loader, see {@link #permafrost(java.util.function.Predicate)}.
 */
public final class Snow {
    /** Fixed seed: the same world always gets the same snow depths. */
    private static final SimplexNoise DEPTH_NOISE = new SimplexNoise(new LegacyRandomSource(5427L));
    /** How far below the leaves the ground may be. */
    private static final int MAX_TREE_DEPTH = 40;

    private Snow() { }

    private static WsConfig.Snow cfg() {
        return WsConfig.get().snow;
    }

    // ---- world generation (SnowAndFreezeFeature, the "freeze_top_layer" feature of every biome)

    /** Runs after the vanilla feature placed its single snow layers in the 16 x 16 columns from origin. */
    public static void afterFreezeTopLayer(WorldGenLevel level, BlockPos origin) {
        WsConfig.Snow c = cfg();
        boolean deep = c.deepSnow && c.deepMax > 1;
        if (!deep && !c.underTreesWorldgen && !c.coverPlantsWorldgen) return;
        BlockPos.MutableBlockPos top = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = origin.getX() + i;
                int z = origin.getZ() + j;
                top.set(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                BlockState state = level.getBlockState(top);
                // the vanilla feature only snows on air: a plant there left a gap
                if (c.coverPlantsWorldgen && !state.isAir() && coverable(state, true)) {
                    placeSnow(level, top, true, true, Block.UPDATE_CLIENTS);
                    state = level.getBlockState(top);
                }
                BlockState below = level.getBlockState(top.below());
                if (deep && state.is(Blocks.SNOW) && !canopy(below)) {
                    int layers = depthAt(c, x, z);
                    if (layers > state.getValue(SnowLayerBlock.LAYERS)) {
                        level.setBlock(top, state.setValue(SnowLayerBlock.LAYERS, layers), Block.UPDATE_CLIENTS);
                    }
                }
                if (c.underTreesWorldgen && canopy(below)) {
                    BlockPos ground = groundUnderLeaves(level, top.below());
                    if (ground != null) snowOrIce(level, ground, c.coverPlantsWorldgen, true, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** Under a tree: water freezes where open water would (Biome.shouldFreeze), anything else gets snow. */
    private static void snowOrIce(LevelAccessor level, BlockPos pos, boolean cover, boolean flowers, int flags) {
        if (level.getFluidState(pos).is(FluidTags.WATER)) {
            if (level.getBiome(pos).value().shouldFreeze(level, pos, false)) level.setBlock(pos, Blocks.ICE.defaultBlockState(), flags);
        } else {
            placeSnow(level, pos, cover, flowers, flags);
        }
    }

    /**
     * One snow layer at pos when it is air, or a plant snow may cover; a covered plant is gone (both halves of a tall
     * one). The soil below turns snowy like under vanilla snow.
     */
    private static void placeSnow(LevelAccessor level, BlockPos pos, boolean cover, boolean flowers, int flags) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !(cover && coverable(state, flowers))) return;
        if (!canSnowAt(level, pos)) return;
        if (state.getBlock() instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER
                && level.getBlockState(pos.above()).is(state.getBlock())) {
            level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        level.setBlock(pos, Blocks.SNOW.defaultBlockState(), flags);
        BlockState soil = level.getBlockState(pos.below());
        if (soil.hasProperty(SnowyDirtBlock.SNOWY) && !soil.getValue(SnowyDirtBlock.SNOWY)) {
            level.setBlock(pos.below(), soil.setValue(SnowyDirtBlock.SNOWY, true), Block.UPDATE_CLIENTS);
        }
    }

    /** Biome.shouldSnow without its "only on air" part: cold enough, dark enough and a block that holds snow below. */
    private static boolean canSnowAt(LevelReader level, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) return false;
        if (!level.getBiome(pos).value().coldEnoughToSnow(pos)) return false;
        if (level.getBrightness(LightLayer.BLOCK, pos) >= 10) return false;
        return Blocks.SNOW.defaultBlockState().canSurvive(level, pos);
    }

    /**
     * Plants snow may cover. While it snows only grass-like plants that can be replaced anyway (short and tall grass,
     * ferns, dead bushes); when the world generates also flowers, mushrooms and other bushes. Never crops, stems,
     * saplings, berry bushes, nether wart or lily pads.
     */
    private static boolean coverable(BlockState state, boolean flowers) {
        Block block = state.getBlock();
        if (!(block instanceof BushBlock) || !state.getFluidState().isEmpty()) return false;
        if (block instanceof CropBlock || block instanceof StemBlock || block instanceof SweetBerryBushBlock
                || block instanceof NetherWartBlock || block instanceof WaterlilyBlock || state.is(BlockTags.SAPLINGS)) {
            return false;
        }
        return flowers || state.canBeReplaced();
    }

    /** Leaves keep snow on top when on_leaves is on, whatever their collision box (Dynamic Trees makes it lower). */
    public static boolean holdsSnow(BlockState below) {
        return cfg().onLeaves && (below.is(BlockTags.LEAVES) || below.getBlock() instanceof LeavesBlock);
    }

    /** on_leaves also stops Dynamic Trees leaves from growing into snow layers (DynamicLeavesSnowMixin). */
    public static boolean keepsSnowFromLeaves() {
        return cfg().onLeaves;
    }

    /** Leaves, logs and Dynamic Trees branches: what a tree's crown is made of. */
    private static boolean canopy(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LOGS)
                || state.is(DT_BRANCHES);
    }

    private static final TagKey<Block> DT_BRANCHES = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath("dynamictrees", "branches"));

    /**
     * How high snow piles up here in a storm: between snowfall_layers and storm_layers, from the same slow noise as
     * deep snow, so drifts keep their shape instead of every place ending at one height.
     */
    private static int stormLayers(WsConfig.Snow c, BlockPos pos) {
        double n = (DEPTH_NOISE.getValue(pos.getX() / 24.0, pos.getZ() / 24.0) + 1) / 2;
        return Math.max(1, (int) Math.round(c.snowfallLayers + n * (c.stormLayers - c.snowfallLayers)));
    }

    private static int depthAt(WsConfig.Snow c, int x, int z) {
        double n = (DEPTH_NOISE.getValue(x / 24.0, z / 24.0) + 1) / 2; // 0..1, changes slowly over the ground
        return Math.max(1, Math.min(7, c.deepMin + (int) Math.round(n * (c.deepMax - c.deepMin))));
    }

    /**
     * The block on the ground below a tree (air, a plant or water), or null. Starts in the crown and goes down through leaves,
     * branches, air and plants; the ground must be under open space, so a trunk, existing snow or water ends the search.
     */
    private static BlockPos groundUnderLeaves(LevelAccessor level, BlockPos crown) {
        BlockPos.MutableBlockPos pos = crown.mutable();
        boolean open = false;
        for (int n = 0; n < MAX_TREE_DEPTH && pos.getY() > level.getMinBuildHeight(); n++) {
            pos.move(Direction.DOWN);
            BlockState state = level.getBlockState(pos);
            if (state.is(Blocks.SNOW)) return null;
            // water under a tree: the caller freezes it like open water
            if (!state.getFluidState().isEmpty()) return state.getFluidState().is(FluidTags.WATER) ? pos.immutable() : null;
            if (canopy(state)) {
                open = false;
            } else if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) {
                open = true;
            } else {
                if (!open) return null;
                BlockPos ground = pos.above();
                return Blocks.SNOW.defaultBlockState().canSurvive(level, ground) ? ground : null;
            }
        }
        return null;
    }

    // ---- weather (ServerLevel.tickPrecipitation, once in a while for a random column of every chunk)

    public static void afterPrecipitationTick(ServerLevel level, BlockPos column) {
        if (!level.isRaining()) return;
        WsConfig.Snow c = cfg();
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        BlockState state = level.getBlockState(top);
        Biome biome = level.getBiome(top).value();

        int max = level.isThundering() ? stormLayers(c, top) : c.snowfallLayers;
        if (c.accumulation && state.is(Blocks.SNOW) && biome.coldEnoughToSnow(top)
                && level.getBrightness(LightLayer.BLOCK, top) < 10) {
            grow(level, top, state, max, c.smooth);
        }

        // the vanilla tick only snows on air: grass there stays green
        if (c.coverPlantsSnowfall && !state.isAir() && coverable(state, false)) {
            placeSnow(level, top, true, false, Block.UPDATE_ALL);
        }

        // the top block is air or a snow layer lying on the crown; snow already under the tree ends the search
        if (c.underTreesSnowfall && canopy(level.getBlockState(top.below()))) {
            BlockPos ground = groundUnderLeaves(level, top.below());
            if (ground != null) snowOrIce(level, ground, c.coverPlantsSnowfall, false, Block.UPDATE_ALL);
        }
    }

    /** One more layer, up to max; with smooth, a layer never grows higher than its lowest neighbor + 1. */
    private static void grow(ServerLevel level, BlockPos pos, BlockState state, int max, boolean smooth) {
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        // a crown keeps a thin cover, never a thick slab
        if (canopy(level.getBlockState(pos.below()))) max = Math.min(max, 2);
        if (layers >= Math.min(max, 8)) return;
        if (smooth) {
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                if (layers > neighborLayers(level, pos.relative(dir))) return;
            }
        }
        BlockState grown = state.setValue(SnowLayerBlock.LAYERS, layers + 1);
        Block.pushEntitiesUp(state, grown, level, pos);
        level.setBlockAndUpdate(pos, grown);
    }

    /** Snow height beside a layer: its layers, 8 for a wall, 0 for a drop or anything low. */
    private static int neighborLayers(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.SNOW)) return state.getValue(SnowLayerBlock.LAYERS);
        return state.isCollisionShapeFullBlock(level, pos) ? 8 : 0;
    }

    // ---- melting

    /** True when a snow layer or ice in a biome too warm for snow should melt now (daylight, no snowfall). */
    public static boolean meltsInWarmBiome(ServerLevel level, BlockPos pos) {
        WsConfig.Snow c = cfg();
        if (!c.meltInWarmBiomes || !level.isDay() || !level.canSeeSky(pos.above())) return false;
        return !level.getBiome(pos).value().coldEnoughToSnow(pos) && level.random.nextInt(c.meltChance) == 0;
    }

    /** Takes one layer off, or removes the last one. */
    public static void meltLayer(ServerLevel level, BlockPos pos, BlockState state) {
        int layers = state.getValue(SnowLayerBlock.LAYERS);
        if (layers > 1) level.setBlockAndUpdate(pos, state.setValue(SnowLayerBlock.LAYERS, layers - 1));
        else level.removeBlock(pos, false);
    }

    // ---- players

    /** Fall distance after landing in snow layers: each layer takes fall_damage_per_layer off. */
    public static float fallDistance(LivingEntity entity, float distance) {
        WsConfig.Snow c = cfg();
        if (c.fallPerLayer <= 0 || distance <= 0) return distance;
        Level level = entity.level();
        BlockPos feet = entity.blockPosition();
        int layers = 0;
        BlockState at = level.getBlockState(feet);
        if (at.is(Blocks.SNOW)) layers = at.getValue(SnowLayerBlock.LAYERS);
        BlockState below = level.getBlockState(feet.below());
        if (below.is(Blocks.SNOW)) layers += below.getValue(SnowLayerBlock.LAYERS);
        if (layers == 0) return distance;
        return distance * (float) Math.max(0, 1 - layers * c.fallPerLayer);
    }

    /** Sneaking with empty hands on a snow layer takes one layer as a snowball. True when it did. */
    public static boolean takeSnowball(ServerPlayer player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!cfg().sneakSnowball || hand != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive()
                || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return false;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.SNOW) || !player.mayInteract(level, pos)) return false;
        if (level instanceof ServerLevel server) meltLayer(server, pos, state);
        player.setItemInHand(hand, new ItemStack(Items.SNOWBALL));
        level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    // ---- permafrost

    /** Whether a biome with this id gets the permafrost climate. */
    public static boolean permafrost(java.util.function.Predicate<net.minecraft.resources.ResourceLocation> hasTag,
                                     net.minecraft.resources.ResourceLocation id) {
        WsConfig.Snow c = cfg();
        return c.permafrost && c.permafrostBiomes.matches(id, hasTag);
    }
}
