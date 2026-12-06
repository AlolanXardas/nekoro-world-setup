package dev.xardas.nekoroworldsetup.client;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import dev.xardas.nekoroworldsetup.block.SnowyPlantBlock;
import dev.xardas.nekoroworldsetup.block.SnowyPlantBlockEntity;

/**
 * The plant inside a snow layer: plants colored by the biome (grass, ferns) look frosted, halfway to white. Plants
 * with their own colors (flowers) keep them; snow quads have no tint.
 */
public final class SnowyPlantColors {
    private SnowyPlantColors() { }

    public static int color(BlockState state, @Nullable BlockAndTintGetter level, @Nullable BlockPos pos, int tint) {
        if (level == null || pos == null || tint < 0) return -1;
        BlockState plant = SnowyPlantBlockEntity.plantAt(level, pos);
        if (plant == null) return -1;
        int color = Minecraft.getInstance().getBlockColors().getColor(plant, level, pos, tint);
        return color == -1 ? -1 : frost(color);
    }

    /** Frost: halfway to white. */
    public static int frost(int color) {
        int r = ((color >> 16 & 0xFF) + 255) / 2;
        int g = ((color >> 8 & 0xFF) + 255) / 2;
        int b = ((color & 0xFF) + 255) / 2;
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /**
     * The color of a tall plant's upper half, frosted like the lower half when that half is inside a snowy plant block.
     * Wraps the plant's own color (each loader finds it in its own way).
     */
    public static BlockColor upperHalf(BlockColor own) {
        return (state, level, pos, tint) -> {
            int color = own.getColor(state, level, pos, tint);
            if (color == -1 || level == null || pos == null || !state.hasProperty(DoublePlantBlock.HALF)
                    || state.getValue(DoublePlantBlock.HALF) != DoubleBlockHalf.UPPER) return color;
            return level.getBlockState(pos.below()).getBlock() instanceof SnowyPlantBlock ? frost(color) : color;
        };
    }
}
