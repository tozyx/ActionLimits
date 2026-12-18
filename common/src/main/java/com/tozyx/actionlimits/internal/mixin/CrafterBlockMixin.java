package com.tozyx.actionlimits.internal.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CrafterBlock.class)
public abstract class CrafterBlockMixin {
    @ModifyExpressionValue(method = "dispenseFrom", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble("
                    + "Lnet/minecraft/world/item/crafting/RecipeInput;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack actionlimits$filterOutput(ItemStack output, BlockState state, ServerLevel level,
                                                @Local RecipeHolder<CraftingRecipe> recipe) {
        // Vanilla rejects empty results before updating the block, dispensing or consuming inputs.
        if (output.isEmpty() || CraftLimitsApi.canAutomatedCraft(level.getServer(), recipe.id(), output)) {
            return output;
        }
        return ItemStack.EMPTY;
    }
}
