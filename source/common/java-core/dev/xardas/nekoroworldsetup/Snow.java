package dev.xardas.nekoroworldsetup;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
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
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;

import dev.xardas.nekoroworldsetup.block.SnowyPlantBlock;
import dev.xardas.nekoroworldsetup.block.SnowyPlantBlockEntity;
import dev.xardas.nekoroworldsetup.block.WsBlocks;

/**
 * snow.json: snow under trees, deeper snow when the world generates, snow that piles up during storms,
 * melting in warm biomes, softer falls into snow and snowballs from snow layers. Permafrost (cold biomes
 * everywhere) is a biome modifier in each loader, see {@link #permafrost(java.util.function.Predicate)}.
 */
public final class Snow {
    /** Fixed seed: the same world always gets the same snow depths. */
    private static final SimplexNoise DEPTH_NOISE = new SimplexNoise(new LegacyRandomSource(5427L));
    /** How far below the top of a tree the ground may be (tall modded trees and Dynamic Trees grow past 40). */
    private static final int MAX_TREE_DEPTH = 96;
    /** Deepest water that freezes in one column (oceans are about 30-50 deep). */
    private static final int MAX_FREEZE_DEPTH = 128;

    private Snow() { }

    private static WsConfig.Snow cfg() {
        return WsConfig.get().snow;
    }

    // ---- world generation (SnowAndFreezeFeature, the "freeze_top_layer" feature of every biome)

