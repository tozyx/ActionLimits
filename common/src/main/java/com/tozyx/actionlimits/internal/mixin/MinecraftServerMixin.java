package com.tozyx.actionlimits.internal.mixin;

import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "loadLevel", at = @At("TAIL"))
    private void actionlimits$initializeContext(CallbackInfo ci) {
        ActionLimitsRuntime.initialize((MinecraftServer) (Object) this);
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void actionlimits$releaseContext(CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        ActionLimitsRuntime.release(server);
    }
}