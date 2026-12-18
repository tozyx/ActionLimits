package com.tozyx.actionlimits.internal.data;

import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CraftLimitServiceTest {

    @BeforeAll
    static void initializeMinecraft(){
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test
    void blocksCraftingAfterLimitIsReached(){
        //prepare a rule allowing one craft
        UUID playerId = UUID.randomUUID();

        ResourceLocation ruleId = ResourceLocation.parse("actionlimits:test_stick");
        ResourceLocation ruleId2 = ResourceLocation.parse("actionlimis:testid2");
        ResourceLocation recipeId = ResourceLocation.parse("recipe:stick");
        ResourceLocation outputId = ResourceLocation.parse("minecraft:stick");
        ResourceLocation recipeId2 = ResourceLocation.parse("recipe:redstone");
        ResourceLocation recipeId3 = ResourceLocation.parse("minecraft:stone");
        ItemStack output = new ItemStack(Items.STICK, 4);
//        CraftLimitMatcher matcher = null;

        CraftLimitManager manager = new CraftLimitManager();
        manager.register(new CraftLimitRule(ruleId, new RecipeMatcher(Set.of(recipeId, recipeId2)), CountUnit.CRAFTS,1));
        manager.register(new CraftLimitRule(ruleId2, new OutputItemMatcher(Set.of(outputId)), CountUnit.ITEMS,8));

        //player data
        PlayerCraftUsage usage = new PlayerCraftUsage();

        CraftLimitService service = new CraftLimitService(manager, usage);

        //check initial state
        assertEquals(0, usage.getUsedAmount(playerId, ruleId));
        assertTrue(service.canCraft(playerId, recipeId, output));

        //record one successful craft
        service.recordSuccessfulCraft(playerId, recipeId, output);

        //check limit state
        assertEquals(1, usage.getUsedAmount(playerId, ruleId));
        assertEquals(4, usage.getUsedAmount(playerId, ruleId2));
        assertFalse(service.canCraft(playerId, recipeId, output));
        assertTrue(service.canCraft(playerId, outputId, output));

        //another output craft
        service.recordSuccessfulCraft(playerId, recipeId2, output);
        assertEquals(8, usage.getUsedAmount(playerId, ruleId2));
        assertFalse(service.canCraft(playerId, recipeId3, output));
    }
}
