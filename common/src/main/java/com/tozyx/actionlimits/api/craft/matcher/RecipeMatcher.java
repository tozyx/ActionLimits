package com.tozyx.actionlimits.api.craft.matcher;

import com.tozyx.actionlimits.api.craft.CraftLimitMatcher;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public record RecipeMatcher(Set<ResourceLocation> recipeIds) implements CraftLimitMatcher {

    public RecipeMatcher {
        recipeIds = Set.copyOf(recipeIds);
        if (recipeIds.isEmpty()) {
            throw new IllegalArgumentException("Recipe IDs must not be empty");
        }
    }

    @Override
    public boolean matches(ResourceLocation recipeId, ItemStack output) {
        return recipeIds.contains(recipeId);
    }
}
