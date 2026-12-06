package dev.xardas.nekoroworldsetup.neoforge.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import dev.xardas.nekoroworldsetup.block.SnowyPlantBlockEntity;

/** A snow layer model that also draws the plant kept in the block entity, in the cutout layer for both. */
public final class SnowyPlantModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BlockState> PLANT = new ModelProperty<>();
    private static final ChunkRenderTypeSet CUTOUT = ChunkRenderTypeSet.of(RenderType.cutout());

    public SnowyPlantModel(BakedModel snow) {
        super(snow);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        BlockState plant = SnowyPlantBlockEntity.plantAt(level, pos);
        return plant == null ? modelData : ModelData.builder().with(PLANT, plant).build();
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        return CUTOUT;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> snow = super.getQuads(state, side, rand, data, renderType);
        BlockState plant = data.get(PLANT);
        if (plant == null) return snow;
        BakedModel model = Minecraft.getInstance().getBlockRenderer().getBlockModel(plant);
        List<BakedQuad> quads = model.getQuads(plant, side, rand, ModelData.EMPTY, null);
        if (quads.isEmpty()) return snow;
        List<BakedQuad> all = new ArrayList<>(snow.size() + quads.size());
        all.addAll(snow);
        all.addAll(quads);
        return all;
    }
}
