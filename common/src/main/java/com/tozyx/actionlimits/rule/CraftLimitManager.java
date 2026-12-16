package com.tozyx.actionlimits.rule;

import com.tozyx.actionlimits.api.CraftLimitRule;
import net.minecraft.resources.ResourceLocation;

import javax.swing.*;
import java.util.*;

public class CraftLimitManager {
    private final Map<ResourceLocation, CraftLimitRule> rules = new HashMap<>();

    //add new recipe rule
    public void register(CraftLimitRule rule){
        //check parameters not null
        Objects.requireNonNull(rule, "Rule must not be null");
        //check id existence
        ResourceLocation ruleId = rule.id();
        if (rules.containsKey(ruleId)) {
            throw new IllegalArgumentException("Duplicate rule Id: " + ruleId);
        }
        rules.put(ruleId, rule);
        }
    //find limit rule by recipeId
    public List<CraftLimitRule> findByRecipe(ResourceLocation recipeId){
        Objects.requireNonNull(recipeId, "recipeId must not be null");
        List<CraftLimitRule> ruleMatch = new ArrayList<>();
        for (CraftLimitRule r : rules.values()) {
            if (r.RecipeId().equals(recipeId)) {
                ruleMatch.add(r);
            }
        }
        return List.copyOf(ruleMatch);
    }

    //find recipe rule by ruleId(key)
    public Optional<CraftLimitRule> findById(ResourceLocation ruleId){
        Objects.requireNonNull(ruleId, "ruleId must not be null");
        return Optional.ofNullable(rules.get(ruleId));
    }
}
