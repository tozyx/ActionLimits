package com.tozyx.actionlimits.data;

import com.tozyx.actionlimits.api.CraftLimitRule;
import com.tozyx.actionlimits.rule.CraftLimitManager;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class PlayerCraftUsage extends SavedData {
    private static final String DATA_NAME = "actionlimits_craft";
    private static final String LEGACY_DATA_NAME = "craftlimits_usage";
    private final Map<UUID, Map<ResourceLocation, Integer>> usage = new HashMap<>();
    //get player's used number
    public int getUsedCrafts(UUID uuid, ResourceLocation ruleId){
        Objects.requireNonNull(uuid, "Player's uuid must not be null");
        Objects.requireNonNull(ruleId, "Craft limit rule must not be null");
        //get player craft map
        Map<ResourceLocation, Integer> playerUsage = usage.get(uuid);
        if (playerUsage == null){return 0;}
        return playerUsage.getOrDefault(ruleId, 0);
    }
    //record craft limit by rule id
    public void recordCraft(UUID uuid, ResourceLocation ruleId){
        Objects.requireNonNull(uuid, "Player's uuid must not be null");
        Objects.requireNonNull(ruleId, "Craft limit rule must not be null");
        //get player craft map or create an empty map
        Map<ResourceLocation, Integer> playerUsage = usage.computeIfAbsent(uuid, id -> new HashMap<>());
        int craftedNum = playerUsage.getOrDefault(ruleId, 0);
        //record used crafting number
        playerUsage.put(ruleId, Math.incrementExact(craftedNum));
        //tell minecraft to save when saving
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag playerTag = new CompoundTag();
        for (Map.Entry<UUID, Map<ResourceLocation, Integer>> playerEntry : usage.entrySet()){
            CompoundTag ruleTag = new CompoundTag();
            for (Map.Entry<ResourceLocation, Integer> ruleEntry : playerEntry.getValue().entrySet()){
                ruleTag.putInt(ruleEntry.getKey().toString(), ruleEntry.getValue());
            }
            playerTag.put(playerEntry.getKey().toString(), ruleTag);
        }
        tag.put("players", playerTag);
        return tag;
    }

    private static PlayerCraftUsage load(CompoundTag tag, HolderLookup.Provider registries){
        PlayerCraftUsage data = new PlayerCraftUsage();
        CompoundTag playerTag = tag.getCompound("players");
        for (String playerKey : playerTag.getAllKeys()){
            UUID playerId = UUID.fromString(playerKey);
            CompoundTag ruleTag = playerTag.getCompound(playerKey);
            Map<ResourceLocation, Integer> playerUsage = new HashMap<>();
            for (String ruleKey : ruleTag.getAllKeys()){
                ResourceLocation ruleId = ResourceLocation.parse(ruleKey);
                int usedCrafts = ruleTag.getInt(ruleKey);

                playerUsage.put(ruleId, usedCrafts);
            }
            data.usage.put(playerId, playerUsage);
        }
        return data;
    }
    //minecraft factory
    private static final SavedData.Factory<PlayerCraftUsage> FACTORY = new SavedData.Factory<>(
            PlayerCraftUsage::new,
            PlayerCraftUsage::load,
            null
    );

    public static PlayerCraftUsage get(MinecraftServer server) {
        DimensionDataStorage storage = server.overworld().getDataStorage();
        PlayerCraftUsage data = storage.get(FACTORY, DATA_NAME);
        if (data != null) {
            return data;
        }

        PlayerCraftUsage legacyData = storage.get(FACTORY, LEGACY_DATA_NAME);
        data = new PlayerCraftUsage();
        if (legacyData != null) {
            // Copy legacy records so the old cached instance stays independent.
            for (Map.Entry<UUID, Map<ResourceLocation, Integer>> entry
                    : legacyData.usage.entrySet()) {
                data.usage.put(entry.getKey(), new HashMap<>(entry.getValue()));
            }
            data.setDirty();
        }

        storage.set(DATA_NAME, data);
        return data;
    }
}
