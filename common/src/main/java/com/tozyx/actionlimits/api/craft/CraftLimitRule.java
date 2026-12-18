package com.tozyx.actionlimits.api.craft;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Per-player crafting allowance for a world save.
 *
 * @param id persistent identifier shared by all targets of this rule
 * @param matcher selects the recipes or outputs covered by this rule
 * @param countUnit unit charged for manual crafting
 * @param limit non-negative allowance in the selected unit
 * @param automationPolicy behavior for crafts without a player
 */
public record CraftLimitRule(ResourceLocation id, CraftLimitMatcher matcher, CountUnit countUnit,
                             int limit, AutomationPolicy automationPolicy) {
    /** Existing registrations block matching automated crafts by default. */
    public CraftLimitRule(ResourceLocation id, CraftLimitMatcher matcher, CountUnit countUnit, int limit) {
        this(id, matcher, countUnit, limit, AutomationPolicy.DENY);
    }

    public CraftLimitRule {
        Objects.requireNonNull(id, "Rule ID must not be null");
        Objects.requireNonNull(matcher, "Matcher must not be null");
        Objects.requireNonNull(countUnit, "Count unit must not be null");
        Objects.requireNonNull(automationPolicy, "Automation policy must not be null");
        if (limit < 0) {
            throw new IllegalArgumentException("Limit must be non-negative");
        }
    }
}
