package dev.xardas.nekoroworldsetup.fabric;

import java.util.function.Supplier;

import net.fabricmc.fabric.api.renderer.v1.RendererAccess;
import net.fabricmc.fabric.api.renderer.v1.material.RenderMaterial;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.renderer.v1.model.ForwardingBakedModel;
import net.fabricmc.fabric.api.renderer.v1.render.RenderContext;
import net.fabricmc.fabric.api.renderer.v1.model.SpriteFinder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;

import dev.xardas.nekoroworldsetup.client.SnowDecor;

/**
 * Draws SnowDecor's snow: white leaves in snowy biomes and under snow, and snowy stairs, slabs, fences and walls (the
 * model's quads with snow textures).
 */
public final class SnowDecorModel extends ForwardingBakedModel {
    private static final Direction[] SIDES = {null, Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static RenderMaterial normal;

    private final SnowDecor.Kind kind;

    public SnowDecorModel(BakedModel model, SnowDecor.Kind kind) {
        this.wrapped = model;
        this.kind = kind;
    }

    @Override
    public boolean isVanillaAdapter() {
        return false;
    }

    @Override
    public void emitBlockQuads(BlockAndTintGetter level, BlockState state, BlockPos pos, Supplier<RandomSource> random, RenderContext context) {
        boolean snowy = SnowDecor.active(kind, level, pos);
        if (snowy && kind == SnowDecor.Kind.LEAVES) {
            // white leaves: the same quads with the white texture and no biome color
            TextureAtlasSprite white = SnowDecor.leavesSprite();
            SpriteFinder finder = SpriteFinder.get(Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS));
            context.pushTransform(quad -> {
                TextureAtlasSprite from = finder.find(quad);
                for (int i = 0; i < 4; i++) {
                    quad.uv(i, white.getU(SnowDecor.relU(from, quad.u(i))), white.getV(SnowDecor.relV(from, quad.v(i))));
                }
                quad.colorIndex(-1);
                return true;
            });
            super.emitBlockQuads(level, state, pos, random, context);
            context.popTransform();
            return;
        }
        if (!snowy) {
            super.emitBlockQuads(level, state, pos, random, context);
            return;
        }
        // snowy stairs, slabs, fences and walls: the model's quads with snow textures
        RenderMaterial material = material();
        QuadEmitter emitter = context.getEmitter();
        for (Direction side : SIDES) {
            for (BakedQuad quad : wrapped.getQuads(state, side, random.get())) {
                for (BakedQuad part : SnowDecor.snowy(state, quad)) emitter.fromVanilla(part, material, side).emit();
            }
        }
    }

    private RenderMaterial material() {
        if (normal == null) normal = RendererAccess.INSTANCE.getRenderer().materialFinder().find();
        return normal;
    }
}
