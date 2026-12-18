package com.tozyx.actionlimits.neoforge;

import com.tozyx.actionlimits.ActionLimits;
import com.tozyx.actionlimits.internal.command.ActionLimitsCommand;
import com.tozyx.actionlimits.internal.reload.CraftRuleReloadListener;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(ActionLimits.MOD_ID)
public final class ActionLimitsNeoForge {
    public ActionLimitsNeoForge(){
        ActionLimits.init();
        NeoForge.EVENT_BUS.addListener(ActionLimitsNeoForge::registerReloadListeners);
        NeoForge.EVENT_BUS.addListener(
                ActionLimitsNeoForge::registerCommands
        );
    }

    private static void registerReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CraftRuleReloadListener());
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        ActionLimitsCommand.register(event.getDispatcher());
    }
}
