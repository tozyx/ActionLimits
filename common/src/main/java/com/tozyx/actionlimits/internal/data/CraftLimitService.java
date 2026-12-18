package com.tozyx.actionlimits.internal.data;

import com.tozyx.actionlimits.api.craft.AutomationPolicy;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftUsageSnapshot;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class CraftLimitService {
    private final CraftLimitManager craftLimitManager;
    private final PlayerCraftUsage playerCraftUsage;

    public CraftLimitService(CraftLimitManager craftLimitManager, PlayerCraftUsage playerCraftUsage) {
        this.craftLimitManager = craftLimitManager;
        this.playerCraftUsage = playerCraftUsage;
    }

    //check player's craft record
    public boolean canCraft(UUID uuid, ResourceLocation recipeId, ItemStack output) {
        List<CraftLimitRule> rules = craftLimitManager.findByMatcher(recipeId, output);

        for (CraftLimitRule rule : rules) {
            int used = playerCraftUsage.getUsedAmount(uuid, rule.id());
            int remaining = rule.limit() - used;
            int cost = rule.countUnit().cost(output);
            if (cost > remaining) {
                return false;
            }
        }
        return true;
    }

    public boolean canAutomatedCraft(ResourceLocation recipeId, ItemStack output) {
        for (CraftLimitRule rule : craftLimitManager.findByMatcher(recipeId, output)) {
            if (rule.automationPolicy() == AutomationPolicy.DENY) {
                return false;
            }
        }
        return true;
    }

    public void recordSuccessfulCraft(UUID playerId, ResourceLocation recipeId, ItemStack output) {
        List<CraftLimitRule> rules = craftLimitManager.findByMatcher(recipeId, output);

        for (CraftLimitRule rule : rules) {
            int cost = rule.countUnit().cost(output);
            playerCraftUsage.addUsedAmount(playerId, rule.id(), cost);
        }
    }

    private CraftLimitRule requireRule(ResourceLocation ruleId) {
        return craftLimitManager.findById(ruleId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unknown craft limit rule: " + ruleId
                ));
    }

    public int getUsedAmount(UUID playerId, ResourceLocation ruleId) {
        requireRule(ruleId);
        return playerCraftUsage.getUsedAmount(playerId, ruleId);
    }

    public Optional<CraftUsageSnapshot> getUsage(UUID playerId, ResourceLocation ruleId) {
        return craftLimitManager.findById(ruleId).map(rule -> new CraftUsageSnapshot(
                rule.id(), rule.countUnit(), playerCraftUsage.getUsedAmount(playerId, ruleId), rule.limit()));
    }

    public int getRemainingAmount(UUID playerId, ResourceLocation ruleId) {
        return getUsage(playerId, ruleId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown craft limit rule: " + ruleId))
                .remaining();
    }

    public void setUsedAmount(UUID playerId, ResourceLocation ruleId, int amount) {
        CraftLimitRule rule = requireRule(ruleId);
        if (amount > rule.limit()) {
            throw new IllegalArgumentException(
                    "Amount exceeds the rule limit: " + rule.limit()
            );
        }
        playerCraftUsage.setUsedAmount(playerId, ruleId, amount);
    }

    public void resetUsedAmount(UUID playerId, ResourceLocation ruleId) {
        requireRule(ruleId);
        playerCraftUsage.resetUsedAmount(playerId, ruleId);
    }
}
