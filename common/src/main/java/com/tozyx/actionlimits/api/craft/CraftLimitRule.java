package com.tozyx.actionlimits.api.craft;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Define player lifetime crafting limit for a recipe.
 * <p>Each successful recipe execution consutes one use,
 * regardless of the number of results.
 *
 * @param id      the unique rule identifier used to track each player's usage;
 * @param matcher matcher the condition that determines which crafts consume this rule's allowance;
 * @param limit   the maximum number of crafts allowed.
 *
 **/
public record CraftLimitRule(ResourceLocation id, CraftLimitMatcher matcher, CountUnit countUnit, int limit) {
    public CraftLimitRule {
        //check parameter
        Objects.requireNonNull(id, "rule id can't be NULL");
        Objects.requireNonNull(matcher, "matcher can't be NULL");
        Objects.requireNonNull(countUnit, "countUnit can't be null");
        if (limit < 0) {
            throw new IllegalArgumentException("maximum craft number must be non-negative");
        }
    }

}
