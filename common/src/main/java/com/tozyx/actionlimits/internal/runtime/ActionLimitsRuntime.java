package com.tozyx.actionlimits.internal.runtime;

import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import com.tozyx.actionlimits.internal.rule.RuleRegistrationRegistry;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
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
        java.util.Objects.requireNonNull(server, "Server must not be null");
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
            CraftLimitManager manager = registry.createManager();
            PlayerCraftUsage usage = PlayerCraftUsage.get(server);
            ServerContext context = new ServerContext(manager, new CraftLimitService(manager, usage));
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

    public static CraftLimitService getCraftLimitService(MinecraftServer server) {
        return getContext(server).service();
    }

    public static CraftLimitManager getRuleManager(MinecraftServer server) {
        return getContext(server).ruleManager();
    }

    private record ServerContext(CraftLimitManager ruleManager, CraftLimitService service) {
    }

}
