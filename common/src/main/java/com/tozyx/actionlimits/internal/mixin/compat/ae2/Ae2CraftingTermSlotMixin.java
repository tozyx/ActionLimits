package com.tozyx.actionlimits.internal.mixin.compat.ae2;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "appeng.menu.slot.CraftingTermSlot", remap = false)
public abstract class Ae2CraftingTermSlotMixin {
    // Each iteration assembles once before extracting replacement ingredients from ME storage.
    @Inject(method = "craftItem", cancellable = true, at = @At(value = "INVOKE_ASSIGN",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble("
                    + "Lnet/minecraft/world/item/crafting/RecipeInput;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private void actionlimits$check(CallbackInfoReturnable<ItemStack> cir, @Local(argsOnly = true) Player player,
            @Local RecipeHolder<?> recipe, @Local ItemStack output,
            @Share("recipe") LocalRef<ResourceLocation> selected) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (output.isEmpty() || !ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer())
                .canCraft(player.getUUID(), recipe.id(), output)) {
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        selected.set(recipe.id());
    }

    @Inject(method = "craftItem", at = @At("RETURN"))
    private void actionlimits$record(CallbackInfoReturnable<ItemStack> cir, @Local(argsOnly = true) Player player,
            @Share("recipe") LocalRef<ResourceLocation> selected) {
        ItemStack result = cir.getReturnValue();
        if (player instanceof ServerPlayer serverPlayer && selected.get() != null && !result.isEmpty()) {
            ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer())
                    .recordSuccessfulCraft(player.getUUID(), selected.get(), result);
        }
    }
}
