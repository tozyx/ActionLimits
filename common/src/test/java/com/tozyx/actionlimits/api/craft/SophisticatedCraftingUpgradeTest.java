package com.tozyx.actionlimits.api.craft;

import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.mixin.ResultSlotMixin;
import com.tozyx.actionlimits.internal.mixin.compat.sophisticatedcore.SophisticatedCraftingUpgradeMixin;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerRecipeBook;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SophisticatedCraftingUpgradeTest extends IsolatedProviders {
    private final ResourceLocation id = ResourceLocation.parse("demo:planks");
    private final UUID uuid = UUID.randomUUID();
    private MinecraftServer server;
    private ServerPlayer player;
    private ResultContainer result;
    private ResultSlot slot;
    private RecipeHolder<CraftingRecipe> recipe;
    private final SophisticatedCraftingUpgradeMixin upgrade = new SophisticatedCraftingUpgradeMixin() {};

    @BeforeEach
    void open(@TempDir Path path) throws Exception {
        server = TestWorld.open(path).server();
        var level = server.overworld();
        when(level.getServer()).thenReturn(server);
        when(level.getGameRules()).thenReturn(mock(GameRules.class));
        player = mock(ServerPlayer.class);
        when(player.level()).thenReturn(level);
        when(player.getUUID()).thenReturn(uuid);
        result = new ResultContainer();
        slot = new ResultSlot(player, mock(CraftingContainer.class), result, 0, 0, 0);
        recipe = new RecipeHolder<>(id, mock(CraftingRecipe.class));
        var last = SophisticatedCraftingUpgradeMixin.class.getDeclaredField("lastRecipe");
        last.setAccessible(true);
        last.set(upgrade, recipe);
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
    }

    private void refresh() throws Exception {
        var restore = SophisticatedCraftingUpgradeMixin.class.getDeclaredMethod("actionlimits$restoreRecipe",
                Level.class, Player.class, CraftingContainer.class, ResultContainer.class, ResultSlot.class,
                CallbackInfo.class);
        restore.setAccessible(true);
        restore.invoke(upgrade, server.overworld(), player, null, result, slot, null);
    }

    @ParameterizedTest
    @EnumSource(CountUnit.class)
    void normalTakeThenShiftRefillsStopAtSharedLimit(CountUnit unit) throws Exception {
        var output = new ItemStack(Items.OAK_PLANKS, 4);
        int cost = unit.cost(output);
        CraftLimitsApi.registerRules(id, r -> r.register(new CraftLimitRule(id,
                new RecipeMatcher(Set.of(id)), unit, 4 * cost - 1)));
        var hooks = new ResultSlotMixin(result, 0, 0, 0) {};
        var type = ResultSlotMixin.class;
        var owner = type.getDeclaredField("player");
        owner.setAccessible(true);
        owner.set(hooks, player);
        var count = type.getDeclaredField("removeCount");
        count.setAccessible(true);
        var record = type.getDeclaredMethod("actionlimits$recordCraft", ItemStack.class, CallbackInfo.class);
        record.setAccessible(true);
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        result.setRecipeUsed(recipe);
        for (int i = 0; i < 4; i++) {
            slot.set(output.copy());
            refresh();
            assertSame(recipe, result.getRecipeUsed());
            assertEquals(i * cost, service.getUsedAmount(uuid, id));
            assertEquals(i < 3, hooks.mayPickup(player));
            if (i == 3) {
                break;
            }
            // Simulate remove for a normal take, then the two achievement callbacks on Shift.
            var taken = i == 0 ? slot.remove(4) : slot.getItem().copy();
            count.setInt(hooks, taken.getCount());
            record.invoke(hooks, taken, null);
            result.awardUsedRecipes(player, java.util.List.of());
            assertNull(result.getRecipeUsed());
            if (i > 0) {
                count.setInt(hooks, 0);
                record.invoke(hooks, taken, null);
            }
        }
        assertEquals(3 * cost, service.getUsedAmount(uuid, id));
    }

    @Test
    void emptyGridDoesNotRestoreStaleRecipe() throws Exception {
        refresh();
        assertNull(result.getRecipeUsed());
    }

    @Test
    void cachedResultRespectsLimitedCrafting() throws Exception {
        when(server.overworld().getGameRules().getBoolean(GameRules.RULE_LIMITED_CRAFTING)).thenReturn(true);
        when(player.getRecipeBook()).thenReturn(mock(ServerRecipeBook.class));
        slot.set(new ItemStack(Items.OAK_PLANKS, 4));
        refresh();
        assertFalse(slot.hasItem());
        assertNull(result.getRecipeUsed());
    }
}
