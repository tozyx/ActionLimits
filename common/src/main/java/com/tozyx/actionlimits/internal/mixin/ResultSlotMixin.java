package com.tozyx.actionlimits.internal.mixin;

import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin extends Slot {
    @Shadow
    @Final
    private Player player;

    @Shadow
    private int removeCount;

    protected ResultSlotMixin(Container container, int slot, int x, int y) {
        super(container, slot, x, y);
    }

    /**
     * record crafting
     */

    @Inject(
            method = "checkTakeAchievements(Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD")
    )
    private void actionlimits$recordCraft(ItemStack craftedStack, CallbackInfo ci) {
        if (removeCount <= 0 || craftedStack.isEmpty()) {
            return;
        }

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        if (!(container instanceof ResultContainer result)) {
            return;
        }

        RecipeHolder<?> recipe = result.getRecipeUsed();
        if (recipe == null) {
            return;
        }

        CraftLimitService service = ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer());

        service.recordSuccessfulCraft(serverPlayer.getUUID(), recipe.id(), craftedStack.copy());
    }

    /**
     * recheck crafting pick
     */
    @Override
    public boolean mayPickup(Player player) {
        if (!super.mayPickup(player)) {
            return false;
        }

        if (!(player instanceof ServerPlayer serverPlayer)) {
            return true;
        }

        if (!(container instanceof ResultContainer result)) {
            return true;
        }

        ItemStack output = getItem();
        RecipeHolder<?> recipe = result.getRecipeUsed();

        if (output.isEmpty() || recipe == null) {
            return true;
        }

        CraftLimitService service = ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer());

        return service.canCraft(serverPlayer.getUUID(), recipe.id(), output);
    }
}
