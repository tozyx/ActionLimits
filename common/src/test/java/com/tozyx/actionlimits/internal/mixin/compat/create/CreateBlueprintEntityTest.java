package com.tozyx.actionlimits.internal.mixin.compat.create;

import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.api.craft.*;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CreateBlueprintEntityTest extends IsolatedProviders {
    private static final ResourceLocation RECIPE = ResourceLocation.parse("demo:planks");
    private static final ResourceLocation RULE = ResourceLocation.parse("demo:quota");
    private final CreateBlueprintEntityMixin blueprint = new CreateBlueprintEntityMixin() {};
    private final Ref<ResourceLocation> selected = new Ref<>();
    private final Ref<ItemStack> snapshot = new Ref<>();
    private final Inventory inventory = mock(Inventory.class);
    private MinecraftServer server;
    private ServerPlayer player;
    private RecipeHolder<CraftingRecipe> recipe;

    private static final class Ref<T> implements LocalRef<T> {
        private T value;
        public T get() { return value; }
        public void set(T value) { this.value = value; }
    }

    @BeforeEach
    void open(@TempDir Path path) throws Exception {
        server = TestWorld.open(path).server();
        when(server.overworld().getServer()).thenReturn(server);
        player = newPlayer();
        recipe = new RecipeHolder<>(RECIPE, mock(CraftingRecipe.class));
    }

    private ServerPlayer newPlayer() {
        var p = mock(ServerPlayer.class);
        doReturn(server.overworld()).when(p).level();
        when(p.getUUID()).thenReturn(UUID.randomUUID());
        return p;
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
    }

    private void limit(int crafts, AutomationPolicy policy) {
        CraftLimitsApi.registerRules(RULE, r -> r.register(
                new CraftLimitRule(RULE, new RecipeMatcher(Set.of(RECIPE)), CountUnit.CRAFTS, crafts, policy)));
    }

    private int used(ResourceLocation rule) {
        return CraftLimitsApi.getUsage(server, player.getUUID(), rule).orElseThrow().used();
    }

    private Optional<ItemStack> check(Player actor, RecipeHolder<CraftingRecipe> holder, ItemStack output) {
        return blueprint.actionlimits$check(Optional.ofNullable(holder), ignored -> output,
                args -> Optional.ofNullable(holder).map(ignored -> output), actor, selected, snapshot);
    }

    private void deliver(ItemStack stack) {
        blueprint.actionlimits$deliver(inventory, stack, args -> {
            assertSame(inventory, args[0]);
            assertSame(stack, args[1]);
            stack.setCount(0); // Inventory insertion can consume the entire stack.
            return null;
        }, player, selected, snapshot);
    }

    @Test
    void rightClickChargesOnlyAfterDeliveryAndKeepsPlayersIndependent() {
        limit(1, AutomationPolicy.DENY);
        var output = check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4)).orElseThrow();
        assertEquals(0, used(RULE));
        deliver(output);
        assertEquals(1, used(RULE));
        assertTrue(check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4)).isEmpty());
        assertTrue(check(newPlayer(), recipe, new ItemStack(Items.OAK_PLANKS, 4)).isPresent());
    }

    @Test
    void shiftChecksEveryRoundAndSignalsRollbackAtTheFirstDeniedCraft() {
        limit(3, AutomationPolicy.IGNORE);
        // Model Create's loop with the same recipe and shared refs across all iterations.
        int delivered = 0;
        for (int i = 0; i < 10; i++) {
            var result = check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4));
            if (result.isEmpty()) {
                assertNull(selected.get());
                assertNull(snapshot.get());
                break;
            }
            deliver(result.get());
            delivered++;
        }
        assertEquals(3, delivered);
        assertEquals(3, used(RULE));
    }

    @Test
    void outputAndRecipeLimitsUseOriginalCountAndIgnoreRemainders() {
        var items = ResourceLocation.parse("demo:items");
        CraftLimitsApi.registerRules(RULE, r -> {
            r.register(new CraftLimitRule(RULE, new RecipeMatcher(Set.of(RECIPE)), CountUnit.CRAFTS, 5));
            r.register(new CraftLimitRule(items, new OutputItemMatcher(Set.of(
                    ResourceLocation.parse("minecraft:oak_planks"))), CountUnit.ITEMS, 7));
        });
        deliver(check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4)).orElseThrow());
        assertNull(selected.get());
        assertNull(snapshot.get());
        assertTrue(check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4)).isEmpty());
        assertEquals(4, used(items));
        assertEquals(1, used(RULE));
    }

    @Test
    void noChargeWhenCreateAbortsBeforeDeliveryOrInsertionThrows() {
        limit(1, AutomationPolicy.DENY);
        var result = check(player, recipe, new ItemStack(Items.OAK_PLANKS, 4)).orElseThrow();
        // Create can reject a batch over 64 after assembly without invoking delivery.
        assertEquals(0, used(RULE));
        assertThrows(IllegalStateException.class, () -> blueprint.actionlimits$deliver(
                inventory, result, args -> { throw new IllegalStateException(); }, player, selected, snapshot));
        assertEquals(0, used(RULE));
    }

    @Test
    void emptyAndUnrelatedRecipesAndClientCallsPreserveVanillaResults() {
        limit(0, AutomationPolicy.DENY);
        var stack = new ItemStack(Items.OAK_PLANKS);
        assertTrue(check(player, recipe, stack).isEmpty());
        assertTrue(check(player, null, stack).isEmpty());
        assertSame(ItemStack.EMPTY, check(player, recipe, ItemStack.EMPTY).orElseThrow());
        assertSame(stack, check(mock(Player.class), recipe, stack).orElseThrow());
        assertNull(selected.get());
        var other = new RecipeHolder<>(ResourceLocation.parse("other:planks"), recipe.value());
        assertSame(stack, check(player, other, stack).orElseThrow());
        deliver(stack);
        assertEquals(0, used(RULE));
    }
}
