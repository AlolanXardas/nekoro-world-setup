package dev.xardas.nekoroworldsetup.fabric;

import java.util.function.Supplier;

import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import dev.xardas.nekoroworldsetup.block.SnowyPlantBlockEntity;

/** A snow layer model that also draws the plant kept in the block entity. */
public final class SnowyPlantModel extends ForwardingBakedModel {
    public SnowyPlantModel(BakedModel snow) {
        this.wrapped = snow;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
        super.emitBlockQuads(level, state, pos, random, context);
        BlockState plant = SnowyPlantBlockEntity.plantAt(level, pos);
        if (plant != null) Minecraft.getInstance().getBlockRenderer().getBlockModel(plant).emitBlockQuads(level, plant, pos, random, context);
    }
}
