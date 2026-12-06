package dev.xardas.nekoroworldsetup.block;

import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps the plant inside a {@link SnowyPlantBlock}; clients get it too, to draw it. */
public class SnowyPlantBlockEntity extends BlockEntity {
    private static final String PLANT = "plant";

    private @Nullable BlockState plant;

    public SnowyPlantBlockEntity(BlockPos pos, BlockState state) {
        super(WsBlocks.SNOWY_PLANT_ENTITY, pos, state);
    }

    public @Nullable BlockState plant() {
        return plant;
    }

    public void setPlant(BlockState plant) {
        this.plant = plant;
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (plant != null) tag.put(PLANT, NbtUtils.writeBlockState(plant));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        BlockState old = plant;
        plant = tag.contains(PLANT) ? NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound(PLANT)) : null;
        if (plant != null && plant.isAir()) plant = null;
        // on clients the block is drawn again with the plant
        if (level != null && level.isClientSide() && !Objects.equals(old, plant)) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** Block entity data for a chunk that is still generating; it becomes the block entity when the chunk is done. */
    public static CompoundTag pendingTag(BlockPos pos, BlockState plant) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", WsBlocks.SNOWY_PLANT_ID.toString());
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        tag.put(PLANT, NbtUtils.writeBlockState(plant));
        return tag;
    }

    /** The plant inside the snow at pos, or null. */
    public static @Nullable BlockState plantAt(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SnowyPlantBlockEntity entity ? entity.plant : null;
    }
}
