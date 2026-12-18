package com.tozyx.actionlimits.internal.reload;

import com.google.gson.JsonParseException;
import com.tozyx.actionlimits.api.craft.*;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CraftRuleParserTest extends IsolatedProviders {
    private static final ResourceLocation FILE = ResourceLocation.parse("pack:crafting_limits/gear/elytra.json");
    private static final ResourceLocation ID = ResourceLocation.parse("pack:gear/elytra");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("addon:craft_elytra");
    private static final String VALID = """
            {"recipes":["addon:craft_elytra"],"limit":1}
            """;

    private static CraftLimitRule parse(String source) {
        return CraftRuleParser.parse(FILE, new StringReader(source));
    }

    private static Resource resource(String source) {
        return new Resource(mock(PackResources.class),
                () -> new ByteArrayInputStream(source.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void errorIdentifiesTheInvalidArrayEntry() {
        var error = assertThrows(JsonParseException.class, () -> parse("""
                {"recipes":["pack:valid","Bad:id"],"limit":1}
                """));
        assertTrue(error.getMessage().contains("$.recipes[1]"), error.getMessage());
    }

    @Test
    void nestedFileIdAndDefaults() {
        assertEquals(new CraftLimitRule(ID, new RecipeMatcher(Set.of(RECIPE)), CountUnit.CRAFTS, 1,
                AutomationPolicy.DENY), parse(VALID));
        assertEquals(0, parse(VALID.replace("1", "0")).limit());
    }

    @Test
    void explicitSettingsAndSharedRecipes() {
        var rule = parse("""
                {"automation":"ignore","count_unit":"items","limit":2147483647,
                 "recipes":["addon:craft_elytra","pack:alternate"]}
                """);
        assertEquals(Integer.MAX_VALUE, rule.limit());
        assertEquals(AutomationPolicy.IGNORE, rule.automationPolicy());
        assertEquals(CountUnit.ITEMS, rule.countUnit());
        assertEquals(new RecipeMatcher(Set.of(RECIPE, ResourceLocation.parse("pack:alternate"))), rule.matcher());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "[]", "{}", "{", "{'limit':1}", "{}{}", "true",
            "{\"recipes\":[\"pack:a\"]}", "{\"limit\":1}"})
    void malformedOrIncomplete(String json) {
        assertTrue(assertThrows(JsonParseException.class, () -> parse(json)).getMessage().contains(FILE.toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "1.01", "2147483648", "1e1000", "\"1\"", "false", "null", "[]", "{}"})
    void invalidLimit(String value) {
        var error = assertThrows(JsonParseException.class, () -> parse(VALID.replace("1", value)));
        assertTrue(error.getMessage().contains("limit"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"[]", "null", "\"pack:a\"", "[42]", "[\"missing_namespace\"]",
            "[\"pack:\"]", "[\":a\"]", "[\"BAD:a\"]", "[\"pack:a\",\"pack:a\"]"})
    void invalidRecipes(String value) {
        var error = assertThrows(JsonParseException.class, () -> parse(VALID.replace("[\"addon:craft_elytra\"]", value)));
        assertTrue(error.getMessage().contains("recipes"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"limit\":2", "\"automation\":\"allow\"", "\"count_unit\":false",
            "\"count_unit\":\"blocks\"", "\"automaton\":\"deny\"", "\"id\":\"pack:other\""})
    void duplicateUnknownOrInvalidField(String field) {
        assertThrows(JsonParseException.class, () -> parse(VALID.replace("}", "," + field + "}")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pack:recipes/a.json", "pack:crafting_limits/.json", "pack:crafting_limits/a.txt"})
    void invalidResourcePath(String file) {
        assertThrows(JsonParseException.class, () ->
                CraftRuleParser.parse(ResourceLocation.parse(file), new StringReader(VALID)));
    }

    @Test
    void unreadableResourceReportsFile() {
        var bad = new Resource(mock(PackResources.class), () -> { throw new IOException("read failed"); });
        var error = assertThrows(JsonParseException.class, () -> CraftRuleParser.parseAll(Map.of(FILE, bad)));
        assertTrue(error.getMessage().contains(FILE.toString()));
        assertInstanceOf(IOException.class, error.getCause());
    }

    @Test
    void batchPublishesOnlyAfterCompleteValidation(@TempDir Path root) throws Exception {
        var server = TestWorld.open(root).server();
        when(server.isSameThread()).thenReturn(true);
        try {
            ActionLimitsRuntime.initialize(server);
            var data = new LinkedHashMap<ResourceLocation, Resource>();
            data.put(FILE, resource(VALID));
            var rules = CraftRuleParser.parseAll(data);
            assertThrows(UnsupportedOperationException.class, rules::clear);
            ActionLimitsRuntime.replaceDynamicRules(server, rules);
            var output = new ItemStack(Items.ELYTRA);
            assertFalse(CraftLimitsApi.canAutomatedCraft(server, RECIPE, output));
            assertTrue(CraftLimitsApi.canAutomatedCraft(server, ResourceLocation.parse("other:elytra"), output));
            var active = ActionLimitsRuntime.getRuleManager(server);
            data.put(FILE, resource(VALID.replace("1", "3")));
            data.put(ResourceLocation.parse("pack:crafting_limits/bad.json"), resource("{}"));
            assertThrows(JsonParseException.class, () ->
                    ActionLimitsRuntime.replaceDynamicRules(server, CraftRuleParser.parseAll(data)));
            assertSame(active, ActionLimitsRuntime.getRuleManager(server));
            assertEquals(1, CraftLimitsApi.findRule(server, ID).orElseThrow().limit());
            ActionLimitsRuntime.replaceDynamicRules(server, CraftRuleParser.parseAll(Map.of()));
            assertTrue(CraftLimitsApi.findRule(server, ID).isEmpty());
        } finally {
            ActionLimitsRuntime.release(server);
        }
    }
}
