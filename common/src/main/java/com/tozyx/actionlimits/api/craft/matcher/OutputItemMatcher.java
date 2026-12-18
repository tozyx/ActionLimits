package com.tozyx.actionlimits.api.craft.matcher;

import com.tozyx.actionlimits.api.craft.CraftLimitMatcher;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

public record OutputItemMatcher(Set<ResourceLocation> itemIds) implements CraftLimitMatcher {

    public OutputItemMatcher {
        itemIds = Set.copyOf(itemIds);
        if (itemIds.isEmpty()) {
            throw new IllegalArgumentException("Recipe IDs must not be empty");
        }
    }

    @Override
    public boolean matches(ResourceLocation recipeId, ItemStack output) {
        if (output.isEmpty()) {
            return false;
        }
        ResourceLocation itemid = BuiltInRegistries.ITEM.getKey(output.getItem());
        return itemIds.contains(itemid);
    }
}
