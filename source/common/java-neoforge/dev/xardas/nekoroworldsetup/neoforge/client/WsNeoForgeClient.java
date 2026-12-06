package dev.xardas.nekoroworldsetup.neoforge.client;

import java.lang.reflect.Field;
import java.util.Map;

import net.minecraft.client.color.block.BlockColor;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;
import dev.xardas.nekoroworldsetup.block.WsBlocks;
import dev.xardas.nekoroworldsetup.client.SnowDecor;
import dev.xardas.nekoroworldsetup.client.SnowyPlantColors;

/** Client-only setup: the snowy plant's model and colors, and drawn snow on leaves, roofs and fences. */
public final class WsNeoForgeClient {
    private WsNeoForgeClient() { }

    public static void init(IEventBus modBus) {
        modBus.addListener((ModelEvent.ModifyBakingResult event) -> event.getModels().replaceAll((key, model) -> {
            if (key.variant().equals("inventory") || key.variant().equals("standalone")) return model;
            if (key.id().equals(WsBlocks.SNOWY_PLANT_ID)) return new SnowyPlantModel(model);
            SnowDecor.Kind kind = BuiltInRegistries.BLOCK.getOptional(key.id()).map(SnowDecor::kindOf).orElse(null);
            return kind == null ? model : new SnowDecorModel(model, kind);
        }));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                (net.neoforged.neoforge.client.event.ClientTickEvent.Post event) -> dev.xardas.nekoroworldsetup.client.ShotTour.onClientTick());
        modBus.addListener((RegisterColorHandlersEvent.Block event) -> event.register(SnowyPlantColors::color, WsBlocks.SNOWY_PLANT));
        // after every other mod: tall plants above a snowy plant are frosted too
        modBus.addListener(EventPriority.LOWEST, (RegisterColorHandlersEvent.Block event) -> frostUpperHalves(event));
    }

    /** NeoForge keeps the colors in a map by block; there is no getter, so it is read once here. */
    @SuppressWarnings("unchecked")
    private static void frostUpperHalves(RegisterColorHandlersEvent.Block event) {
        Map<Block, BlockColor> colors;
        try {
            Field field = BlockColors.class.getDeclaredField("blockColors");
            field.setAccessible(true);
            colors = (Map<Block, BlockColor>) field.get(event.getBlockColors());
        } catch (ReflectiveOperationException | ClassCastException e) {
            NekoroWorldSetup.LOGGER.warn("Tall plants in snow keep their color: {}", e.toString());
            return;
        }
        for (Block block : BuiltInRegistries.BLOCK) {
            BlockColor own = block instanceof DoublePlantBlock ? colors.get(block) : null;
            if (own != null) event.register(SnowyPlantColors.upperHalf(own), block);
        }
    }
}
