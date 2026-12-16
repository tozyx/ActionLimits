package com.tozyx.actionlimits.fabric;

import com.tozyx.actionlimits.ActionLimits;
import net.fabricmc.api.ModInitializer;

public final class ActionLimitsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        ActionLimits.init();
    }
}
