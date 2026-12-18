package com.tozyx.actionlimits.internal.mixin.compat.refinedstorage;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import java.util.function.Function;

@Pseudo
@Mixin(targets = "com.refinedmods.refinedstorage.common.autocrafting.PatternResolver", remap = false)
public abstract class RsPatternResolverMixin {
    @Unique
    private static final ThreadLocal<ResourceLocation> actionlimits$currentRecipe = new ThreadLocal<>();

    // The resolver maps RecipeHolder to CraftingRecipe before it computes the output.
    @WrapOperation(method = "getCraftingPattern", allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;map(Ljava/util/function/Function;)Ljava/util/Optional;"))
    private Optional<?> actionlimits$capture(Optional<RecipeHolder<?>> candidate, Function<?, ?> mapper,
            Operation<Optional<?>> original, @Share("recipe") LocalRef<ResourceLocation> selected) {
        if (candidate.isPresent()) {
            selected.set(candidate.get().id());
        }
        return original.call(candidate, mapper);
    }

    // getOutput runs synchronously inside flatMap. Restore the outer ID on recursion or failure.
    @WrapOperation(method = "getCraftingPattern", allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;flatMap(Ljava/util/function/Function;)Ljava/util/Optional;"))
    private Optional<?> actionlimits$resolve(Optional<?> recipe, Function<?, ?> mapper,
            Operation<Optional<?>> original, @Share("recipe") LocalRef<ResourceLocation> selected) {
        if (recipe.isEmpty()) {
            return original.call(recipe, mapper);
        }
        var previous = actionlimits$currentRecipe.get();
        actionlimits$currentRecipe.set(selected.get());
        try {
            return original.call(recipe, mapper);
        } finally {
            if (previous == null) {
                actionlimits$currentRecipe.remove();
            } else {
                actionlimits$currentRecipe.set(previous);
            }
        }
    }

    @ModifyExpressionValue(method = "getOutput", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/item/crafting/CraftingRecipe;assemble("
                    + "Lnet/minecraft/world/item/crafting/RecipeInput;"
                    + "Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack actionlimits$filter(ItemStack output, @Local(argsOnly = true) Level world) {
        var id = actionlimits$currentRecipe.get();
        if (id != null && world instanceof ServerLevel level && !output.isEmpty()
                && !CraftLimitsApi.canAutomatedCraft(level.getServer(), id, output)) {
            return ItemStack.EMPTY;
        }
        return output;
    }
}
