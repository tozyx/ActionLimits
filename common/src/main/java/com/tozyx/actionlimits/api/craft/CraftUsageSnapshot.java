package com.tozyx.actionlimits.api.craft;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;

/**
 * Immutable usage of one rule for one player at the time of a query.
 *
 * @param ruleId persistent rule identifier
 * @param countUnit unit shared by used, limit and remaining
 * @param used historical usage, possibly above a newly lowered limit
 * @param limit current allowance, including zero
 */
public record CraftUsageSnapshot(ResourceLocation ruleId, CountUnit countUnit, int used, int limit) {
    public CraftUsageSnapshot {
        Objects.requireNonNull(ruleId, "Rule ID must not be null");
        Objects.requireNonNull(countUnit, "Count unit must not be null");
        if (used < 0 || limit < 0) {
            throw new IllegalArgumentException("Usage and limit must be non-negative");
        }
    }

    /** Returns the remaining allowance, clamped to zero. */
    public int remaining() {
        return Math.max(0, limit - used);
    }

    /** A non-exhausted allowance may still be too small for a whole output stack. */
    public boolean isExhausted() {
        return used >= limit;
    }
}
