package com.tozyx.actionlimits.internal.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public class ActionLimitsCommand {
    //register root command
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("actionlimits").then(CraftLimitCommand.build()));
    }
}
