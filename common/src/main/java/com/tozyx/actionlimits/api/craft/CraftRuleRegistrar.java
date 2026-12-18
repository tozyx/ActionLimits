package com.tozyx.actionlimits.api.craft;

@FunctionalInterface
public interface CraftRuleRegistrar {
    /**
     * Registers one rule on the callback thread before this callback returns.
     * @param rule rule with an ID unique across all providers
     * @throws IllegalArgumentException if the rule ID is already registered
     * @throws IllegalStateException if called outside the callback or from another thread
     */
    void register(CraftLimitRule rule);
}
