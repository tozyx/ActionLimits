package com.tozyx.actionlimits.internal.rule;

import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftRuleRegistrar;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

import static com.tozyx.actionlimits.ActionLimits.LOGGER;

public final class RuleRegistrationRegistry {
    private static final RuleRegistrationRegistry GLOBAL = new RuleRegistrationRegistry();
    private final Map<ResourceLocation, Consumer<CraftRuleRegistrar>> providers = new LinkedHashMap<>();
    private boolean closed;

    public static RuleRegistrationRegistry global() {
        return GLOBAL;
    }

    public synchronized void register(ResourceLocation providerId, Consumer<CraftRuleRegistrar> callback) {
        Objects.requireNonNull(providerId, "Provider ID must not be null");
        Objects.requireNonNull(callback, "Callback must not be null");
        if (closed) {
            throw new IllegalStateException("Craft provider registration is closed: " + providerId);
        }
        if (providers.putIfAbsent(providerId, callback) != null) {
            LOGGER.error("Duplicate craft provider ID: {}", providerId);
            throw new IllegalArgumentException("Duplicate craft provider ID: " + providerId);
        }
        LOGGER.debug("Registered crafting rule provider: {}", providerId);
    }

    public synchronized int providerCount() {
        return providers.size();
    }

    private synchronized Map<ResourceLocation, Consumer<CraftRuleRegistrar>> closeAndSnapshot() {
        closed = true;
        return new LinkedHashMap<>(providers);
    }

    /** Build a fresh manager without holding the provider lock during callbacks. */
    public CraftLimitManager createManager() {
        CraftLimitManager manager = new CraftLimitManager();
        for (var entry : closeAndSnapshot().entrySet()) {
            int before = manager.size();
            try (var registrar = new ScopedRegistrar(manager)) {
                entry.getValue().accept(registrar);
                LOGGER.debug("Applied crafting provider {} (rules={})", entry.getKey(), manager.size() - before);
            } catch (RuntimeException failure) {
                throw new IllegalStateException("Failed to register crafting rules for " + entry.getKey(), failure);
            }
        }
        manager.freeze();
        return manager;
    }

    private static final class ScopedRegistrar implements CraftRuleRegistrar, AutoCloseable {
        private Thread owner = Thread.currentThread();
        private CraftLimitManager manager;

        ScopedRegistrar(CraftLimitManager manager) {
            this.manager = manager;
        }

        @Override
        public synchronized void register(CraftLimitRule rule) {
            if (owner != Thread.currentThread()) {
                throw new IllegalStateException("Register rules synchronously inside the provider callback");
            }
            manager.register(rule);
        }

        @Override
        public synchronized void close() {
            owner = null;
            manager = null;
        }
    }
}
