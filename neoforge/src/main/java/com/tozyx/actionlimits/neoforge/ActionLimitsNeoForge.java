package com.tozyx.actionlimits.neoforge;

import com.tozyx.actionlimits.ActionLimits;
import com.tozyx.actionlimits.internal.command.ActionLimitsCommand;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(ActionLimits.MOD_ID)
public final class ActionLimitsNeoForge {
    public ActionLimitsNeoForge(){
        ActionLimits.init();
        NeoForge.EVENT_BUS.addListener(
                ActionLimitsNeoForge::registerCommands
        );
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        ActionLimitsCommand.register(event.getDispatcher());
    }
}
