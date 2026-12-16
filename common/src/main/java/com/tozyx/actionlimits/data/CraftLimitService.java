package com.tozyx.actionlimits.data;

import com.tozyx.actionlimits.api.CraftLimitRule;
import com.tozyx.actionlimits.rule.CraftLimitManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class CraftLimitService {
    private final CraftLimitManager craftLimitManager;
    private final PlayerCraftUsage playerCraftUsage;

    public CraftLimitService(CraftLimitManager craftLimitManager, PlayerCraftUsage playerCraftUsage){
        this.craftLimitManager = craftLimitManager;
        this.playerCraftUsage = playerCraftUsage;
    }
    //check player's craft record
    public boolean canCraft(UUID uuid, ResourceLocation recipeId){
        List<CraftLimitRule> rules = craftLimitManager.findByRecipe(recipeId);

        for (CraftLimitRule rule : rules) {
            int maxCraft = rule.maxCrafts();
            int craftNum = playerCraftUsage.getUsedCrafts(uuid, rule.id());
            if (craftNum >= maxCraft){
                return false;
            }
        }
        return true;
    }

    public void recordSuccessfulCraft(UUID uuid, ResourceLocation recipeId){
        List<CraftLimitRule> rules = craftLimitManager.findByRecipe(recipeId);

        for (CraftLimitRule rule : rules) {
            playerCraftUsage.recordCraft(uuid, rule.id());
        }
    }
}
