package com.tozyx.actionlimits.api.craft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.tozyx.actionlimits.internal.mixin.compat.refinedstorage.RsCraftingGridResultSlotMixin;
import com.tozyx.actionlimits.internal.mixin.compat.refinedstorage.RsPatternResolverMixin;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import java.util.Optional;
import java.util.function.Function;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RsCompatibilityTest extends IsolatedProviders {
    private final ResourceLocation id = ResourceLocation.parse("demo:planks");
    private final UUID uuid = UUID.randomUUID();
    private MinecraftServer server;
    private RecipeHolder<CraftingRecipe> recipe;
    private ItemStack output;

    @BeforeEach
    void open(@TempDir Path path) throws Exception {
        server = TestWorld.open(path).server();
        when(server.overworld().getServer()).thenReturn(server);
        recipe = new RecipeHolder<>(id, mock(CraftingRecipe.class));
        output = new ItemStack(Items.OAK_PLANKS, 4);
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
    }

    private static class Selection implements LocalRef<ResourceLocation> {
        private ResourceLocation value;
        public ResourceLocation get() { return value; }
        public void set(ResourceLocation id) { value = id; }
    }

    @ParameterizedTest
    @EnumSource(CountUnit.class)
    void normalAndQuickCraftShareAllowanceAcrossMatrixRefreshes(CountUnit unit) throws Exception {
        int cost = unit.cost(output);
        CraftLimitsApi.registerRules(id, r -> r.register(new CraftLimitRule(id,
                new RecipeMatcher(Set.of(id)), unit, 3 * cost - 1)));
        var player = mock(ServerPlayer.class);
        doReturn(server.overworld()).when(player).level();
        when(player.getUUID()).thenReturn(uuid);
        var result = new ResultContainer();
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        var slot = new RsCraftingGridResultSlotMixin(player, mock(CraftingContainer.class), result) {
            // Unit tests do not weave the vanilla ResultSlotMixin.
            @Override public boolean mayPickup(Player p) {
                return service.canCraft(p.getUUID(), result.getRecipeUsed().id(), output);
            }
        };
        var type = RsCraftingGridResultSlotMixin.class;
        var next = type.getDeclaredMethod("actionlimits$continueBatch", boolean.class, Player.class);
        var capture = type.getDeclaredMethod("actionlimits$capture", CallbackInfo.class, LocalRef.class);
        var record = type.getDeclaredMethod("actionlimits$record", CallbackInfo.class, Player.class,
                ItemStack.class, LocalRef.class);
        next.setAccessible(true);
        capture.setAccessible(true);
        record.setAccessible(true);
        result.setRecipeUsed(recipe);
        assertFalse((boolean) next.invoke(slot, false, player));
        for (int i = 0; i < 2; i++) {
            assertTrue(i == 0 ? slot.mayPickup(player) : (boolean) next.invoke(slot, true, player));
            var ref = new Selection();
            capture.invoke(slot, null, ref);
            result.setRecipeUsed(null);
            assertEquals(i * cost, service.getUsedAmount(uuid, id));
            record.invoke(slot, null, player, output, ref);
            result.setRecipeUsed(recipe);
        }
        assertFalse((boolean) next.invoke(slot, true, player));
        assertEquals(2 * cost, service.getUsedAmount(uuid, id));
    }

    @ParameterizedTest
    @EnumSource(AutomationPolicy.class)
    void patternResolutionUsesActualOutputAndRestoresContext(AutomationPolicy policy) throws Exception {
        CraftLimitsApi.registerRules(id, r -> {
            r.register(new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 1, policy));
            var stick = ResourceLocation.parse("minecraft:stick");
            r.register(new CraftLimitRule(stick, new OutputItemMatcher(Set.of(stick)), CountUnit.ITEMS, 20));
        });
        var resolver = new RsPatternResolverMixin() {};
        var type = RsPatternResolverMixin.class;
        var capture = type.getDeclaredMethod("actionlimits$capture", Optional.class, Function.class,
                Operation.class, LocalRef.class);
        var resolve = type.getDeclaredMethod("actionlimits$resolve", Optional.class, Function.class,
                Operation.class, LocalRef.class);
        var filter = type.getDeclaredMethod("actionlimits$filter", ItemStack.class, Level.class);
        capture.setAccessible(true);
        resolve.setAccessible(true);
        filter.setAccessible(true);
        var ref = new Selection();
        Operation<Optional<?>> map = args -> Optional.of(recipe.value());
        var mapped = capture.invoke(resolver, Optional.of(recipe), null, map, ref);
        assertEquals(id, ref.get());
        var level = server.overworld();
        Operation<Optional<?>> flatMap = args -> {
            try {
                assertSame(policy == AutomationPolicy.DENY ? ItemStack.EMPTY : output,
                        filter.invoke(resolver, output, level));
                assertSame(ItemStack.EMPTY, filter.invoke(resolver, new ItemStack(Items.STICK), level));
                assertSame(output, filter.invoke(resolver, output, mock(Level.class)));
                return Optional.of(output);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
        };
        resolve.invoke(resolver, mapped, null, flatMap, ref);
        var stick = new ItemStack(Items.STICK);
        assertSame(stick, filter.invoke(resolver, stick, level));
        Operation<Optional<?>> fail = args -> { throw new IllegalStateException("invalid pattern"); };
        var ex = assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> resolve.invoke(resolver, mapped, null, fail, ref));
        assertInstanceOf(IllegalStateException.class, ex.getCause());
        assertSame(stick, filter.invoke(resolver, stick, level));
        assertEquals(0, CraftLimitsApi.getUsage(server, uuid, id).orElseThrow().used());
    }
}
