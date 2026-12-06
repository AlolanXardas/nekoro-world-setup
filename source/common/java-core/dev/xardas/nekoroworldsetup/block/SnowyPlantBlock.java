package dev.xardas.nekoroworldsetup.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * A snow layer with a plant inside it (grass, a flower, the lower half of a tall plant), kept in its block entity
 * and drawn together with the snow. When the snow melts or is dug away, the plant is back.
 */
public class SnowyPlantBlock extends SnowLayerBlock implements EntityBlock {
    public static final MapCodec<SnowyPlantBlock> CODEC = simpleCodec(SnowyPlantBlock::new);

    /** The plant of a block a player is breaking, from playerWillDestroy (block entity still there) to destroy. */
    private static final ThreadLocal<BlockState> BREAKING = new ThreadLocal<>();
    private static final ThreadLocal<BlockPos> BREAKING_POS = new ThreadLocal<>();

    public SnowyPlantBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public MapCodec codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SnowyPlantBlockEntity(pos, state);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // vanilla melts snow next to light: the plant stays
        if (level.getBrightness(LightLayer.BLOCK, pos) > 11) {
            dropResources(state, level, pos);
            uncover(level, pos);
            return;
        }
        super.randomTick(state, level, pos, random);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        BREAKING.set(SnowyPlantBlockEntity.plantAt(level, pos));
        BREAKING_POS.set(pos.immutable());
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        BlockState plant = BREAKING.get();
        boolean mine = pos.equals(BREAKING_POS.get());
        BREAKING.remove();
        BREAKING_POS.remove();
        if (mine && plant != null && !level.isClientSide()) place(level, pos, plant);
        super.destroy(level, pos, state);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(Items.SNOW);
    }

    /** The snow is gone: the plant takes its place, or air when it cannot stand there. */
    public static void uncover(LevelAccessor level, BlockPos pos) {
        BlockState plant = SnowyPlantBlockEntity.plantAt(level, pos);
        level.removeBlock(pos, false);
        if (plant != null) place(level, pos, plant);
    }

    private static void place(LevelAccessor level, BlockPos pos, BlockState plant) {
        if (!level.getBlockState(pos).canBeReplaced() || !plant.canSurvive(level, pos)) return;
        if (plant.getBlock() instanceof DoublePlantBlock && plant.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && plant.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER) {
            if (!level.getBlockState(pos.above()).canBeReplaced()) return;
            DoublePlantBlock.placeAt(level, plant, pos, Block.UPDATE_ALL);
        } else {
            level.setBlock(pos, plant, Block.UPDATE_ALL);
        }
    }
}
