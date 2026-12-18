package com.tozyx.actionlimits.internal.mixin.compat.ae2;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.tozyx.actionlimits.internal.compat.Ae2CraftingPattern;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Pseudo
@Mixin(targets = "appeng.helpers.patternprovider.PatternProviderLogic", remap = false)
public abstract class Ae2PatternProviderMixin {
    // Skip publication without modifying the encoded pattern or the player's inventory.
    @Coerce
    @WrapOperation(method = "updatePatterns", at = @At(value = "INVOKE",
            target = "Lappeng/api/crafting/PatternDetailsHelper;decodePattern("
                    + "Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;)"
                    + "Lappeng/api/crafting/IPatternDetails;"))
    private Object actionlimits$filter(ItemStack stack, Level world, Operation<Object> decode) {
        Object pattern = decode.call(stack, world);
        if (world instanceof ServerLevel level && pattern instanceof Ae2CraftingPattern crafting
                && !crafting.actionlimits$allowsAutomation(level)) {
            return null;
        }
        return pattern;
    }
}
