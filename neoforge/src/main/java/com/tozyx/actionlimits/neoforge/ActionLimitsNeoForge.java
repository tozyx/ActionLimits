package com.tozyx.actionlimits.neoforge;

import com.tozyx.actionlimits.ActionLimits;
import net.neoforged.fml.common.Mod;

@Mod(ActionLimits.MOD_ID)
public final class ActionLimitsNeoForge {
    public ActionLimitsNeoForge() {
        ActionLimits.init();
    }
}
