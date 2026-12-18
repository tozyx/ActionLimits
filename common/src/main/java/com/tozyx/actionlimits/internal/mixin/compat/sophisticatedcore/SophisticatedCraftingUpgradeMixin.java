package com.tozyx.actionlimits.internal.mixin.compat.sophisticatedcore;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.p3pp3rf1y.sophisticatedcore.upgrades.crafting.CraftingUpgradeContainer", remap = false)
public abstract class SophisticatedCraftingUpgradeMixin {
    @Shadow private RecipeHolder<CraftingRecipe> lastRecipe;

    // Vanilla clears the holder after awarding a recipe. Core can reuse lastRecipe without
    // setting it again. Restore it so ResultSlot checks and charges each take exactly once.
    @Inject(method = "updateCraftingResult", at = @At("RETURN"))
    private void actionlimits$restoreRecipe(Level level, Player player, CraftingContainer grid,
            ResultContainer result, ResultSlot slot, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer serverPlayer) || lastRecipe == null || !slot.hasItem()
                || result.getRecipeUsed() == lastRecipe) {
            return;
        }
        if (!result.setRecipeUsed(level, serverPlayer, lastRecipe)) {
            result.setRecipeUsed(null);
            slot.set(ItemStack.EMPTY);
        }
    }
}
