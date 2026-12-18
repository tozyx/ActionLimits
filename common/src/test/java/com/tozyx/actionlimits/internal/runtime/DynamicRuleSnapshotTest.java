package com.tozyx.actionlimits.internal.runtime;

import com.tozyx.actionlimits.api.craft.*;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class DynamicRuleSnapshotTest extends IsolatedProviders {
    private final ResourceLocation fixed = ResourceLocation.parse("addon:fixed");
    private final ResourceLocation dynamic = ResourceLocation.parse("pack:dynamic");
    private final ResourceLocation recipe = ResourceLocation.parse("pack:recipe");
    private final AtomicInteger calls = new AtomicInteger();
    private final UUID player = UUID.randomUUID();
    private MinecraftServer server;
    private ItemStack output;

    private CraftLimitRule rule(int limit) {
        return new CraftLimitRule(dynamic, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, limit);
    }

    @BeforeEach
    void start(@TempDir Path root) throws Exception {
        server = TestWorld.open(root).server();
        when(server.isSameThread()).thenReturn(true);
        output = new ItemStack(Items.STICK, 4);
        CraftLimitsApi.registerRules(fixed, registrar -> {
            calls.incrementAndGet();
            registrar.register(new CraftLimitRule(fixed, new RecipeMatcher(Set.of(fixed)), CountUnit.CRAFTS, 1));
        });
        ActionLimitsRuntime.initialize(server);
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
    }

    @Test
    void replacingPreservesProvidersAndFreezesOldAndNewViews() {
        var old = ActionLimitsRuntime.getRuleManager(server);
        var input = new ArrayList<>(List.of(rule(1)));
        ActionLimitsRuntime.replaceDynamicRules(server, input);
        input.clear();
        var active = ActionLimitsRuntime.getRuleManager(server);
        assertNotSame(old, active);
        assertTrue(old.findById(dynamic).isEmpty());
        assertEquals(rule(1), active.findById(dynamic).orElseThrow());
        assertThrows(IllegalStateException.class, () -> old.register(rule(2)));
        assertThrows(IllegalStateException.class, () -> active.register(rule(2)));
        assertThrows(IllegalStateException.class, () -> CraftLimitsApi.registerRules(dynamic, r -> {}));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of());
        assertEquals(2, active.size());
        assertEquals(1, CraftLimitsApi.getRules(server).size());
        assertTrue(CraftLimitsApi.findRule(server, fixed).isPresent());
        assertEquals(1, calls.get());
    }

    @Test
    void limitsCanChangeAndDisappearWithoutLosingUsage() {
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(1)));
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        service.recordSuccessfulCraft(player, recipe, output);
        assertFalse(CraftLimitsApi.canCraft(server, player, recipe, output));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(3)));
        assertNotSame(service, ActionLimitsRuntime.getCraftLimitService(server));
        assertEquals(2, CraftLimitsApi.getUsage(server, player, dynamic).orElseThrow().remaining());
        assertTrue(CraftLimitsApi.canCraft(server, player, recipe, output));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of());
        assertTrue(CraftLimitsApi.getUsage(server, player, dynamic).isEmpty());
        assertTrue(CraftLimitsApi.canAutomatedCraft(server, recipe, output));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(0)));
        assertEquals(1, CraftLimitsApi.getUsage(server, player, dynamic).orElseThrow().used());
        assertFalse(CraftLimitsApi.canCraft(server, player, recipe, output));
        assertEquals(1, calls.get());
    }

    @Test
    void failedBuildPublishesNeitherPartialIndexesNorService() {
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(1)));
        var active = ActionLimitsRuntime.getRuleManager(server);
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        var conflict = active.findById(fixed).orElseThrow();
        assertThrows(IllegalArgumentException.class, () ->
                ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(2), conflict)));
        assertThrows(IllegalArgumentException.class, () ->
                ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(2), rule(3))));
        assertSame(active, ActionLimitsRuntime.getRuleManager(server));
        assertSame(service, ActionLimitsRuntime.getCraftLimitService(server));
        assertEquals(List.of(rule(1)), CraftLimitsApi.findMatchingRules(server, recipe, output));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(4)));
        assertEquals(rule(4), CraftLimitsApi.findRule(server, dynamic).orElseThrow());
    }

    @Test
    void replacementRebuildsRecipeOutputAndCustomIndexes() {
        var byItem = new CraftLimitRule(dynamic, new OutputItemMatcher(Set.of(ResourceLocation.parse("minecraft:stick"))),
                CountUnit.ITEMS, 2, AutomationPolicy.IGNORE);
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(1)));
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(byItem));
        assertTrue(CraftLimitsApi.canAutomatedCraft(server, recipe, output));
        assertFalse(CraftLimitsApi.canCraft(server, player, recipe, output));
        assertTrue(CraftLimitsApi.findMatchingRules(server, recipe, new ItemStack(Items.APPLE)).isEmpty());
        var custom = new CraftLimitRule(dynamic, (id, stack) -> stack.getCount() > 5, CountUnit.ITEMS, 0);
        ActionLimitsRuntime.replaceDynamicRules(server, List.of(custom));
        assertTrue(CraftLimitsApi.findMatchingRules(server, recipe, output).isEmpty());
        assertFalse(CraftLimitsApi.canAutomatedCraft(server, recipe, output.copyWithCount(6)));
    }

    @Test
    void updatesAreServerLocalAndCannotReviveReleasedContexts(@TempDir Path root) throws Exception {
        var other = TestWorld.open(root).server();
        try {
            ActionLimitsRuntime.initialize(other);
            ActionLimitsRuntime.replaceDynamicRules(server, List.of(rule(1)));
            assertTrue(CraftLimitsApi.findRule(other, dynamic).isEmpty());
            when(server.isSameThread()).thenReturn(false);
            assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.replaceDynamicRules(server, List.of()));
            assertTrue(CraftLimitsApi.findRule(server, dynamic).isPresent());
            when(server.isSameThread()).thenReturn(true);
            ActionLimitsRuntime.release(server);
            assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.replaceDynamicRules(server, List.of()));
            assertEquals(2, calls.get());
        } finally {
            ActionLimitsRuntime.release(other);
        }
    }
}
