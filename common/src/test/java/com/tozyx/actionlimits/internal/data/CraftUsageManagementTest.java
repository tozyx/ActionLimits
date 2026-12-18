package com.tozyx.actionlimits.internal.data;

import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CraftUsageManagementTest {
    private static final ResourceLocation RULE = ResourceLocation.parse("test:items");
    private static final ResourceLocation OTHER = ResourceLocation.parse("test:crafts");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("test:recipe");
    private final UUID player = UUID.randomUUID();
    private final PlayerCraftUsage usage = new PlayerCraftUsage();
    private final CraftLimitService service = createService(usage, 10);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static CraftLimitService createService(PlayerCraftUsage data, int limit) {
        var manager = new CraftLimitManager();
        var matcher = new RecipeMatcher(Set.of(RECIPE));
        manager.register(new CraftLimitRule(RULE, matcher, CountUnit.ITEMS, limit));
        manager.register(new CraftLimitRule(OTHER, matcher, CountUnit.CRAFTS, 5));
        return new CraftLimitService(manager, data);
    }

    @Test
    void settingReplacesUsageAndAllowsExactLimit() {
        service.setUsedAmount(player, RULE, 3);
        assertTrue(usage.isDirty());
        usage.setDirty(false);
        service.setUsedAmount(player, RULE, 10);
        assertTrue(usage.isDirty());
        assertEquals(10, service.getUsedAmount(player, RULE));
        assertEquals(0, service.getRemainingAmount(player, RULE));
    }

    @Test
    void zeroDeletesLastRecordAndPlayerCompound() {
        service.setUsedAmount(player, RULE, 3);
        usage.setDirty(false);
        service.setUsedAmount(player, RULE, 0);
        assertTrue(usage.isDirty());
        assertEquals(0, service.getUsedAmount(player, RULE));
        var saved = usage.save(new CompoundTag(), RegistryAccess.EMPTY);
        assertFalse(saved.getCompound("players").contains(player.toString()));
    }

    @Test
    void resetOnlyAffectsSelectedRule() {
        service.setUsedAmount(player, RULE, 7);
        service.setUsedAmount(player, OTHER, 2);
        service.resetUsedAmount(player, RULE);
        assertEquals(10, service.getRemainingAmount(player, RULE));
        assertEquals(2, service.getUsedAmount(player, OTHER));
    }

    @Test
    void resetOnlyAffectsSelectedPlayer() {
        UUID other = UUID.randomUUID();
        service.setUsedAmount(player, RULE, 3);
        service.setUsedAmount(other, RULE, 5);
        service.resetUsedAmount(player, RULE);
        assertEquals(0, service.getUsedAmount(player, RULE));
        assertEquals(5, service.getUsedAmount(other, RULE));
    }

    @Test
    void unchangedValuesAndMissingResetsStayClean() {
        usage.setUsedAmount(player, RULE, 500);
        usage.setDirty(false);
        usage.setUsedAmount(player, RULE, 500);
        usage.resetUsedAmount(player, OTHER);
        usage.resetUsedAmount(UUID.randomUUID(), RULE);
        assertFalse(usage.isDirty());
        assertEquals(500, usage.getUsedAmount(player, RULE));
    }

    @Test
    void negativeAmountLeavesRecordIntact() {
        usage.setUsedAmount(player, RULE, 2);
        usage.setDirty(false);
        assertThrows(IllegalArgumentException.class, () -> usage.setUsedAmount(player, RULE, -1));
        assertThrows(IllegalArgumentException.class, () -> service.setUsedAmount(player, RULE, -1));
        assertEquals(2, usage.getUsedAmount(player, RULE));
        assertFalse(usage.isDirty());
    }

    @Test
    void aboveLimitLeavesRecordIntact() {
        service.setUsedAmount(player, RULE, 2);
        usage.setDirty(false);
        assertThrows(IllegalArgumentException.class, () -> service.setUsedAmount(player, RULE, 11));
        assertEquals(2, service.getUsedAmount(player, RULE));
        assertFalse(usage.isDirty());
    }

    @Test
    void unknownRuleCannotBeQueriedOrModifiedEvenWithHistoricalUsage() {
        usage.setUsedAmount(player, RECIPE, 4);
        usage.setDirty(false);
        assertThrows(IllegalArgumentException.class, () -> service.getUsedAmount(player, RECIPE));
        assertThrows(IllegalArgumentException.class, () -> service.getRemainingAmount(player, RECIPE));
        assertThrows(IllegalArgumentException.class, () -> service.setUsedAmount(player, RECIPE, 1));
        assertThrows(IllegalArgumentException.class, () -> service.resetUsedAmount(player, RECIPE));
        assertEquals(4, usage.getUsedAmount(player, RECIPE));
        assertFalse(usage.isDirty());
    }

    @Test
    void lowerLimitClampsRemainingWithoutRewritingHistory() {
        service.setUsedAmount(player, RULE, 8);
        usage.setDirty(false);
        var reduced = createService(usage, 5);
        assertEquals(0, reduced.getRemainingAmount(player, RULE));
        assertFalse(reduced.canCraft(player, RECIPE, new ItemStack(Items.STICK)));
        assertEquals(8, reduced.getUsedAmount(player, RULE));
        assertEquals(2, service.getRemainingAmount(player, RULE));
        assertFalse(usage.isDirty());
    }

    @Test
    void resetPersistsAcrossFreshStorageSessions(@TempDir Path directory) throws IOException {
        var first = TestWorld.open(directory);
        var initial = createService(PlayerCraftUsage.get(first.server()), 10);
        initial.setUsedAmount(player, RULE, 7);
        initial.setUsedAmount(player, OTHER, 2);
        first.storage().save();

        var second = TestWorld.open(directory);
        var loaded = createService(PlayerCraftUsage.get(second.server()), 10);
        assertEquals(7, loaded.getUsedAmount(player, RULE));
        loaded.resetUsedAmount(player, RULE);
        second.storage().save();

        var restored = createService(PlayerCraftUsage.get(TestWorld.open(directory).server()), 10);
        assertEquals(0, restored.getUsedAmount(player, RULE));
        assertEquals(2, restored.getUsedAmount(player, OTHER));
    }

    @Test
    void remainingItemsMustCoverTheWholeOutputStack() {
        var stack = new ItemStack(Items.STICK, 4);
        service.setUsedAmount(player, RULE, 7);
        assertEquals(3, service.getRemainingAmount(player, RULE));
        assertFalse(service.canCraft(player, RECIPE, stack));
        service.setUsedAmount(player, RULE, 6);
        assertTrue(service.canCraft(player, RECIPE, stack));
        service.recordSuccessfulCraft(player, RECIPE, stack);
        assertEquals(10, service.getUsedAmount(player, RULE));
        assertEquals(1, service.getUsedAmount(player, OTHER));
    }
}
