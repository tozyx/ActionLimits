package com.tozyx.actionlimits.api.craft;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.mixin.compat.ae2.Ae2CraftingPatternMixin;
import com.tozyx.actionlimits.internal.mixin.compat.ae2.Ae2CraftingTermSlotMixin;
import com.tozyx.actionlimits.internal.mixin.compat.ae2.Ae2PatternProviderMixin;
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
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class Ae2CompatibilityTest extends IsolatedProviders {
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

    @ParameterizedTest
    @EnumSource(CountUnit.class)
    void terminalChecksEachIterationAndChargesOnlySuccess(CountUnit unit) throws Exception {
        int cost = unit.cost(output);
        CraftLimitsApi.registerRules(id, r -> r.register(new CraftLimitRule(id,
                new RecipeMatcher(Set.of(id)), unit, cost * 2 + cost - 1)));
        var player = mock(ServerPlayer.class);
        doReturn(server.overworld()).when(player).level();
        when(player.getUUID()).thenReturn(uuid);
        var slot = new Ae2CraftingTermSlotMixin() {};
        var type = Ae2CraftingTermSlotMixin.class;
        var check = type.getDeclaredMethod("actionlimits$check", CallbackInfoReturnable.class,
                Player.class, RecipeHolder.class, ItemStack.class, LocalRef.class);
        var record = type.getDeclaredMethod("actionlimits$record", CallbackInfoReturnable.class,
                Player.class, LocalRef.class);
        check.setAccessible(true);
        record.setAccessible(true);
        for (int i = 0; i < 4; i++) {
            var ref = new LocalRef<ResourceLocation>() {
                private ResourceLocation value;
                public ResourceLocation get() { return value; }
                public void set(ResourceLocation id) { value = id; }
            };
            var callback = new CallbackInfoReturnable<ItemStack>("craftItem", true);
            check.invoke(slot, callback, player, recipe, output, ref);
            assertEquals(i == 3, callback.isCancelled());
            if (i == 3) {
                assertTrue(callback.getReturnValue().isEmpty());
                assertNull(ref.get());
            } else {
                var result = new CallbackInfoReturnable<>("craftItem", false, i == 0 ? ItemStack.EMPTY : output);
                record.invoke(slot, result, player, ref);
            }
            assertEquals(Math.min(i, 2) * cost, CraftLimitsApi.getUsage(server, uuid, id).orElseThrow().used());
        }
    }

    @ParameterizedTest
    @EnumSource(AutomationPolicy.class)
    void providerAndAssemblerCheckPatternsWithoutChargingPlayers(AutomationPolicy policy) throws Exception {
        CraftLimitsApi.registerRules(id, r -> {
            r.register(new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 1, policy));
            var stick = ResourceLocation.parse("minecraft:stick");
            r.register(new CraftLimitRule(stick, new OutputItemMatcher(Set.of(stick)), CountUnit.ITEMS, 20));
        });
        var pattern = new Ae2CraftingPatternMixin() {};
        var type = Ae2CraftingPatternMixin.class;
        var holder = type.getDeclaredField("recipeHolder");
        var stack = type.getDeclaredField("output");
        holder.setAccessible(true);
        stack.setAccessible(true);
        holder.set(pattern, recipe);
        stack.set(pattern, output);
        var provider = new Ae2PatternProviderMixin() {};
        var publish = Ae2PatternProviderMixin.class.getDeclaredMethod("actionlimits$filter",
                ItemStack.class, Level.class, Operation.class);
        publish.setAccessible(true);
        var level = server.overworld();
        boolean deny = policy == AutomationPolicy.DENY;
        assertSame(deny ? null : pattern, publish.invoke(provider, output, level, (Operation<Object>) args -> pattern));
        Object processing = new Object();
        assertSame(processing, publish.invoke(provider, output, level, (Operation<Object>) args -> processing));
        var assemble = type.getDeclaredMethod("actionlimits$filter", ItemStack.class, Level.class);
        assemble.setAccessible(true);
        assertSame(deny ? ItemStack.EMPTY : output, assemble.invoke(pattern, output, level));
        assertSame(ItemStack.EMPTY, assemble.invoke(pattern, new ItemStack(Items.STICK), level));
        assertSame(output, assemble.invoke(pattern, output, mock(Level.class)));
        assertEquals(0, CraftLimitsApi.getUsage(server, uuid, id).orElseThrow().used());
    }
}
