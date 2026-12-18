package com.tozyx.actionlimits.internal.mixin.compat.create;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import java.util.function.Function;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.kinetics.crafter.RecipeGridHandler", remap = false)
public abstract class CreateRecipeGridHandlerMixin {
    // Both regular and mechanical recipes are assembled via Optional.map.
    @WrapOperation(method = "tryToApplyRecipe", require = 2, allow = 2,
            at = @At(value = "INVOKE", target = "Ljava/util/Optional;map(Ljava/util/function/Function;)Ljava/util/Optional;"))
    private static Optional<?> actionlimits$captureRecipe(Optional<?> candidate, Function<?, ?> assemble,
            Operation<Optional<?>> original, @Share("selectedRecipe") LocalRef<ResourceLocation> selected) {
        Optional<?> result = original.call(candidate, assemble);
        if (result.isPresent() && candidate.orElse(null) instanceof RecipeHolder<?> holder) {
            selected.set(holder.id());
        }
        return result;
    }

    // Reject only the final result. Returning null earlier would trigger Create's fallback recipe lookup.
    @ModifyReturnValue(method = "tryToApplyRecipe", at = @At("RETURN"))
    private static ItemStack actionlimits$filterResult(ItemStack output, @Local(argsOnly = true) Level world,
            @Share("selectedRecipe") LocalRef<ResourceLocation> selected) {
        if (output == null || output.isEmpty() || !(world instanceof ServerLevel level)) {
            return output;
        }
        ResourceLocation id = selected.get();
        return id == null || CraftLimitsApi.canAutomatedCraft(level.getServer(), id, output) ? output : null;
    }
}
