package com.tozyx.actionlimits.internal.runtime;

import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.reload.CraftRuleReloadListener;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import com.tozyx.actionlimits.internal.rule.RuleRegistrationRegistry;
import net.minecraft.server.MinecraftServer;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;

import static com.tozyx.actionlimits.ActionLimits.LOGGER;

public class ActionLimitsRuntime {
    private static final Map<MinecraftServer, ServerContext> CONTEXT = new WeakHashMap<>();

    private static boolean initializing;

    /** Build and validate the context during world startup. Failures must reach the server. */
    public static void initialize(MinecraftServer server) {
        getContext(server);
    }

    private static synchronized ServerContext getContext(MinecraftServer server) {
        Objects.requireNonNull(server, "Server must not be null");
        ServerContext existing = CONTEXT.get(server);
        if (existing != null) {
            return existing;
        }
        if (initializing) {
            throw new IllegalStateException("Recursive Action Limits context initialization");
        }
        if (server.overworld() == null) {
            throw new IllegalStateException("Action Limits requires a loaded overworld");
        }
        initializing = true;
        try {
            RuleRegistrationRegistry registry = RuleRegistrationRegistry.global();
            var base = registry.createManager();
            var fixed = List.copyOf(base.getRules());
            var dynamic = CraftRuleReloadListener.rulesFor(server.getResourceManager());
            var manager = dynamic.isEmpty() ? base : CraftLimitManager.build(fixed, dynamic);
            PlayerCraftUsage usage = PlayerCraftUsage.get(server);
            ServerContext context = new ServerContext(fixed, usage,
                    RuleSnapshot.of(manager, usage, dynamic));
            CONTEXT.put(server, context);
            LOGGER.info("Initialized crafting limits (providers={}, rules={})",
                    registry.providerCount(), manager.size());
            return context;
        } catch (RuntimeException failure) {
            LOGGER.error("Failed to initialize crafting limits: {}", failure.toString());
            throw failure;
        } finally {
            initializing = false;
        }
    }

    public static synchronized void release(MinecraftServer server) {
        if (CONTEXT.remove(server) != null) {
            LOGGER.debug("Released server context");
        }
    }

    /**
     * Replace the complete dynamic rule set on the server thread. An empty set removes all
     * dynamic rules. A failed build leaves the published manager and service untouched.
     */
    public static void replaceDynamicRules(MinecraftServer server, Collection<CraftLimitRule> rules) {
        prepareDynamicRules(server, rules).run();
    }

    /** Validate before vanilla replaces its resources. Commit only after a successful installation. */
    public static synchronized Runnable prepareDynamicRules(MinecraftServer server, Collection<CraftLimitRule> rules) {
        Objects.requireNonNull(server, "Server must not be null");
        var current = CONTEXT.get(server);
        if (current == null) {
            throw new IllegalStateException("Cannot replace rules without an active server context");
        }
        if (!server.isSameThread()) {
            throw new IllegalStateException("Replace crafting rules on the server thread");
        }
        var dynamic = List.copyOf(rules);
        var manager = CraftLimitManager.build(current.staticRules(), dynamic);
        var next = RuleSnapshot.of(manager, current.usage(), dynamic);
        return () -> publish(server, current, next);
    }

    private static synchronized void publish(MinecraftServer server, ServerContext current, RuleSnapshot next) {
        if (!server.isSameThread() || CONTEXT.get(server) != current) {
            throw new IllegalStateException("Cannot publish stale crafting rules or commit off the server thread");
        }
        CONTEXT.put(server, new ServerContext(current.staticRules(), current.usage(), next));
        LOGGER.info("Replaced crafting rules (static={}, previousDynamic={}, dynamic={})",
                current.staticRules().size(), current.snapshot().dynamicRules().size(), next.dynamicRules().size());
    }

    public static CraftLimitService getCraftLimitService(MinecraftServer server) {
        return getContext(server).snapshot().service();
    }

    public static CraftLimitManager getRuleManager(MinecraftServer server) {
        return getContext(server).snapshot().manager();
    }

    private record ServerContext(List<CraftLimitRule> staticRules, PlayerCraftUsage usage,
                                 RuleSnapshot snapshot) {}

    private record RuleSnapshot(CraftLimitManager manager, CraftLimitService service,
                                List<CraftLimitRule> dynamicRules) {
        static RuleSnapshot of(CraftLimitManager manager, PlayerCraftUsage usage, List<CraftLimitRule> dynamicRules) {
            return new RuleSnapshot(manager, new CraftLimitService(manager, usage), dynamicRules);
        }
    }
}
