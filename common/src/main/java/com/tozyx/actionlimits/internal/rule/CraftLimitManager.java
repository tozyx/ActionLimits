package com.tozyx.actionlimits.internal.rule;

import com.tozyx.actionlimits.api.craft.CraftLimitMatcher;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.*;

import static com.tozyx.actionlimits.ActionLimits.LOGGER;

public class CraftLimitManager {
    //[ruleId ruleMap[ruleId recipeId countType maxNum]]
    private final Map<ResourceLocation, CraftLimitRule> rules = new HashMap<>();

    // Rules indexed by recipe ID.
    private final Map<ResourceLocation, List<CraftLimitRule>> recipeIndex = new HashMap<>();

    // Rules indexed by output item ID.
    private final Map<ResourceLocation, List<CraftLimitRule>> outputIndex = new HashMap<>();

    // Custom rules that cannot be indexed directly.
    private final List<CraftLimitRule> customRules = new ArrayList<>();

    private boolean frozen;

    public int size() {
        return rules.size();
    }

    void freeze() {
        frozen = true;
    }

    public void register(CraftLimitRule rule) {
        if (frozen) {
            throw new IllegalStateException("Craft rule registration is closed");
        }
        Objects.requireNonNull(rule, "Rule must not be null");
        //check id existence
        ResourceLocation ruleId = rule.id();
        if (rules.containsKey(ruleId)) {
            throw new IllegalArgumentException("Duplicate rule Id: " + ruleId);
        }

        CraftLimitMatcher matcher = rule.matcher();
        rules.put(ruleId, rule);
        if (matcher instanceof RecipeMatcher(Set<ResourceLocation> recipeIds)) {
            // Register recipe index.
            for (ResourceLocation recipeId : recipeIds) {
                recipeIndex.computeIfAbsent(
                        recipeId, id -> new ArrayList<>()
                ).add(rule);
            }
        } else if (matcher instanceof OutputItemMatcher(Set<ResourceLocation> itemIds)) {
            // Register output index.
            for (ResourceLocation itemId : itemIds) {
                outputIndex.computeIfAbsent(
                        itemId, id -> new ArrayList<>()
                ).add(rule);
            }
        } else {
            // Register custom matcher.
            customRules.add(rule);
        }
        LOGGER.debug("Registered crafting rule {} with unit {} and limit {}",
                ruleId, rule.countUnit(), rule.limit());
    }

    //find limit rule by recipeId or outputItem
    public List<CraftLimitRule> findByMatcher(ResourceLocation recipeId, ItemStack output) {
        Objects.requireNonNull(recipeId, "recipeId must not be null");
        Objects.requireNonNull(output, "output must not be null");

        //recipe rules
        List<CraftLimitRule> matches = new ArrayList<>(recipeIndex.getOrDefault(recipeId, List.of()));

        //item rules
        if (!output.isEmpty()) {
            ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(output.getItem());
            matches.addAll(outputIndex.getOrDefault(itemId, List.of()));
        }
        //custom rules
        for (CraftLimitRule rule : customRules) {
            if (rule.matcher().matches(recipeId, output)) {
                matches.add(rule);
            }
        }

        return List.copyOf(matches);
    }

    //find recipe rule by ruleId(key)
    public Optional<CraftLimitRule> findById(ResourceLocation ruleId) {
        Objects.requireNonNull(ruleId, "ruleId must not be null");
        return Optional.ofNullable(rules.get(ruleId));
    }

    /**
     * Returns an immutable snapshot of all registered crafting rules.
     *
     * @return all registered crafting rules
     */
    public Collection<CraftLimitRule> getRules() {
        return List.copyOf(rules.values());
    }
}
