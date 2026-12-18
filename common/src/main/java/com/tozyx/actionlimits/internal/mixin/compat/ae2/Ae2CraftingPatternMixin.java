package com.tozyx.actionlimits.internal.mixin.compat.ae2;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.internal.compat.Ae2CraftingPattern;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "appeng.crafting.pattern.AECraftingPattern", remap = false)
public abstract class Ae2CraftingPatternMixin implements Ae2CraftingPattern {
    @Shadow @Final private RecipeHolder<?> recipeHolder;
    @Shadow @Final private ItemStack output;

    @Override
    public boolean actionlimits$allowsAutomation(ServerLevel level) {
        return !output.isEmpty() && CraftLimitsApi.canAutomatedCraft(level.getServer(), recipeHolder.id(), output);
    }

    // Directly installed patterns bypass the provider. Substitutions may change the actual output.
    @ModifyReturnValue(method = "assemble", at = @At("RETURN"))
    private ItemStack actionlimits$filter(ItemStack result, @Local(argsOnly = true) Level world) {
        if (world instanceof ServerLevel level && !result.isEmpty()
                && !CraftLimitsApi.canAutomatedCraft(level.getServer(), recipeHolder.id(), result)) {
            return ItemStack.EMPTY;
        }
        return result;
    }
}
