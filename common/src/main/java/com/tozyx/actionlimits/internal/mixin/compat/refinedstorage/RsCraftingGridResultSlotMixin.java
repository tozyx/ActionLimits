package com.tozyx.actionlimits.internal.mixin.compat.refinedstorage;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.common.grid.CraftingGridResultSlot", remap = false)
public abstract class RsCraftingGridResultSlotMixin extends ResultSlot {
    protected RsCraftingGridResultSlotMixin(Player player, CraftingContainer grid, ResultContainer result) {
        super(player, grid, result, 0, 0, 0);
    }

    // Stop the loop before RS increments the quantity it will deliver. Keep its transaction cleanup.
    @ModifyExpressionValue(method = "onQuickCraft", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/item/ItemStack;isSameItemSameComponents("
                    + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean actionlimits$continueBatch(boolean same, @Local(argsOnly = true) Player player) {
        return same && mayPickup(player);
    }

    // RS awards the recipe and refreshes the matrix inside doTake, replacing the original holder.
    @Inject(method = "doTake", at = @At("HEAD"))
    private void actionlimits$capture(CallbackInfo ci, @Share("recipe") LocalRef<ResourceLocation> selected) {
        if (container instanceof ResultContainer result && result.getRecipeUsed() != null) {
            selected.set(result.getRecipeUsed().id());
        }
    }

    @Inject(method = "doTake", at = @At("RETURN"))
    private void actionlimits$record(CallbackInfo ci, @Local(argsOnly = true) Player player,
            @Local(argsOnly = true) ItemStack output, @Share("recipe") LocalRef<ResourceLocation> selected) {
        if (player instanceof ServerPlayer serverPlayer && selected.get() != null && !output.isEmpty()) {
            ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer())
                    .recordSuccessfulCraft(player.getUUID(), selected.get(), output);
        }
    }
}
