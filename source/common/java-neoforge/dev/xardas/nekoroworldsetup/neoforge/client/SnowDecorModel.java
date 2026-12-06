package dev.xardas.nekoroworldsetup.neoforge.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;

import dev.xardas.nekoroworldsetup.client.SnowDecor;

/**
 * Draws SnowDecor's snow: white leaves in snowy biomes and under snow, and snowy stairs, slabs, fences and walls (the
 * same quads with snow textures, in the block's own layers).
 */
public final class SnowDecorModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<Boolean> SNOW = new ModelProperty<>();

    private final SnowDecor.Kind kind;

    public SnowDecorModel(BakedModel model, SnowDecor.Kind kind) {
        super(model);
        this.kind = kind;
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData modelData) {
        ModelData data = super.getModelData(level, pos, state, modelData);
        return SnowDecor.active(kind, level, pos) ? data.derive().with(SNOW, true).build() : data;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data,
                                    @Nullable RenderType renderType) {
        List<BakedQuad> own = super.getQuads(state, side, rand, data, renderType);
        if (state == null || !Boolean.TRUE.equals(data.get(SNOW)) || own.isEmpty()) return own;
        List<BakedQuad> out = new ArrayList<>(own.size() * 2);
        for (BakedQuad quad : own) {
            if (kind == SnowDecor.Kind.LEAVES) out.add(SnowDecor.whiteLeaf(quad));
            else out.addAll(SnowDecor.snowy(state, quad));
        }
        return out;
    }
}
