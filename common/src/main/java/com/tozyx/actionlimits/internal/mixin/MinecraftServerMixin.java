package com.tozyx.actionlimits.internal.mixin;

import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.internal.reload.CraftRuleReloadListener;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {

    @Inject(method = "loadLevel", at = @At("TAIL"))
    private void actionlimits$initializeContext(CallbackInfo ci) {
        ActionLimitsRuntime.initialize((MinecraftServer) (Object) this);
    }

    @ModifyArg(method = "reloadResources", index = 0, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAcceptAsync("
                    + "Ljava/util/function/Consumer;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private Consumer<Object> actionlimits$installRules(Consumer<Object> install) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        return incoming -> CraftRuleReloadListener.install(server,
                ((ReloadableResourcesAccessor) incoming).actionlimits$getResourceManager(), () -> install.accept(incoming));
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void actionlimits$releaseContext(CallbackInfo ci) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        ActionLimitsRuntime.release(server);
    }
}
