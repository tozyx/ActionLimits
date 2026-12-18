package com.tozyx.actionlimits.internal.mixin;

import net.minecraft.server.packs.resources.CloseableResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.minecraft.server.MinecraftServer$ReloadableResources")
public interface ReloadableResourcesAccessor {
    @Accessor("resourceManager")
    CloseableResourceManager actionlimits$getResourceManager();
}
