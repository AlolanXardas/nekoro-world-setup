package dev.xardas.nekoroworldsetup;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Saved with the world: whether the first start already ran, which players have joined before, and the wrapping
 * border set by /n border (NaN = use world.json), and the game rule values from start.json set last in this world
 * (rulesKnown = false for worlds from before WS 8).
 */
final class SetupData extends SavedData {
    boolean worldSetupDone;
    double borderRadius = Double.NaN;
    double borderCenterX = Double.NaN;
    double borderCenterZ = Double.NaN;
    final Set<UUID> joined = new HashSet<>();
    boolean rulesKnown;
    final Map<String, String> appliedRules = new LinkedHashMap<>();

    static SetupData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SetupData::new, SetupData::load, null), NekoroWorldSetup.MOD_ID);
    }

    private static SetupData load(CompoundTag tag, HolderLookup.Provider registries) {
        SetupData data = new SetupData();
        data.worldSetupDone = tag.getBoolean("world_setup_done");
        for (Tag t : tag.getList("joined", Tag.TAG_INT_ARRAY)) data.joined.add(NbtUtils.loadUUID(t));
        if (tag.contains("applied_rules")) {
            data.rulesKnown = true;
            CompoundTag rules = tag.getCompound("applied_rules");
            for (String key : rules.getAllKeys()) data.appliedRules.put(key, rules.getString(key));
        }
        if (tag.contains("border_radius")) {
            data.borderRadius = tag.getDouble("border_radius");
            data.borderCenterX = tag.getDouble("border_center_x");
            data.borderCenterZ = tag.getDouble("border_center_z");
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("world_setup_done", worldSetupDone);
        ListTag list = new ListTag();
        for (UUID id : joined) list.add(NbtUtils.createUUID(id));
        tag.put("joined", list);
        if (rulesKnown) {
            CompoundTag rules = new CompoundTag();
            appliedRules.forEach(rules::putString);
            tag.put("applied_rules", rules);
        }
        if (!Double.isNaN(borderRadius)) {
            tag.putDouble("border_radius", borderRadius);
            tag.putDouble("border_center_x", borderCenterX);
            tag.putDouble("border_center_z", borderCenterZ);
        }
        return tag;
    }
}
