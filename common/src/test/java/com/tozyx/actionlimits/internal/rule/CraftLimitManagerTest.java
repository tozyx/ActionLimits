package com.tozyx.actionlimits.internal.rule;

import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitMatcher;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CraftLimitManagerTest {
    private static final ResourceLocation A = ResourceLocation.parse("test:a");
    private static final ResourceLocation B = ResourceLocation.parse("test:b");
    private static final ResourceLocation STICK = ResourceLocation.parse("minecraft:stick");
    private final CraftLimitManager manager = new CraftLimitManager();

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private CraftLimitRule register(String name, CraftLimitMatcher matcher) {
        var rule = new CraftLimitRule(ResourceLocation.parse("test:" + name), matcher, CountUnit.CRAFTS, 1);
        manager.register(rule);
        return rule;
    }

    private void check(ResourceLocation recipe, ItemStack output, CraftLimitRule... expected) {
        var actual = manager.findByMatcher(recipe, output);
        assertEquals(expected.length, actual.size());
        assertEquals(Set.of(expected), new HashSet<>(actual));
    }

    @Test
    void oneRuleCoversMultipleRecipes() {
        var rule = register("shared", new RecipeMatcher(Set.of(A, B)));
        check(A, new ItemStack(Items.STICK), rule);
        check(B, new ItemStack(Items.STICK), rule);
    }

    @Test
    void multipleRulesShareOneRecipe() {
        var first = register("first", new RecipeMatcher(Set.of(A)));
        var second = register("second", new RecipeMatcher(Set.of(A)));
        check(A, new ItemStack(Items.STICK), first, second);
    }

    @Test
    void combinesRecipeAndOutputRules() {
        var recipe = register("recipe", new RecipeMatcher(Set.of(A)));
        var item = register("item", new OutputItemMatcher(Set.of(STICK)));
        check(A, new ItemStack(Items.STICK), recipe, item);
        check(B, new ItemStack(Items.STICK), item);
    }

    @Test
    void identicalIdsStayIndependent() {
        var recipe = register("recipe", new RecipeMatcher(Set.of(STICK)));
        var item = register("item", new OutputItemMatcher(Set.of(STICK)));
        check(STICK, ItemStack.EMPTY, recipe);
        check(STICK, new ItemStack(Items.STONE), recipe);
        check(A, new ItemStack(Items.STICK), item);
        check(STICK, new ItemStack(Items.STICK), recipe, item);
    }

    @Test
    void customMatcherChecksTheCurrentStack() {
        var rule = register("bulk", (id, stack) -> stack.getCount() >= 4);
        check(A, new ItemStack(Items.STICK, 4), rule);
        check(A, new ItemStack(Items.STICK, 3));
    }

    @Test
    void duplicateRegistrationLeavesNoResidue() {
        var original = register("same", new RecipeMatcher(Set.of(A)));
        assertThrows(IllegalArgumentException.class, () -> register("same", new RecipeMatcher(Set.of(B))));
        assertThrows(IllegalArgumentException.class, () -> register("same", new OutputItemMatcher(Set.of(STICK))));
        assertThrows(IllegalArgumentException.class, () -> register("same", (id, stack) -> true));
        assertSame(original, manager.findById(original.id()).orElseThrow());
        check(B, new ItemStack(Items.STICK));
        check(A, new ItemStack(Items.STICK), original);
    }

    @Test
    void unrelatedCraftHasNoMatches() {
        register("recipe", new RecipeMatcher(Set.of(A)));
        register("item", new OutputItemMatcher(Set.of(STICK)));
        check(B, new ItemStack(Items.STONE));
    }
}
