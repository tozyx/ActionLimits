package com.tozyx.actionlimits.api.craft;

import net.minecraft.world.item.ItemStack;

public enum CountUnit {
    CRAFTS,
    ITEMS;

    public int cost(ItemStack output) {
        return switch (this) {
            case CRAFTS -> 1;
            case ITEMS -> output.getCount();
        };
    }
}
