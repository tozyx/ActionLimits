package com.tozyx.actionlimits.api;

import net.minecraft.resources.ResourceLocation;

import java.util.Objects;
/** Define player lifetime crafting limit for a recipe.
 * <p>Each successful recipe execution consutes one use,
 * regardless of the number of results.
 * @param id id the unique rule identifier used to track each player's usage;
 * @param RecipeId recipeId the identifier of the recipe subject to this limit;
 * @param maxCrafts the maximum number of crafts allowed.
 * **/
public record CraftLimitRule (ResourceLocation id, ResourceLocation RecipeId, int maxCrafts){
    public CraftLimitRule{
        //check parameter
        Objects.requireNonNull(id, "rule id can't be NULL");
        Objects.requireNonNull(RecipeId, "recipe id can't be NULL");
        if(maxCrafts < 0){
            throw new IllegalArgumentException("maximum craft number must be non-negative");
        }
    }

}
