package com.tozyx.actionlimits.api.craft;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public interface CraftLimitMatcher {
    boolean matches(ResourceLocation recipeId, ItemStack output);
}
