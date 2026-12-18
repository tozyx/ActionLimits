package com.tozyx.actionlimits.internal.compat;

import net.minecraft.server.level.ServerLevel;

/** Implemented only by AE2 workbench patterns. Processing patterns stay untouched. */
public interface Ae2CraftingPattern {
    boolean actionlimits$allowsAutomation(ServerLevel level);
}
