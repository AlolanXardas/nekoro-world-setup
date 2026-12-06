package dev.xardas.nekoroworldsetup.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Dirt that looks like snow, for the walls of hills and cliffs in snowy biomes and the ground under plants snow does
 * not cover (snow.json "snowy_walls"). In #minecraft:dirt, so plants stay on it. Drops dirt.
 */
public class SnowCoveredDirtBlock extends Block {
    public static final MapCodec<SnowCoveredDirtBlock> CODEC = simpleCodec(SnowCoveredDirtBlock::new);

    public SnowCoveredDirtBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return new ItemStack(Items.DIRT);
    }
}
