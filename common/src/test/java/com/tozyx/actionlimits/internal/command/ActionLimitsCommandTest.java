package com.tozyx.actionlimits.internal.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tozyx.actionlimits.api.craft.AutomationPolicy;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.OutputItemMatcher;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.TestWorld;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ActionLimitsCommandTest extends IsolatedProviders {
    private static final String COMMAND = "actionlimits craft rules";
    private final List<String> replies = new ArrayList<>();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final List<CraftLimitRule> rules = new ArrayList<>();
    private TestWorld world;
    private CommandSourceStack source;

    @BeforeEach
    void setup(@TempDir Path directory) throws IOException {
        world = TestWorld.open(directory);
        CraftLimitsApi.registerRules(ResourceLocation.parse("test:commands"),
                registrar -> rules.forEach(registrar::register));
        source = mock(CommandSourceStack.class);
        when(source.getServer()).thenReturn(world.server());
        when(source.hasPermission(anyInt())).thenAnswer(call -> call.<Integer>getArgument(0) <= 2);
        doAnswer(call -> {
            Supplier<Component> message = call.getArgument(0);
            assertEquals(Boolean.FALSE, call.getArgument(1, Boolean.class));
            replies.add(message.get().getString());
            return null;
        }).when(source).sendSuccess(any(), anyBoolean());
        ActionLimitsCommand.register(dispatcher);
    }

    @AfterEach
    void cleanup() {
        if (world != null) ActionLimitsRuntime.release(world.server());
    }

    private CraftLimitRule add(String name) {
        var id = ResourceLocation.parse("test:" + name);
        var rule = new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 1);
        rules.add(rule);
        return rule;
    }

    @Test
    void queryPreservesTranslationKeyAndNestedUnit() throws CommandSyntaxException {
        add("translation");
        var player = mock(ServerPlayer.class);
        UUID id = UUID.randomUUID();
        when(player.getUUID()).thenReturn(id);
        when(player.getGameProfile()).thenReturn(new GameProfile(id, "Alex"));
        when(source.getPlayerOrException()).thenReturn(player);
        doAnswer(call -> {
            Supplier<Component> reply = call.getArgument(0);
            var text = assertInstanceOf(TranslatableContents.class, reply.get().getContents());
            assertEquals("commands.actionlimits.craft.query.success", text.getKey());
            assertNotNull(text.getFallback());
            var unit = assertInstanceOf(Component.class, text.getArgs()[2]);
            var nested = assertInstanceOf(TranslatableContents.class, unit.getContents());
            assertEquals("actionlimits.count_unit.crafts", nested.getKey());
            assertEquals("Crafts", nested.getFallback());
            return null;
        }).when(source).sendSuccess(any(), eq(false));
        dispatcher.execute("actionlimits craft query test:translation", source);
        verify(source).sendSuccess(any(), eq(false));
    }

    @Nested
    class QueryTests {
        private static final String QUERY = "actionlimits craft query test:limit";
        private final PlayerList online = mock(PlayerList.class);
        private final ServerPlayer alex = player("Alex");
        private final ServerPlayer steve = player("Steve");
        private final ResourceLocation id = ResourceLocation.parse("test:limit");

        private ServerPlayer player(String name) {
            var player = mock(ServerPlayer.class);
            var profile = new GameProfile(UUID.randomUUID(), name);
            when(player.getUUID()).thenReturn(profile.getId());
            when(player.getGameProfile()).thenReturn(profile);
            return player;
        }

        @BeforeEach
        void registerPlayersAndRule() throws CommandSyntaxException {
            when(world.server().getPlayerList()).thenReturn(online);
            when(online.getPlayerByName("Steve")).thenReturn(steve);
            when(source.getPlayerOrException()).thenReturn(alex);
            var rule = new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 5);
            rules.add(rule);
        }

        private void permission(int level) {
            when(source.hasPermission(anyInt())).thenAnswer(call -> call.<Integer>getArgument(0) <= level);
        }

        private void console() throws CommandSyntaxException {
            doCallRealMethod().when(source).getPlayerOrException();
        }

        private void check(String command, String name, String unit, int used, int limit, int remaining)
                throws CommandSyntaxException {
            assertEquals(1, dispatcher.execute(command, source));
            assertEquals(List.of("Player: " + name, "Rule ID: " + command.split(" ")[3], "Count Unit: " + unit,
                    "Used: " + used, "Limit: " + limit, "Remaining: " + remaining),
                    String.join("\n", replies).lines().toList());
        }

        @Test
        void ordinaryPlayerQueriesSelf() throws CommandSyntaxException {
            permission(0);
            ActionLimitsRuntime.getCraftLimitService(world.server()).setUsedAmount(alex.getUUID(), id, 2);
            check(QUERY, "Alex", "Crafts", 2, 5, 3);
        }

        @Test
        void nonAdminsCannotSpecifyTargets() {
            for (int level : List.of(0, 1)) {
                permission(level);
                for (String target : List.of("Steve", "@p")) {
                    assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(QUERY + " " + target, source));
                }
            }
            verify(online, never()).getPlayerByName(anyString());
            assertTrue(replies.isEmpty());
        }

        @Test
        void adminCanQuerySelf() throws CommandSyntaxException {
            ActionLimitsRuntime.getCraftLimitService(world.server()).setUsedAmount(alex.getUUID(), id, 3);
            check(QUERY, "Alex", "Crafts", 3, 5, 2);
        }

        @Test
        void adminGetsTargetsUsageInsteadOfOwn() throws CommandSyntaxException {
            var service = ActionLimitsRuntime.getCraftLimitService(world.server());
            service.setUsedAmount(alex.getUUID(), id, 1);
            service.setUsedAmount(steve.getUUID(), id, 4);
            check(QUERY + " Steve", "Steve", "Crafts", 4, 5, 1);
            verify(source, never()).getPlayerOrException();
        }

        @Test
        void consoleNeedsAnExplicitTarget() throws CommandSyntaxException {
            console();
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(QUERY, source));
            verify(source).getPlayerOrException();
            assertTrue(replies.isEmpty());
        }

        @Test
        void consoleCanQueryOnlinePlayer() throws CommandSyntaxException {
            console();
            ActionLimitsRuntime.getCraftLimitService(world.server()).setUsedAmount(steve.getUUID(), id, 2);
            check(QUERY + " Steve", "Steve", "Crafts", 2, 5, 3);
        }

        @Test
        void unknownRuleProducesCommandError() {
            var error = assertThrows(CommandSyntaxException.class,
                    () -> dispatcher.execute("actionlimits craft query test:missing", source));
            assertEquals("Unknown crafting rule: test:missing", error.getRawMessage().getString());
            assertTrue(replies.isEmpty());
        }

        @Test
        void unusedRuleShowsFullAllowanceWithoutDirtyingStorage() throws CommandSyntaxException {
            check(QUERY, "Alex", "Crafts", 0, 5, 5);
            assertFalse(com.tozyx.actionlimits.internal.data.PlayerCraftUsage.get(world.server()).isDirty());
        }

        @Test
        void exhaustedRuleShowsZeroRemaining() throws CommandSyntaxException {
            ActionLimitsRuntime.getCraftLimitService(world.server()).setUsedAmount(alex.getUUID(), id, 5);
            check(QUERY, "Alex", "Crafts", 5, 5, 0);
        }

        @Test
        void itemRuleReportsActualOutputCount() throws CommandSyntaxException {
            var itemRule = addItemRule();
            ActionLimitsRuntime.getCraftLimitService(world.server()).recordSuccessfulCraft(alex.getUUID(), itemRule,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK, 4));
            check("actionlimits craft query test:items", "Alex", "Items", 4, 10, 6);
        }

        private ResourceLocation addItemRule() {
            var items = ResourceLocation.parse("test:items");
            rules.add(
                    new CraftLimitRule(items, new RecipeMatcher(Set.of(items)), CountUnit.ITEMS, 10));
            return items;
        }

        @Test
        void offlineTargetDoesNotFallBackToSelf() {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(QUERY + " Offline", source));
            verify(online).getPlayerByName("Offline");
            assertTrue(replies.isEmpty());
        }
    }

    private static final String INFO = "actionlimits craft info ";

    @Test
    void showsSortedRecipeTargetsByRuleId() throws CommandSyntaxException {
        var rule = new CraftLimitRule(ResourceLocation.parse("demo:shared"),
                new RecipeMatcher(Set.of(ResourceLocation.parse("demo:z"), ResourceLocation.parse("demo:a"))),
                CountUnit.CRAFTS, 7);
        rules.add(rule);
        assertEquals(1, dispatcher.execute(INFO + "demo:shared", source));
        assertEquals(List.of("Rule ID: demo:shared", "Matcher: Recipe", "Recipes: demo:a, demo:z",
                "Count Unit: Crafts", "Limit: 7", "Automation: Blocked"), String.join("\n", replies).lines().toList());
    }

    @Test
    void showsOutputItemsAndItemLimit() throws CommandSyntaxException {
        var rule = new CraftLimitRule(ResourceLocation.parse("demo:wood"),
                new OutputItemMatcher(Set.of(ResourceLocation.parse("minecraft:stick"))), CountUnit.ITEMS, 12, AutomationPolicy.IGNORE);
        rules.add(rule);
        dispatcher.execute(INFO + rule.id(), source);
        assertEquals(List.of("Rule ID: demo:wood", "Matcher: Output Item", "Items: minecraft:stick",
                "Count Unit: Items", "Limit: 12", "Automation: Rule ignored"), String.join("\n", replies).lines().toList());
    }

    @Test
    void describesCustomMatcherWithoutEvaluatingIt() throws CommandSyntaxException {
        var rule = new CraftLimitRule(ResourceLocation.parse("demo:custom"),
                (recipe, output) -> fail("Info must not run a matcher"), CountUnit.CRAFTS, 1);
        rules.add(rule);
        dispatcher.execute(INFO + rule.id(), source);
        assertTrue(String.join("\n", replies).contains("Matcher: Custom"));
    }

    private List<String> complete(String prefix) {
        var parsed = dispatcher.parse(INFO + prefix, source);
        return dispatcher.getCompletionSuggestions(parsed).join().getList().stream()
                .map(suggestion -> suggestion.apply(INFO + prefix)).sorted().toList();
    }

    @Test
    void suggestsLiveRuleIdsAndFiltersByPrefix() {
        assertTrue(complete("").isEmpty());
        ActionLimitsRuntime.release(world.server());
        add("alpha");
        add("beta");
        assertEquals(List.of(INFO + "test:alpha", INFO + "test:beta"), complete(""));
        assertEquals(List.of(INFO + "test:alpha"), complete("test:al"));
        assertTrue(complete("other:").isEmpty());
    }

    @Test
    void rejectsMissingMalformedAndUnknownIds() {
        for (String input : List.of(INFO, INFO + "BAD", COMMAND + " info test:a")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(input, source));
        }
        var error = assertThrows(CommandSyntaxException.class,
                () -> dispatcher.execute(INFO + "demo:missing", source));
        assertEquals("Unknown crafting rule: demo:missing", error.getRawMessage().getString());
        assertTrue(replies.isEmpty());
    }

    @Test
    void levelOneCannotInspectOrSuggestRules() {
        add("private");
        when(source.hasPermission(anyInt())).thenAnswer(call -> call.<Integer>getArgument(0) <= 1);
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(INFO + "test:private", source));
        assertTrue(complete("").isEmpty());
        ActionLimitsRuntime.release(world.server());
        verify(source, never()).getServer();
        assertTrue(replies.isEmpty());
    }

    @Test
    void levelOneCannotExecuteOrReadServerData() {
        when(source.hasPermission(anyInt())).thenAnswer(call -> call.<Integer>getArgument(0) <= 1);
        assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(COMMAND, source));
        verify(source, never()).getServer();
        assertTrue(replies.isEmpty());
    }

    @Test
    void levelTwoCanQueryEmptyRegistryWithoutPlayer() throws CommandSyntaxException {
        assertEquals(1, dispatcher.execute(COMMAND, source));
        assertEquals(List.of("Registered crafting rules: 0"), replies);
        verify(source, never()).getPlayerOrException();
    }

    @Test
    void listsEachLiveRuleOnceWithoutAssumingMapOrder() throws CommandSyntaxException {
        add("first");
        dispatcher.execute(COMMAND, source);
        assertEquals(List.of("Registered crafting rules: 1", "- test:first"), replies);
        replies.clear();
        ActionLimitsRuntime.release(world.server());
        add("second");
        assertEquals(1, dispatcher.execute(COMMAND, source));
        assertEquals(3, replies.size());
        assertEquals("Registered crafting rules: 2", replies.getFirst());
        assertEquals(Set.of("- test:first", "- test:second"), new HashSet<>(replies.subList(1, 3)));
    }

    @Test
    void rebuiltDispatcherCanQueryExistingRules() throws CommandSyntaxException {
        add("existing");
        var rebuilt = new CommandDispatcher<CommandSourceStack>();
        ActionLimitsCommand.register(rebuilt);
        assertEquals(1, rebuilt.execute(COMMAND, source));
        assertEquals(List.of("Registered crafting rules: 1", "- test:existing"), replies);
    }

    @Test
    void invalidCommandsDoNotSendPartialResults() {
        for (String input : List.of("actionlimits", "actionlimits craft", COMMAND + " extra")) {
            assertThrows(CommandSyntaxException.class, () -> dispatcher.execute(input, source));
        }
        assertTrue(replies.isEmpty());
    }

    @Test
    void rulesSnapshotIsImmutableAndIndependent() {
        var first = add("first");
        var manager = ActionLimitsRuntime.getRuleManager(world.server());
        var snapshot = manager.getRules();
        assertThrows(UnsupportedOperationException.class, snapshot::clear);
        ActionLimitsRuntime.release(world.server());
        add("second");
        assertEquals(List.of(first), List.copyOf(snapshot));
        assertEquals(1, manager.getRules().size());
        assertEquals(2, ActionLimitsRuntime.getRuleManager(world.server()).getRules().size());
    }
}
