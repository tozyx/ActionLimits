package com.tozyx.actionlimits.api.craft;

import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.mixin.CrafterBlockMixin;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.internal.mixin.compat.create.CreateRecipeGridHandlerMixin;
import net.minecraft.world.level.Level;
import java.util.function.Function;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AutomationPolicyTest extends IsolatedProviders {
    private final ResourceLocation recipe = ResourceLocation.parse("demo:planks");
    private final ResourceLocation other = ResourceLocation.parse("demo:other");
    private final ResourceLocation item = ResourceLocation.parse("minecraft:oak_planks");
    private MinecraftServer server;

    @BeforeEach
    void open(@TempDir Path path) throws Exception {
        server = TestWorld.open(path).server();
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
    }

    @Test
    void customRecipeLimitLeavesVanillaAndOtherRecipesForTheSameOutputAlone() {
        var vanilla = ResourceLocation.parse("minecraft:oak_planks");
        var output = new ItemStack(Items.OAK_PLANKS, 4);
        var player = UUID.randomUUID();
        var rule = new CraftLimitRule(other, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 1);
        CraftLimitsApi.registerRules(other, registrar -> registrar.register(rule));
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        assertFalse(service.canAutomatedCraft(recipe, output));
        assertTrue(service.canCraft(player, recipe, output));
        service.recordSuccessfulCraft(player, recipe, output);
        assertFalse(service.canCraft(player, recipe, output));

        for (var unrelated : Set.of(vanilla, ResourceLocation.parse("another:planks"))) {
            assertTrue(service.canAutomatedCraft(unrelated, output));
            assertTrue(service.canCraft(player, unrelated, output));
            service.recordSuccessfulCraft(player, unrelated, output);
        }
        assertEquals(1, service.getUsedAmount(player, other));
        var manager = ActionLimitsRuntime.getRuleManager(server);
        var matches = manager.findByMatcher(recipe, output);
        assertSame(matches, manager.findByMatcher(recipe, output));
        assertThrows(UnsupportedOperationException.class, matches::clear);
    }

    @Test
    void existingRulesDenyOnlyMatchingRecipesAndKeepManualAllowance() {
        var rule = new CraftLimitRule(other, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 1);
        assertEquals(AutomationPolicy.DENY, rule.automationPolicy());
        CraftLimitsApi.registerRules(other, r -> r.register(rule));
        var output = new ItemStack(Items.OAK_PLANKS, 4);
        assertFalse(CraftLimitsApi.canAutomatedCraft(server, recipe, output));
        assertTrue(CraftLimitsApi.canAutomatedCraft(server, other, output));
        var player = UUID.randomUUID();
        assertTrue(CraftLimitsApi.canCraft(server, player, recipe, output));
        assertEquals(0, CraftLimitsApi.getUsage(server, player, other).orElseThrow().used());
        assertFalse(PlayerCraftUsage.get(server).isDirty());
    }

    @Test
    void outputDenyOverridesRecipeIgnoreAndCustomMatchersSeeActualCount() {
        CraftLimitsApi.registerRules(recipe, r -> {
            r.register(new CraftLimitRule(recipe, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 0, AutomationPolicy.IGNORE));
            r.register(new CraftLimitRule(item, new OutputItemMatcher(Set.of(item)), CountUnit.ITEMS, 64));
            r.register(new CraftLimitRule(other, (id, stack) -> stack.getCount() > 4, CountUnit.CRAFTS, 1));
        });
        assertFalse(CraftLimitsApi.canAutomatedCraft(server, recipe, new ItemStack(Items.OAK_PLANKS)));
        assertFalse(CraftLimitsApi.canAutomatedCraft(server, other, new ItemStack(Items.OAK_PLANKS)));
        assertFalse(CraftLimitsApi.canAutomatedCraft(server, recipe, new ItemStack(Items.STICK, 5)));
        var stack = new ItemStack(Items.STICK, 4);
        assertTrue(CraftLimitsApi.canAutomatedCraft(server, recipe, stack));
        assertFalse(CraftLimitsApi.canCraft(server, UUID.randomUUID(), recipe, stack));
    }

    @Test
    void rejectsInvalidInputs() {
        assertThrows(NullPointerException.class, () -> new CraftLimitRule(recipe,
                new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 1, null));
        assertThrows(IllegalArgumentException.class, () -> CraftLimitsApi.canAutomatedCraft(server, recipe, ItemStack.EMPTY));
    }

    // JUnit does not weave Mixins. Supply the handler result at the vanilla assemble call.
    @ParameterizedTest
    @EnumSource(AutomationPolicy.class)
    void vanillaDispenseUsesFilteredResult(AutomationPolicy policy) throws Exception {
        CraftLimitsApi.registerRules(other, r -> r.register(
                new CraftLimitRule(other, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 1, policy)));
        ServerLevel level = server.overworld();
        when(level.getServer()).thenReturn(server);
        BlockPos pos = BlockPos.ZERO;
        BlockState state = Blocks.CRAFTER.defaultBlockState();
        var crafter = new CrafterBlockEntity(pos, state);
        crafter.setItem(0, new ItemStack(Items.OAK_LOG, 2));
        when(level.getBlockEntity(pos)).thenReturn(crafter);
        var inventory = new SimpleContainer(9);
        var crafting = mock(CraftingRecipe.class);
        var holder = new RecipeHolder<>(recipe, crafting);
        var handler = CrafterBlockMixin.class.getDeclaredMethod("actionlimits$filterOutput",
                ItemStack.class, BlockState.class, ServerLevel.class, RecipeHolder.class);
        handler.setAccessible(true);
        var hook = new CrafterBlockMixin() {};
        when(crafting.assemble(any(), any())).thenAnswer(call ->
                handler.invoke(hook, new ItemStack(Items.OAK_PLANKS, 4), state, level, holder));
        when(crafting.getRemainingItems(any())).thenReturn(NonNullList.create());
        var dispense = CrafterBlock.class.getDeclaredMethod("dispenseFrom", BlockState.class, ServerLevel.class, BlockPos.class);
        dispense.setAccessible(true);
        try (var recipes = mockStatic(CrafterBlock.class);
             var hoppers = mockStatic(HopperBlockEntity.class, call ->
                     call.getMethod().getName().equals("getContainerAt") ? inventory : call.callRealMethod())) {
            recipes.when(() -> CrafterBlock.getPotentialResults(eq(level), any())).thenReturn(Optional.of(holder));
            dispense.invoke(Blocks.CRAFTER, state, level, pos);
        }
        verify(crafting).assemble(any(), any());
        if (policy == AutomationPolicy.DENY) {
            verify(level).levelEvent(1050, pos, 0);
            verify(crafting, never()).getRemainingItems(any());
            assertEquals(2, crafter.getItem(0).getCount());
            assertTrue(inventory.isEmpty());
        } else {
            assertEquals(1, crafter.getItem(0).getCount());
            assertEquals(4, inventory.countItem(Items.OAK_PLANKS));
        }
        assertFalse(PlayerCraftUsage.get(server).isDirty());
    }

    @ParameterizedTest
    @EnumSource(AutomationPolicy.class)
    void createChecksOnlyTheSelectedRecipeAfterAssembly(AutomationPolicy policy) throws Exception {
        CraftLimitsApi.registerRules(other, r -> r.register(
                new CraftLimitRule(other, new RecipeMatcher(Set.of(recipe)), CountUnit.CRAFTS, 1, policy)));
        var level = server.overworld();
        when(level.getServer()).thenReturn(server);
        var capture = CreateRecipeGridHandlerMixin.class.getDeclaredMethod("actionlimits$captureRecipe",
                Optional.class, Function.class, Operation.class, LocalRef.class);
        var filter = CreateRecipeGridHandlerMixin.class.getDeclaredMethod("actionlimits$filterResult",
                ItemStack.class, Level.class, LocalRef.class);
        capture.setAccessible(true);
        filter.setAccessible(true);
        var selected = new LocalRef<ResourceLocation>() {
            private ResourceLocation value;
            public ResourceLocation get() { return value; }
            public void set(ResourceLocation id) { value = id; }
        };
        var output = new ItemStack(Items.OAK_PLANKS, 4);
        Function<Object, ItemStack> assemble = ignored -> output;
        Operation<Optional<?>> map = args -> ((Optional<?>) args[0]).map(assemble);
        assertEquals(Optional.empty(), capture.invoke(null, Optional.empty(), assemble, map, selected));
        assertNull(filter.invoke(null, null, level, selected));
        var holder = new RecipeHolder<>(recipe, mock(CraftingRecipe.class));
        assertEquals(Optional.of(output), capture.invoke(null, Optional.of(holder), assemble, map, selected));
        assertEquals(recipe, selected.get());
        assertSame(policy == AutomationPolicy.DENY ? null : output, filter.invoke(null, output, level, selected));
        assertSame(output, filter.invoke(null, output, mock(Level.class), selected));
        selected.set(other);
        assertSame(output, filter.invoke(null, output, level, selected));
        assertFalse(PlayerCraftUsage.get(server).isDirty());
    }
}
