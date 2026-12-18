package com.tozyx.actionlimits.internal.reload;

import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.CloseableResourceManager;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import static com.tozyx.actionlimits.ActionLimits.LOGGER;

/** Server data may be prepared before a server exists. Keep concurrent loads isolated by pack manager. */
public class CraftRuleReloadListener extends SimplePreparableReloadListener<List<CraftLimitRule>> {
    private static final Map<ResourceManager, List<CraftLimitRule>> STAGED =
            Collections.synchronizedMap(new WeakHashMap<>());

    @Override
    protected List<CraftLimitRule> prepare(ResourceManager resources, ProfilerFiller profiler) {
        try {
            return CraftRuleParser.parseAll(CraftRuleParser.FILES.listMatchingResources(resources));
        } catch (RuntimeException error) {
            LOGGER.error("Failed to read crafting rules: {}", error.getMessage());
            throw error;
        }
    }

    @Override
    protected void apply(List<CraftLimitRule> rules, ResourceManager resources, ProfilerFiller profiler) {
        // Another listener can still fail. Only the server installing this pack may publish it.
        STAGED.put(resources, rules);
    }

    public static List<CraftLimitRule> rulesFor(ResourceManager resources) {
        if (resources == null) {
            return List.of();
        }
        var staged = STAGED.get(resources);
        // A loader can expose a different resource-manager view to the server than to the listener.
        return staged != null ? staged : CraftRuleParser.parseAll(CraftRuleParser.FILES.listMatchingResources(resources));
    }

    /** Runs on the server executor after all listeners complete successfully. */
    public static void install(MinecraftServer server, CloseableResourceManager resources, Runnable installPacks) {
        Runnable publish;
        try {
            publish = ActionLimitsRuntime.prepareDynamicRules(server, rulesFor(resources));
        } catch (RuntimeException error) {
            // Vanilla has not taken ownership of these resources yet.
            resources.close();
            LOGGER.error("Failed to validate crafting rules: {}", error.getMessage());
            throw error;
        }
        installPacks.run();
        publish.run();
    }
}
