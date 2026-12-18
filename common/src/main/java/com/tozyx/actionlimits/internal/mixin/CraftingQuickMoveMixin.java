package com.tozyx.actionlimits.internal.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({CraftingMenu.class, InventoryMenu.class})
public abstract class CraftingQuickMoveMixin extends AbstractContainerMenu {

    protected CraftingQuickMoveMixin(MenuType<?> menuType, int containerId) {
        super(menuType, containerId);
    }

    @Inject(
            method = "quickMoveStack",
            at = @At("HEAD"),
            cancellable = true
    )
    private void actionlimits$checkQuickMove(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> cir) {
        if (slotIndex != 0) {
            return;
        }

        if (!(player instanceof ServerPlayer)) {
            return;
        }

        Slot resultSlot = getSlot(slotIndex);

        if (!resultSlot.mayPickup(player)) {
            cir.setReturnValue(ItemStack.EMPTY);
        }
    }
}