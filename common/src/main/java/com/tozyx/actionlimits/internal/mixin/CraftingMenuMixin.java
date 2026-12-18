package com.tozyx.actionlimits.internal.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
    @ModifyExpressionValue(
            method = "slotChangedCraftingGrid",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;"
                    + "assemble(Lnet/minecraft/world/item/crafting/RecipeInput;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;)"
                    + "Lnet/minecraft/world/item/ItemStack;"
            )
    )
    private static ItemStack actionLimits$checkOutput(ItemStack output, AbstractContainerMenu menu,
                                                      Level level,
                                                      Player player,
                                                      CraftingContainer input,
                                                      ResultContainer result,
                                                      RecipeHolder<CraftingRecipe> cachedRecipe) {
        if (output.isEmpty() || !(player instanceof ServerPlayer serverPlayer)) {
            return output;
        }

        RecipeHolder<?> recipe = result.getRecipeUsed();
        if (recipe == null) {
            return output;
        }

        CraftLimitService service = ActionLimitsRuntime.getCraftLimitService(level.getServer());

        if (!service.canCraft(serverPlayer.getUUID(), recipe.id(), output)) {
            result.setRecipeUsed(null);
            return ItemStack.EMPTY;
        }

        return output;


    }

}
