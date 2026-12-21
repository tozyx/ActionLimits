package com.tozyx.actionlimits.internal.mixin.compat.create;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Optional;
import java.util.function.Function;

@Pseudo
@Mixin(targets = "com.simibubi.create.content.equipment.blueprint.BlueprintEntity", remap = false)
public abstract class CreateBlueprintEntityMixin {
    // Create extracts ingredients before assembling. An empty result rolls back just this iteration.
    @WrapOperation(method = "interactAt", require = 1, allow = 1, at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;map(Ljava/util/function/Function;)Ljava/util/Optional;"))
    Optional<ItemStack> actionlimits$check(Optional<RecipeHolder<CraftingRecipe>> candidate,
            Function<RecipeHolder<CraftingRecipe>, ItemStack> assemble, Operation<Optional<ItemStack>> original,
            @Local(argsOnly = true) Player player, @Share("blueprintRecipe") LocalRef<ResourceLocation> selected,
            @Share("blueprintOutput") LocalRef<ItemStack> output) {
        selected.set(null);
        output.set(null);
        Optional<ItemStack> result = original.call(candidate, assemble);
        if (!(player instanceof ServerPlayer serverPlayer) || candidate.isEmpty()
                || result.isEmpty() || result.get().isEmpty()) {
            return result;
        }

        ResourceLocation id = candidate.get().id();
        if (!ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer())
                .canCraft(player.getUUID(), id, result.get())) {
            return Optional.empty();
        }
        selected.set(id);
        output.set(result.get().copy());
        return result;
    }

    // Only the first call delivers the product. The second returns crafting remainders.
    @WrapOperation(method = "interactAt", require = 1, allow = 1, at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/entity/player/Inventory;placeItemBackInInventory("
                    + "Lnet/minecraft/world/item/ItemStack;)V"))
    void actionlimits$deliver(Inventory inventory, ItemStack stack, Operation<Void> original,
            @Local(argsOnly = true) Player player, @Share("blueprintRecipe") LocalRef<ResourceLocation> selected,
            @Share("blueprintOutput") LocalRef<ItemStack> output) {
        ResourceLocation id = selected.get();
        ItemStack snapshot = output.get();
        selected.set(null);
        output.set(null);
        boolean hasProduct = !stack.isEmpty();
        original.call(inventory, stack);
        if (hasProduct && id != null && snapshot != null && player instanceof ServerPlayer serverPlayer) {
            ActionLimitsRuntime.getCraftLimitService(serverPlayer.level().getServer())
                    .recordSuccessfulCraft(player.getUUID(), id, snapshot);
        }
    }
}
