package com.tozyx.actionlimits.fabric;

import com.tozyx.actionlimits.ActionLimits;
import com.tozyx.actionlimits.internal.command.ActionLimitsCommand;
import com.tozyx.actionlimits.internal.reload.CraftRuleReloadListener;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public final class ActionLimitsFabric implements ModInitializer {
    @Override
    public void onInitialize(){
        ActionLimits.init();
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Rules());
        CommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess, environment) -> {
                    ActionLimitsCommand.register(dispatcher);
                }
        );
    }

    private static final class Rules extends CraftRuleReloadListener implements IdentifiableResourceReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return ResourceLocation.fromNamespaceAndPath(ActionLimits.MOD_ID, "crafting_limits");
        }
    }
}
