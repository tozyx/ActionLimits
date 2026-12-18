package com.tozyx.actionlimits.fabric;

import com.tozyx.actionlimits.ActionLimits;
import com.tozyx.actionlimits.internal.command.ActionLimitsCommand;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public final class ActionLimitsFabric implements ModInitializer {
    @Override
    public void onInitialize(){
        ActionLimits.init();
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> {
                    ActionLimitsCommand.register(dispatcher);
                }
        );
    }
}
