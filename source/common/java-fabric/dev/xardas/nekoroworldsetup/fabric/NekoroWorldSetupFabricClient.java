package dev.xardas.nekoroworldsetup.fabric;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;

import dev.xardas.nekoroworldsetup.block.WsBlocks;
import dev.xardas.nekoroworldsetup.client.SnowDecor;
import dev.xardas.nekoroworldsetup.client.SnowyPlantColors;

/** Client-only setup: the snowy plant's model, render layer and colors, and drawn snow on leaves, roofs and fences. */
public final class NekoroWorldSetupFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> dev.xardas.nekoroworldsetup.client.ShotTour.onClientTick());
        BlockRenderLayerMap.INSTANCE.putBlock(WsBlocks.SNOWY_PLANT, RenderType.cutout());
        ColorProviderRegistry.BLOCK.register(SnowyPlantColors::color, WsBlocks.SNOWY_PLANT);
        // tall plants above a snowy plant are frosted too; vanilla's colors exist only once the client has started
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            for (Block block : BuiltInRegistries.BLOCK) {
                BlockColor own = block instanceof DoublePlantBlock ? ColorProviderRegistry.BLOCK.get(block) : null;
                if (own != null) ColorProviderRegistry.BLOCK.register(SnowyPlantColors.upperHalf(own), block);
            }
        });
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelAfterBake().register((model, context) -> {
            ModelResourceLocation id = context.topLevelId();
            if (id == null || id.variant().equals("inventory")) return model;
            if (id.id().equals(WsBlocks.SNOWY_PLANT_ID)) return new SnowyPlantModel(model);
            SnowDecor.Kind kind = BuiltInRegistries.BLOCK.getOptional(id.id()).map(SnowDecor::kindOf).orElse(null);
            return kind == null ? model : new SnowDecorModel(model, kind);
        }));
    }
}
