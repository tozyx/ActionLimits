package com.tozyx.actionlimits.api.craft;

import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CraftLimitsApiTest extends IsolatedProviders {
    private final UUID player = UUID.randomUUID();
    private final ResourceLocation recipe = ResourceLocation.parse("demo:stick");
    private final ResourceLocation crafts = ResourceLocation.parse("demo:crafts");
    private final ResourceLocation items = ResourceLocation.parse("demo:items");
    private final ResourceLocation custom = ResourceLocation.parse("demo:custom");
    private MinecraftServer server;
    @TempDir Path directory;

    @BeforeEach
    void setup() throws IOException {
        server = TestWorld.open(directory).server();
        CraftLimitsApi.registerRules(ResourceLocation.parse("demo:provider"), registrar -> {
            registrar.register(new CraftLimitRule(crafts, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 2));
            registrar.register(new CraftLimitRule(items, new OutputItemMatcher(
                    Set.of(ResourceLocation.parse("minecraft:stick"))), CountUnit.ITEMS, 10));
            registrar.register(new CraftLimitRule(custom, (id, stack) -> stack.getCount() > 4, CountUnit.CRAFTS, 0));
        });
    }

    @AfterEach
    void cleanup() {
        ActionLimitsRuntime.release(server);
    }

    @Test
    void ruleLookupsReturnUnmodifiableResults() {
        var all = CraftLimitsApi.getRules(server);
        assertEquals(3, all.size());
        assertThrows(UnsupportedOperationException.class, all::clear);
        assertTrue(CraftLimitsApi.findRule(server, recipe).isEmpty());
        var matches = CraftLimitsApi.findMatchingRules(server, recipe, new ItemStack(Items.STICK, 5));
        assertEquals(3, matches.size());
        assertTrue(matches.containsAll(all));
        assertThrows(UnsupportedOperationException.class, matches::clear);
        assertEquals(10, CraftLimitsApi.findRule(server, items).orElseThrow().limit());
    }

    @Test
    void unknownRuleDiffersFromUnusedRule() {
        assertTrue(CraftLimitsApi.getUsage(server, player, recipe).isEmpty());
        assertEquals(new CraftUsageSnapshot(crafts, CountUnit.CRAFTS, 0, 2),
                CraftLimitsApi.getUsage(server, player, crafts).orElseThrow());
        assertTrue(CraftLimitsApi.getUsage(server, player, custom).orElseThrow().isExhausted());
        assertFalse(PlayerCraftUsage.get(server).isDirty());
    }

    @Test
    void snapshotsDoNotChangeAfterCrafting() {
        var before = CraftLimitsApi.getUsage(server, player, items).orElseThrow();
        ActionLimitsRuntime.getCraftLimitService(server).recordSuccessfulCraft(player, recipe, new ItemStack(Items.STICK, 4));
        assertEquals(0, before.used());
        assertEquals(10, before.remaining());
        assertEquals(new CraftUsageSnapshot(items, CountUnit.ITEMS, 4, 10),
                CraftLimitsApi.getUsage(server, player, items).orElseThrow());
        assertEquals(1, CraftLimitsApi.getUsage(server, player, crafts).orElseThrow().used());
        assertEquals(before, CraftLimitsApi.getUsage(server, UUID.randomUUID(), items).orElseThrow());
    }

    @Test
    void checksWholeStackWithoutConsumingAllowance() {
        var data = PlayerCraftUsage.get(server);
        data.setUsedAmount(player, items, 7);
        data.setDirty(false);
        var snapshot = CraftLimitsApi.getUsage(server, player, items).orElseThrow();
        assertEquals(3, snapshot.remaining());
        assertFalse(snapshot.isExhausted());
        assertFalse(CraftLimitsApi.canCraft(server, player, recipe, new ItemStack(Items.STICK, 4)));
        assertTrue(CraftLimitsApi.canCraft(server, player, recipe, new ItemStack(Items.STICK, 3)));
        assertEquals(snapshot, CraftLimitsApi.getUsage(server, player, items).orElseThrow());
        assertFalse(data.isDirty());
    }

    @Test
    void customRuleCanVetoAndUnmatchedCraftIsAllowed() {
        assertFalse(CraftLimitsApi.canCraft(server, player, recipe, new ItemStack(Items.STICK, 5)));
        assertTrue(CraftLimitsApi.canCraft(server, player, items, new ItemStack(Items.STONE)));
    }

    @Test
    void historicalUsageIsPreservedAboveLimit() {
        PlayerCraftUsage.get(server).setUsedAmount(player, items, 15);
        var snapshot = CraftLimitsApi.getUsage(server, player, items).orElseThrow();
        assertEquals(15, snapshot.used());
        assertTrue(snapshot.isExhausted());
        assertEquals(0, snapshot.remaining());
    }

    @Test
    void rejectsInvalidInputs() {
        assertThrows(IllegalArgumentException.class, () -> CraftLimitsApi.canCraft(server, player, recipe, ItemStack.EMPTY));
        assertThrows(IllegalArgumentException.class, () -> CraftLimitsApi.findMatchingRules(server, recipe, ItemStack.EMPTY));
        assertThrows(NullPointerException.class, () -> CraftLimitsApi.getUsage(server, null, items));
        assertThrows(IllegalArgumentException.class, () -> new CraftUsageSnapshot(items, CountUnit.ITEMS, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new CraftUsageSnapshot(items, CountUnit.ITEMS, 1, -1));
        assertThrows(NullPointerException.class, () -> new CraftUsageSnapshot(items, null, 1, 1));
        assertThrows(NullPointerException.class, () -> new CraftUsageSnapshot(null, CountUnit.ITEMS, 1, 1));
    }

    @Test
    void samePlayerHasIndependentUsageAcrossWorlds() throws IOException {
        PlayerCraftUsage.get(server).setUsedAmount(player, items, 8);
        var other = TestWorld.open(directory.resolve("other")).server();
        try {
            assertEquals(0, CraftLimitsApi.getUsage(other, player, items).orElseThrow().used());
            assertEquals(8, CraftLimitsApi.getUsage(server, player, items).orElseThrow().used());
        } finally {
            ActionLimitsRuntime.release(other);
        }
    }

    @Test
    void loadFailureIsNotReportedAsMissingRule() throws IOException {
        Files.write(directory.resolve("data/actionlimits_craft.dat"), new byte[]{0, 1});
        assertThrows(IllegalStateException.class, () -> CraftLimitsApi.getUsage(server, player, items));
    }
}