    /** Runs after the vanilla feature placed its single snow layers in the 16 x 16 columns from origin. */
    public static void afterFreezeTopLayer(WorldGenLevel level, BlockPos origin) {
        WsConfig.Snow c = cfg();
        boolean deep = c.deepSnow && c.deepMax > 1;
        boolean freeze = c.freezeAllWater && Permafrost.enabled();
        boolean walls = c.snowyWalls && DIRECT.get() != null;
        if (!deep && !freeze && !walls && !c.underTreesWorldgen && !c.coverPlantsWorldgen && !c.underRoots) return;
        BlockPos.MutableBlockPos top = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = origin.getX() + i;
                int z = origin.getZ() + j;
                top.set(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
                if (walls) snowyWalls(level, x, z, c);
                if (freeze && permafrostAt(level, top)) freezeWater(level, top.below(), Block.UPDATE_CLIENTS);
                BlockState state = level.getBlockState(top);
                // thin roots do not block motion, so the heightmap stops in their block
                if (c.underRoots && isSurfaceRoot(state)) {
                    snowUnderRoot(level, top, Block.UPDATE_CLIENTS);
                    continue;
                }
                // the vanilla feature only snows on air: a plant there left a gap
                if (c.coverPlantsWorldgen && !state.isAir() && coverable(state, true)) {
                    placeSnow(level, top, true, true, Block.UPDATE_CLIENTS);
                    state = level.getBlockState(top);
                } else if (state.isAir() && (DIRECT.get() != null || onPath(level, top))) {
                    // second pass: what the vanilla feature does, for blocks the neighbors put here later
                    placeSnow(level, top, false, false, Block.UPDATE_CLIENTS);
                    state = level.getBlockState(top);
                }
                BlockState below = level.getBlockState(top.below());
                if (c.underRoots && isSurfaceRoot(below)) {
                    snowUnderRoot(level, top.below(), Block.UPDATE_CLIENTS);
                    continue;
                }
                if (deep && isSnowLayer(state) && !canopy(below)) {
                    int layers = depthAt(c, x, z);
                    if (layers > state.getValue(SnowLayerBlock.LAYERS)) {
                        set(level, top, state.setValue(SnowLayerBlock.LAYERS, layers), Block.UPDATE_CLIENTS);
                    }
                }
                if (c.underTreesWorldgen && canopy(below)) {
                    BlockPos ground = groundUnderLeaves(level, top.below());
                    if (ground != null) snowOrIce(level, ground, c.coverPlantsWorldgen, true, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /**
     * Second pass when a chunk reaches the spawn step (ChunkSpawnSnowMixin): the neighbors' features may have put
     * flowers or trees into this chunk after its freeze_top_layer. The region refuses writes at that step, so the
     * blocks go straight into the chunk.
     */
    public static void afterNeighborFeatures(WorldGenRegion region) {
        ChunkPos center = region.getCenter();
        DIRECT.set(region.getChunk(center.x, center.z));
        try {
            afterFreezeTopLayer(region, center.getWorldPosition());
        } finally {
            DIRECT.remove();
        }
    }

    private static final ThreadLocal<ChunkAccess> DIRECT = new ThreadLocal<>();

    /** Every block this class places goes through here. */
    private static void set(LevelAccessor level, BlockPos pos, BlockState state, int flags) {
        ChunkAccess chunk = DIRECT.get();
        if (chunk == null) {
            // a generating chunk replaces the block entity data of a changed block with an empty one: a snowy plant
            // that gets more layers would lose its plant
            ChunkAccess generating = state.hasBlockEntity() && !(level instanceof Level) ? level.getChunk(pos) : null;
            net.minecraft.nbt.CompoundTag data = generating != null && !(generating instanceof LevelChunk)
                    ? generating.getBlockEntityNbt(pos) : null;
            level.setBlock(pos, state, flags);
            if (data != null && level.getBlockState(pos).is(state.getBlock())) generating.setBlockEntityNbt(data);
        } else if (SectionPos.blockToSectionCoord(pos.getX()) == chunk.getPos().x
                && SectionPos.blockToSectionCoord(pos.getZ()) == chunk.getPos().z) {
            chunk.setBlockState(pos, state, false);
        }
    }

    /** Under a tree: water freezes where open water would (Biome.shouldFreeze), anything else gets snow. */
    private static void snowOrIce(LevelAccessor level, BlockPos pos, boolean cover, boolean flowers, int flags) {
        if (isSurfaceRoot(level.getBlockState(pos))) {
            if (cfg().underRoots) snowUnderRoot(level, pos, flags);
        } else if (level.getFluidState(pos).is(FluidTags.WATER)) {
            if (level.getBiome(pos).value().shouldFreeze(level, pos, false)) set(level, pos, Blocks.ICE.defaultBlockState(), flags);
            if (cfg().freezeAllWater && Permafrost.enabled() && permafrostAt(level, pos)) freezeWater(level, pos, flags);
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
        if (onPath(level, pos)) set(level, pos.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (state.getBlock() instanceof GrowingPlantBlock && !clearGrowingStack(level, pos)) return;
        BlockState plant = !state.isAir() && cfg().keepPlants && keepable(state) ? state : null;
        // a kept tall plant keeps its upper half above the snow (DoublePlantSnowMixin)
        if (plant == null && state.getBlock() instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER
                && level.getBlockState(pos.above()).is(state.getBlock())) {
            set(level, pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (plant != null) placeSnowyPlant(level, pos, plant, flags);
        else set(level, pos, Blocks.SNOW.defaultBlockState(), flags);
        BlockState soil = level.getBlockState(pos.below());
        if (soil.hasProperty(SnowyDirtBlock.SNOWY) && !soil.getValue(SnowyDirtBlock.SNOWY)) {
            set(level, pos.below(), soil.setValue(SnowyDirtBlock.SNOWY, true), Block.UPDATE_CLIENTS);
        }
    }

    /** Plants that stay inside the snow (cover_plants "keep"): single blocks and the lower half of tall plants. */
    private static boolean keepable(BlockState state) {
        Block block = state.getBlock();
        if (WsBlocks.SNOWY_PLANT == null || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
        if (block instanceof GrowingPlantBlock || block instanceof VineBlock || block instanceof GlowLichenBlock) return false;
        return !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                || state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    /** A snow layer with the plant inside; a chunk that is still generating gets the block entity as data. */
    private static void placeSnowyPlant(LevelAccessor level, BlockPos pos, BlockState plant, int flags) {
        ChunkAccess direct = DIRECT.get();
        if (direct != null && (SectionPos.blockToSectionCoord(pos.getX()) != direct.getPos().x
                || SectionPos.blockToSectionCoord(pos.getZ()) != direct.getPos().z)) return;
        set(level, pos, WsBlocks.SNOWY_PLANT.defaultBlockState(), flags);
        ChunkAccess chunk = direct != null ? direct : level.getChunk(pos);
        if (chunk instanceof LevelChunk) {
            if (level.getBlockEntity(pos) instanceof SnowyPlantBlockEntity entity) entity.setPlant(plant);
        } else {
            chunk.setBlockEntityNbt(SnowyPlantBlockEntity.pendingTag(pos, plant));
        }
    }

    /**
     * The upper half of a tall plant stays when its lower half is inside the snow below: right after the snow is
     * placed (the plant not stored yet) or when the stored plant is the same.
     */
    public static boolean holdsUpperHalf(net.minecraft.world.level.BlockGetter level, BlockPos below, BlockState belowState, BlockState upper) {
        if (!(belowState.getBlock() instanceof SnowyPlantBlock)) return false;
        BlockState plant = SnowyPlantBlockEntity.plantAt(level, below);
        return plant == null || plant.is(upper.getBlock());
    }

    private static boolean isSnowLayer(BlockState state) {
        return state.getBlock() instanceof SnowLayerBlock;
    }

    /** The deepest a wall is snowed below the top of its column. */
    private static final int MAX_WALL = 64;

    /**
     * snowy_walls, in the second pass when the neighbors are generated: every dirt block with a side open to the air
     * turns into snowy dirt, from the ground down to the lowest neighbor's ground, so whole walls of hills and cliffs
     * are white. The ground under something that stands on it uncovered (berry bushes, saplings, Pokemon plants)
     * turns snowy too.
     */
    private static void snowyWalls(WorldGenLevel level, int x, int z, WsConfig.Snow c) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        // through snow, plants, roots and thin trunks down to the ground; water and ice keep their bed as it is
        for (int i = 0; i < 40; i++, pos.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(pos);
            if (!s.getFluidState().isEmpty() || s.is(BlockTags.ICE)) return;
            if (s.isSolidRender(level, pos)) break;
        }
        BlockPos ground = pos.immutable();
        if (!level.getBlockState(ground).isSolidRender(level, ground)) return;
        if (!level.getBiome(ground.above()).value().coldEnoughToSnow(ground.above())) return;
        BlockState snowy = WsBlocks.SNOWY_DIRT.defaultBlockState();
        BlockState on = level.getBlockState(ground.above());
        if (!on.isAir() && !isSnowLayer(on) && wallBlock(level, ground, c)) set(level, ground, snowy, Block.UPDATE_CLIENTS);
        int lowest = ground.getY();
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            lowest = Math.min(lowest, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + dir.getStepX(), z + dir.getStepZ()) - 1);
        }
        lowest = Math.max(lowest, ground.getY() - MAX_WALL);
        for (; pos.getY() >= lowest; pos.move(Direction.DOWN)) {
            if (wallBlock(level, pos, c) && openSide(level, pos)) set(level, pos, snowy, Block.UPDATE_CLIENTS);
        }
    }

    private static boolean wallBlock(WorldGenLevel level, BlockPos pos, WsConfig.Snow c) {
        BlockState state = level.getBlockState(pos);
        if (WsBlocks.SNOWY_DIRT == null || state.is(WsBlocks.SNOWY_DIRT) || !state.isSolidRender(level, pos)) return false;
        return c.wallBlocks.matches(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()),
                tag -> state.is(TagKey.create(Registries.BLOCK, tag)));
    }

    /** A side open to the air above the ground (not a cave, not under water). */
    private static boolean openSide(WorldGenLevel level, BlockPos pos) {
        for (Direction dir : Direction.Plane.HORIZONTAL) {
            BlockPos n = pos.relative(dir);
            BlockState s = level.getBlockState(n);
            if (s.isSolidRender(level, n) || !s.getFluidState().isEmpty()) continue;
            if (n.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, n.getX(), n.getZ()) - 1) return true;
        }
        return false;
    }

    /**
     * A plant that grows upward in a stack of blocks (Biomes O' Plenty high grass): the whole stack goes, so nothing
     * floats above the snow. Not for stacks hanging from a ceiling (cave vines, weeping vines). True when cleared.
     */
    private static boolean clearGrowingStack(LevelAccessor level, BlockPos bottom) {
        BlockPos.MutableBlockPos pos = bottom.mutable();
        int height = 0;
        while (height < 32 && level.getBlockState(pos.move(Direction.UP)).getBlock() instanceof GrowingPlantBlock) height++;
        if (!level.getBlockState(pos).isAir()) return false;
        for (int i = height; i >= 1; i--) {
            set(level, bottom.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        return true;
    }

    /** Biome.shouldSnow without its "only on air" part: cold enough, dark enough and a block that holds snow below. */
    private static boolean canSnowAt(LevelReader level, BlockPos pos) {
        if (pos.getY() < level.getMinBuildHeight() || pos.getY() >= level.getMaxBuildHeight()) return false;
        if (!level.getBiome(pos).value().coldEnoughToSnow(pos)) return false;
        if (level.getBrightness(LightLayer.BLOCK, pos) >= 10) return false;
        return holdsSnow(level, pos);
    }

    /** Snow can lie at pos; when the world generates also on a dirt path (snow_on_paths), which placeSnow turns to dirt. */
    private static boolean holdsSnow(LevelReader level, BlockPos pos) {
        return Blocks.SNOW.defaultBlockState().canSurvive(level, pos) || onPath(level, pos);
    }

    private static boolean onPath(LevelReader level, BlockPos pos) {
        return cfg().snowOnPaths && !(level instanceof Level) && level.getBlockState(pos.below()).is(Blocks.DIRT_PATH);
    }

    /**
     * Plants snow may cover. While it snows only grass-like plants that can be replaced anyway (short and tall grass,
     * ferns, dead bushes, vines and glow lichen on the ground); when the world generates also flowers, mushrooms and
     * other bushes. Never crops, stems, saplings, berry bushes, nether wart or lily pads.
     */
    private static boolean coverable(BlockState state, boolean flowers) {
        Block block = state.getBlock();
        if (!state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
        // flat blocks from snow.json cover_plants.also, only when the world generates
        if (flowers && cfg().coverAlso.matches(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block),
                tag -> state.is(TagKey.create(Registries.BLOCK, tag)))) return true;
        // grass growing upward in a stack (Biomes O' Plenty high grass)
        if (block instanceof GrowingPlantBlock) return true;
        // vines and glow lichen that reach the ground: only their lowest block, since snow needs the ground below
        if (block instanceof VineBlock || block instanceof GlowLichenBlock) return true;
        if (!(block instanceof BushBlock)) return false;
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

    /** Leaves, logs, Dynamic Trees branches and huge mushrooms: what a tree's crown is made of. */
    private static boolean canopy(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.getBlock() instanceof LeavesBlock || state.is(BlockTags.LOGS)
                || state.is(DT_BRANCHES) || state.getBlock() instanceof HugeMushroomBlock;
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
     * The block on the ground below a tree (air, a plant, water or a Dynamic Trees surface root), or null. Starts in the crown and goes down through leaves,
     * branches, air and plants; the ground must be under open space, so a trunk, existing snow or water ends the search.
     */
    private static BlockPos groundUnderLeaves(LevelAccessor level, BlockPos crown) {
        BlockPos.MutableBlockPos pos = crown.mutable();
        boolean open = false;
        for (int n = 0; n < MAX_TREE_DEPTH && pos.getY() > level.getMinBuildHeight(); n++) {
            pos.move(Direction.DOWN);
            BlockState state = level.getBlockState(pos);
            if (isSnowLayer(state)) return null;
            // water under a tree: the caller freezes it like open water
            if (!state.getFluidState().isEmpty()) return state.getFluidState().is(FluidTags.WATER) ? pos.immutable() : null;
            if (canopy(state)) {
                open = false;
            } else if (isSurfaceRoot(state)) {
                // the low roots around a Dynamic Trees trunk, often right under a branch: the caller snows the ground under them
                return pos.immutable();
            } else if (state.isAir() || state.getCollisionShape(level, pos).isEmpty()) {
                open = true;
            } else {
                if (!open) return null;
                BlockPos ground = pos.above();
                return holdsSnow(level, ground) ? ground : null;
            }
        }
        return null;
    }

    // ---- weather (ServerLevel.tickPrecipitation, once in a while for a random column of every chunk)

    public static void afterPrecipitationTick(ServerLevel level, BlockPos column) {
        WsConfig.Snow c = cfg();
        BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, column);
        // permafrost: water under ice freezes to the bottom, also water poured later (vanilla only freezes the top)
        if (c.freezeAllWater && Permafrost.enabled() && permafrostAt(level, top)) freezeWater(level, top.below(), Block.UPDATE_ALL);
        if (!level.isRaining()) return;
        BlockState state = level.getBlockState(top);
        Biome biome = level.getBiome(top).value();

        int max = level.isThundering() ? stormLayers(c, top) : c.snowfallLayers;
        if (c.accumulation && isSnowLayer(state) && biome.coldEnoughToSnow(top)
                && level.getBrightness(LightLayer.BLOCK, top) < 10) {
            grow(level, top, state, max, c.smooth);
        }

        // the vanilla tick only snows on air: grass there stays green
        // flowers too when they are kept under the snow
        if (c.coverPlantsSnowfall && !state.isAir() && (coverable(state, false)
                || c.keepPlants && state.is(BlockTags.FLOWERS) && coverable(state, true) && keepable(state))) {
            placeSnow(level, top, true, true, Block.UPDATE_ALL);
        }

        BlockState below = level.getBlockState(top.below());
        if (c.underRoots && isSurfaceRoot(below)) snowUnderRoot(level, top.below(), Block.UPDATE_ALL);
        if (c.underRoots && isSurfaceRoot(state)) snowUnderRoot(level, top, Block.UPDATE_ALL);

        // the top block is air or a snow layer lying on the crown; snow already under the tree ends the search
        if (c.underTreesSnowfall && canopy(below)) {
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
        if (isSnowLayer(state)) return state.getValue(SnowLayerBlock.LAYERS);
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
        else if (state.getBlock() instanceof SnowyPlantBlock) SnowyPlantBlock.uncover(level, pos);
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
        if (isSnowLayer(at)) layers = at.getValue(SnowLayerBlock.LAYERS);
        BlockState below = level.getBlockState(feet.below());
        if (isSnowLayer(below)) layers += below.getValue(SnowLayerBlock.LAYERS);
        if (layers == 0) return distance;
        return distance * (float) Math.max(0, 1 - layers * c.fallPerLayer);
    }

    /** Sneaking with empty hands on a snow layer takes one layer as a snowball. True when it did. */
    public static boolean takeSnowball(ServerPlayer player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!cfg().sneakSnowball || hand != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive()
                || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return false;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!isSnowLayer(state) || !player.mayInteract(level, pos)) return false;
        if (level instanceof ServerLevel server) meltLayer(server, pos, state);
        player.setItemInHand(hand, new ItemStack(Items.SNOWBALL));
        level.playSound(null, pos, SoundEvents.SNOW_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);
        return true;
    }

    // ---- permafrost

    /** Whether a biome with this id gets the permafrost climate: snow.json or the world's game rule (Permafrost). */
    public static boolean permafrost(java.util.function.Predicate<net.minecraft.resources.ResourceLocation> hasTag,
                                     net.minecraft.resources.ResourceLocation id) {
        return Permafrost.enabled() && cfg().permafrostBiomes.matches(id, hasTag);
    }

    /** Permafrost in the biome at pos. */
    private static boolean permafrostAt(LevelReader level, BlockPos pos) {
        Holder<Biome> biome = level.getBiome(pos);
        return biome.unwrapKey().map(key -> permafrost(tag -> biome.is(TagKey.create(Registries.BIOME, tag)), key.location()))
                .orElse(false);
    }

    /**
     * The water column from surface down freezes to the bottom. It starts at ice (vanilla froze the top) or at a
     * water plant or waterlogged block on top, which vanilla never freezes and which left holes in the ice. Only where
     * it is cold and dark enough; plain water on top is left to vanilla, which freezes it from the edges.
     */
    private static void freezeWater(LevelAccessor level, BlockPos surface, int flags) {
        BlockState top = level.getBlockState(surface);
        boolean plantOnTop = top.getFluidState().is(FluidTags.WATER) && !(top.getBlock() instanceof LiquidBlock);
        if (!top.is(Blocks.ICE) && !plantOnTop) return;
        BlockPos.MutableBlockPos pos = surface.mutable();
        if (top.is(Blocks.ICE)) pos.move(Direction.DOWN);
        for (int n = 0; n < MAX_FREEZE_DEPTH && pos.getY() > level.getMinBuildHeight(); n++, pos.move(Direction.DOWN)) {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().is(FluidTags.WATER)) return;
            if (level.getBiome(pos).value().warmEnoughToRain(pos) || level.getBrightness(LightLayer.BLOCK, pos) >= 10) return;
            set(level, pos, frozen(level, pos, state), flags);
        }
    }

    /**
     * Water and plants that live in it (seagrass, kelp, coral, sea pickles) become ice. Other blocks with water inside
     * (stairs, slabs, mangrove roots) lose the water and stay.
     */
    private static BlockState frozen(LevelAccessor level, BlockPos pos, BlockState state) {
        if (state.hasProperty(BlockStateProperties.WATERLOGGED) && !(state.getBlock() instanceof BushBlock)
                && !state.getCollisionShape(level, pos).isEmpty()) {
            return state.setValue(BlockStateProperties.WATERLOGGED, false);
        }
        return Blocks.ICE.defaultBlockState();
    }

    // ---- Dynamic Trees surface roots

    private static final Class<?> SURFACE_ROOT = findClass("com.dtteam.dynamictrees.block.branch.SurfaceRootBlock");

    private static Class<?> findClass(String name) {
        try {
            return Class.forName(name, false, Snow.class.getClassLoader());
        } catch (Throwable e) {
            return null;
        }
    }

    /** The low roots Dynamic Trees grows on the ground around a trunk; snow cannot lie on them. */
    static boolean isSurfaceRoot(BlockState state) {
        return SURFACE_ROOT != null && SURFACE_ROOT.isInstance(state.getBlock());
    }

    /**
     * The soil under a surface root becomes a snow block (under_roots), so roots do not leave green patches in the
     * snow: the root covers most of its block and the white soil shows around it.
     */
    private static void snowUnderRoot(LevelAccessor level, BlockPos root, int flags) {
        if (!level.getBiome(root).value().coldEnoughToSnow(root) || level.getBrightness(LightLayer.BLOCK, root) >= 10) return;
        BlockPos soil = root.below();
        BlockState state = level.getBlockState(soil);
        if ((state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) && state.isCollisionShapeFullBlock(level, soil)) {
            set(level, soil, Blocks.SNOW_BLOCK.defaultBlockState(), flags);
        }
    }
}
