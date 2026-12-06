package dev.xardas.nekoroworldsetup.block;

import java.util.function.BiConsumer;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import dev.xardas.nekoroworldsetup.NekoroWorldSetup;

/** The mod's blocks, made by snow.json. They have no items: players never place them. */
public final class WsBlocks {
    public static final ResourceLocation SNOWY_PLANT_ID = ResourceLocation.fromNamespaceAndPath(NekoroWorldSetup.MOD_ID, "snowy_plant");
    public static final ResourceLocation SNOWY_DIRT_ID = ResourceLocation.fromNamespaceAndPath(NekoroWorldSetup.MOD_ID, "snowy_dirt");

    public static SnowyPlantBlock SNOWY_PLANT;
    public static SnowCoveredDirtBlock SNOWY_DIRT;
    public static BlockEntityType<SnowyPlantBlockEntity> SNOWY_PLANT_ENTITY;

    private WsBlocks() { }

    public static void registerBlocks(BiConsumer<ResourceLocation, Block> registry) {
        // the same properties as vanilla snow layers
        SNOWY_PLANT = new SnowyPlantBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).replaceable().forceSolidOff()
                .randomTicks().strength(0.1F).requiresCorrectToolForDrops().sound(SoundType.SNOW)
                .isViewBlocking((state, level, pos) -> state.getValue(SnowyPlantBlock.LAYERS) >= 8)
                .pushReaction(PushReaction.DESTROY));
        SNOWY_DIRT = new SnowCoveredDirtBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.5F).sound(SoundType.SNOW));
        registry.accept(SNOWY_PLANT_ID, SNOWY_PLANT);
        registry.accept(SNOWY_DIRT_ID, SNOWY_DIRT);
    }

    public static void registerBlockEntities(BiConsumer<ResourceLocation, BlockEntityType<?>> registry) {
        SNOWY_PLANT_ENTITY = BlockEntityType.Builder.of(SnowyPlantBlockEntity::new, SNOWY_PLANT).build(null);
        registry.accept(SNOWY_PLANT_ID, SNOWY_PLANT_ENTITY);
    }
}
