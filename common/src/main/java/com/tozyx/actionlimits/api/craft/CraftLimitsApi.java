package com.tozyx.actionlimits.api.craft;

import com.tozyx.actionlimits.internal.rule.RuleRegistrationRegistry;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Register providers during mod initialization. Run queries on the server thread once
 * the overworld is available. World startup initializes rules and usage. An earlier query can trigger the same initialization.
 * Initialization failures propagate to the caller. All arguments must be non-null.
 */
public final class CraftLimitsApi {
    private CraftLimitsApi() {
    }

    /**
     * Registers a provider during mod initialization, before the first server context is built.
     * Providers run synchronously in registration order for each new context, including retries.
     * Do not retain the registrar or access the server context from the callback.
     *
     * @param providerId unique ID of this provider, independent of its rule IDs
     * @param callback registers rules for each new server context
     * @throws IllegalArgumentException if this provider ID is already registered
     * @throws IllegalStateException if provider registration has closed
     */
    public static void registerRules(ResourceLocation providerId, Consumer<CraftRuleRegistrar> callback) {
        RuleRegistrationRegistry.global().register(providerId, callback);
    }

    /** Looks up a rule by its persistent ID. Unknown IDs return an empty optional. */
    public static Optional<CraftLimitRule> findRule(MinecraftServer server, ResourceLocation ruleId) {
        Objects.requireNonNull(ruleId, "Rule ID must not be null");
        return ActionLimitsRuntime.getRuleManager(server).findById(ruleId);
    }

    /** Returns an unmodifiable snapshot of all registered rules in unspecified order. */
    public static Collection<CraftLimitRule> getRules(MinecraftServer server) {
        return ActionLimitsRuntime.getRuleManager(server).getRules();
    }

    /**
     * Returns an unmodifiable list of all matches for one craft, in unspecified order.
     * @throws IllegalArgumentException if the output stack is empty
     */
    public static List<CraftLimitRule> findMatchingRules(
            MinecraftServer server, ResourceLocation recipeId, ItemStack output) {
        validateCraft(recipeId, output);
        return ActionLimitsRuntime.getRuleManager(server).findByMatcher(recipeId, output);
    }

    /**
     * Returns an empty optional only for an unknown rule. A registered rule with no
     * player record has zero usage. Query again after crafting to get updated values.
     */
    public static Optional<CraftUsageSnapshot> getUsage(
            MinecraftServer server, UUID playerId, ResourceLocation ruleId) {
        Objects.requireNonNull(playerId, "Player ID must not be null");
        Objects.requireNonNull(ruleId, "Rule ID must not be null");
        return ActionLimitsRuntime.getCraftLimitService(server).getUsage(playerId, ruleId);
    }

    /**
     * Checks only Action Limits for one craft without reserving or consuming allowance.
     * All matching rules must allow the full output. No matches means allowed.
     * @throws IllegalArgumentException if the output stack is empty
     */
    public static boolean canCraft(
            MinecraftServer server, UUID playerId, ResourceLocation recipeId, ItemStack output) {
        Objects.requireNonNull(playerId, "Player ID must not be null");
        validateCraft(recipeId, output);
        return ActionLimitsRuntime.getCraftLimitService(server).canCraft(playerId, recipeId, output);
    }

    /**
     * Checks a playerless craft without consuming player usage. Any matching DENY rule blocks it.
     * Custom machines must check the actual output before consuming inputs or delivering items.
     * @throws IllegalArgumentException if the output stack is empty
     */
    public static boolean canAutomatedCraft(MinecraftServer server, ResourceLocation recipeId, ItemStack output) {
        validateCraft(recipeId, output);
        return ActionLimitsRuntime.getCraftLimitService(server).canAutomatedCraft(recipeId, output);
    }

    private static void validateCraft(ResourceLocation recipeId, ItemStack output) {
        Objects.requireNonNull(recipeId, "Recipe ID must not be null");
        if (Objects.requireNonNull(output, "Output must not be null").isEmpty()) {
            throw new IllegalArgumentException("Craft output must not be empty");
        }
    }
}
