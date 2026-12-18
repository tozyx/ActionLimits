package com.tozyx.actionlimits.internal.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.tozyx.actionlimits.ActionLimits.LOGGER;

public class PlayerCraftUsage extends SavedData {
    private static final String DATA_NAME = "actionlimits_craft";
    private static final String LEGACY_DATA_NAME = "craftlimits_usage";
    //minecraft factory
    private static final SavedData.Factory<PlayerCraftUsage> FACTORY = new SavedData.Factory<>(
            PlayerCraftUsage::new,
            PlayerCraftUsage::load,
            DataFixTypes.LEVEL
    );
    private final Map<UUID, Map<ResourceLocation, Integer>> usage = new HashMap<>();

    private static PlayerCraftUsage load(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains("players", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Missing or invalid players compound");
        }
        PlayerCraftUsage data = new PlayerCraftUsage();
        CompoundTag playerTag = tag.getCompound("players");

        for (String playerKey : playerTag.getAllKeys()) {
            UUID playerId = UUID.fromString(playerKey);
            if (!playerTag.contains(playerKey, Tag.TAG_COMPOUND)) {
                throw new IllegalArgumentException("Invalid usage compound for player: " + playerKey);
            }

            CompoundTag ruleTag = playerTag.getCompound(playerKey);
            Map<ResourceLocation, Integer> playerUsage = new HashMap<>();

            for (String ruleKey : ruleTag.getAllKeys()) {
                ResourceLocation ruleId = ResourceLocation.parse(ruleKey);
                if (ruleId == null) {
                    throw new IllegalArgumentException("Invalid rule ID for player " + playerKey + ": " + ruleKey);
                }
                if (!ruleTag.contains(ruleKey, Tag.TAG_INT)) {
                    throw new IllegalArgumentException("Usage must be an integer for rule: " + ruleKey);
                }

                int usedAmount = ruleTag.getInt(ruleKey);

                if (usedAmount < 0) {
                    throw new IllegalArgumentException("Usage must be non-negative for rule: " + ruleKey);
                }

                playerUsage.put(ruleId, usedAmount);
            }
            if (data.usage.putIfAbsent(playerId, playerUsage) != null) {
                throw new IllegalArgumentException("Duplicate player UUID: " + playerKey);
            }
        }
        LOGGER.debug("Loaded crafting usage data (players={})", data.usage.size());
        return data;
    }

    private static PlayerCraftUsage loadExisting(DimensionDataStorage storage, Path dataDirectory, String dataName) {
        PlayerCraftUsage data = storage.get(FACTORY, dataName);

        if (data != null) {
            return data;
        }

        Path file = dataDirectory.resolve(dataName + ".dat");

        if (Files.notExists(file)) {
            return null;
        }

        throw new IllegalStateException("Unable to load crafting usage data: " + file.toAbsolutePath()
                + ". See the preceding Minecraft log for details."
        );
    }

    public static PlayerCraftUsage get(MinecraftServer server) {
        DimensionDataStorage storage = server.overworld().getDataStorage();
        Path dataDirectory = server.getWorldPath(LevelResource.ROOT).resolve("data");
        PlayerCraftUsage data = loadExisting(storage, dataDirectory, DATA_NAME);

        if (data != null) {
            return data;
        }

        PlayerCraftUsage legacyData = loadExisting(storage, dataDirectory, LEGACY_DATA_NAME);
        PlayerCraftUsage created = new PlayerCraftUsage();

        if (legacyData != null) {
            // Copy legacy records so the old cached instance stays independent.
            for (Map.Entry<UUID, Map<ResourceLocation, Integer>> entry : legacyData.usage.entrySet()) {
                created.usage.put(entry.getKey(), new HashMap<>(entry.getValue()));
            }
            created.setDirty();
            LOGGER.info("Migrating crafting usage from {}.dat to {}.dat on next save",
                    LEGACY_DATA_NAME, DATA_NAME);
        } else {
            LOGGER.debug("Created new crafting usage data");
        }

        storage.set(DATA_NAME, created);
        return created;
    }

    //get player's used number (crafts or output amount)
    public int getUsedAmount(UUID uuid, ResourceLocation ruleId) {
        Objects.requireNonNull(uuid, "Player's uuid must not be null");
        Objects.requireNonNull(ruleId, "Craft limit rule must not be null");
        //get player craft map
        Map<ResourceLocation, Integer> playerUsage = usage.get(uuid);
        if (playerUsage == null) {
            return 0;
        }
        return playerUsage.getOrDefault(ruleId, 0);
    }

    //record craft limit by rule id and crafts count
//    public void recordCraft(UUID playerId, ResourceLocation ruleId){
//        Objects.requireNonNull(playerId, "Player's uuid must not be null");
//        Objects.requireNonNull(ruleId, "Craft limit rule must not be null");
//        //get player craft map or create an empty map
//        Map<ResourceLocation, Integer> playerUsage = usage.computeIfAbsent(playerId, id -> new HashMap<>());
//        int craftedNum = playerUsage.getOrDefault(ruleId, 0);
//        //record used crafting number
//        playerUsage.put(ruleId, Math.incrementExact(craftedNum));
//        //tell minecraft to save when saving
//        setDirty();
//    }
    //record crafts by output number
    public void addUsedAmount(UUID playerId, ResourceLocation ruleId, int amount) {
        Objects.requireNonNull(playerId, "Player ID must not be null");
        Objects.requireNonNull(ruleId, "Rule ID must not be null");
        if (amount <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        Map<ResourceLocation, Integer> playerUsage = usage.computeIfAbsent(playerId, id -> new HashMap<>());
        int craftedNum = playerUsage.getOrDefault(ruleId, 0);
        int updated = Math.addExact(craftedNum, amount);
        playerUsage.put(ruleId, updated);
        setDirty();
    }

    public void setUsedAmount(UUID playerId, ResourceLocation ruleId, int amount) {
        Objects.requireNonNull(playerId, "Player ID must not be null");
        Objects.requireNonNull(ruleId, "Rule ID must not be null");
        if (amount < 0) {
            throw new IllegalArgumentException("Amount must be non-negative");
        } else if (amount == 0) {
            resetUsedAmount(playerId, ruleId);
        } else {
            Map<ResourceLocation, Integer> playerUsage = usage.computeIfAbsent(playerId, id -> new HashMap<>());
            Integer previous = playerUsage.put(ruleId, amount);
            if (!Objects.equals(previous, amount)) {
                setDirty();
            }
        }
    }

    public void resetUsedAmount(UUID playerId, ResourceLocation ruleId) {
        Objects.requireNonNull(playerId, "Player ID must not be null");
        Objects.requireNonNull(ruleId, "Rule ID must not be null");

        Map<ResourceLocation, Integer> playerUsage = usage.get(playerId);
        if (playerUsage == null) {
            return;
        }
        //delete current ruleId map
        Integer removed = playerUsage.remove(ruleId);
        if (removed != null) {
            if (playerUsage.isEmpty()) {
                usage.remove(playerId);
            }
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag playerTag = new CompoundTag();
        for (Map.Entry<UUID, Map<ResourceLocation, Integer>> playerEntry : usage.entrySet()) {
            CompoundTag ruleTag = new CompoundTag();
            for (Map.Entry<ResourceLocation, Integer> ruleEntry : playerEntry.getValue().entrySet()) {
                ruleTag.putInt(ruleEntry.getKey().toString(), ruleEntry.getValue());
            }
            playerTag.put(playerEntry.getKey().toString(), ruleTag);
        }
        tag.put("players", playerTag);
        return tag;
    }
}
