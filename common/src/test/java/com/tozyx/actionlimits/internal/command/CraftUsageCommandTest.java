package com.tozyx.actionlimits.internal.command;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.TestWorld;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.*;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CraftUsageCommandTest extends IsolatedProviders {
    private static final String SET = "set Steve test:limit ";
    private static final String RESET = "reset Steve test:limit";
    private static final ResourceLocation RULE = ResourceLocation.parse("test:limit");
    private static final ResourceLocation OTHER = ResourceLocation.parse("test:other");
    private final UUID steve = UUID.randomUUID();
    private final UUID alex = UUID.randomUUID();
    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final List<String> replies = new ArrayList<>();
    private final List<Boolean> broadcasts = new ArrayList<>();
    @TempDir Path directory;
    private TestWorld world;
    private PlayerCraftUsage usage;
    private CommandSourceStack source;
    private int permission = 2;

    @BeforeEach
    void setup() throws Exception {
        world = TestWorld.open(directory);

        for (var id : List.of(RULE, OTHER)) {
            CraftLimitsApi.registerRules(id, registrar -> registrar.register(new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 5)));
        }
        usage = PlayerCraftUsage.get(world.server());
        usage.setUsedAmount(steve, RULE, 2);
        usage.setUsedAmount(steve, OTHER, 3);
        usage.setUsedAmount(alex, RULE, 4);
        world.storage().save();
        var players = mock(PlayerList.class);
        when(world.server().getPlayerList()).thenReturn(players);
        var target = mock(ServerPlayer.class);
        when(target.getUUID()).thenReturn(steve);
        when(target.getGameProfile()).thenReturn(new GameProfile(steve, "Steve"));
        when(players.getPlayerByName("Steve")).thenReturn(target);
        var admin = mock(ServerPlayer.class);
        when(admin.getUUID()).thenReturn(alex);
        source = mock(CommandSourceStack.class);
        when(source.getPlayerOrException()).thenReturn(admin);
        when(source.getServer()).thenReturn(world.server());
        when(source.hasPermission(anyInt())).thenAnswer(c -> permission >= c.<Integer>getArgument(0));
        doAnswer(c -> {
            Supplier<Component> message = c.getArgument(0);
            replies.add(message.get().getString());
            broadcasts.add(c.getArgument(1));
            return null;
        }).when(source).sendSuccess(any(), anyBoolean());
        ActionLimitsCommand.register(dispatcher);
    }

    @AfterEach
    void cleanup() {
        if (world != null) ActionLimitsRuntime.release(world.server());
    }

    private int run(String command) throws CommandSyntaxException {
        return dispatcher.execute("actionlimits craft " + command, source);
    }

    private void checkRecords(PlayerCraftUsage data, int expected) {
        assertEquals(expected, data.getUsedAmount(steve, RULE));
        assertEquals(3, data.getUsedAmount(steve, OTHER));
        assertEquals(4, data.getUsedAmount(alex, RULE));
    }

    private CommandSyntaxException reject(String command) {
        var error = assertThrows(CommandSyntaxException.class, () -> run(command));
        checkRecords(usage, 2);
        assertFalse(usage.isDirty());
        assertTrue(replies.isEmpty());
        return error;
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void nonAdminsCannotWrite(int level) {
        permission = level;
        reject(SET + 1);
        reject(RESET);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 3, 5})
    void setChangesOnlyTargetAndReportsPreviousAmount(int amount) throws Exception {
        assertEquals(1, run(SET + amount));
        checkRecords(usage, amount);
        assertTrue(usage.isDirty());
        assertEquals(List.of(true), broadcasts);
        assertEquals(List.of("Updated crafting usage for Steve [test:limit]: 2 -> " + amount), replies);
    }

    @Test
    void resetReportsChangeToAdmins() throws Exception {
        assertEquals(1, run(RESET));
        checkRecords(usage, 0);
        assertEquals(List.of(true), broadcasts);
        assertEquals(List.of("Reset crafting usage for Steve [test:limit]: 2 -> 0"), replies);
    }

    @Test
    void repeatedResetDoesNotDirtySavedData() throws Exception {
        run(RESET);
        world.storage().save();
        assertEquals(1, run(RESET));
        assertFalse(usage.isDirty());
        checkRecords(usage, 0);
    }

    @Test
    void aboveLimitIsRejected() {
        assertEquals("Amount 6 exceeds the rule limit of 5", reject(SET + 6).getRawMessage().getString());
    }

    @Test
    void negativeAmountFailsDuringParsing() {
        assertSame(CommandSyntaxException.BUILT_IN_EXCEPTIONS.integerTooLow(), reject(SET + "-1").getType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"set Steve test:missing 1", "reset Steve test:missing"})
    void unknownRuleIsRejected(String command) {
        assertEquals("Unknown crafting rule: test:missing", reject(command).getRawMessage().getString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"set Offline test:limit 1", "reset Offline test:limit"})
    void offlineTargetIsRejected(String command) {
        reject(command);
        verify(world.server().getPlayerList()).getPlayerByName("Offline");
    }

    @Test
    void consoleCanEditAndQueryOnlinePlayer() throws Exception {
        doCallRealMethod().when(source).getPlayerOrException();
        run(SET + 3);
        run("query test:limit Steve");
        assertTrue(replies.get(1).contains("Used: 3\nLimit: 5\nRemaining: 2"));
        run(RESET);
        run("query test:limit Steve");
        assertTrue(replies.get(3).contains("Used: 0\nLimit: 5\nRemaining: 5"));
        assertEquals(List.of(true, false, true, false), broadcasts);
        verify(source, never()).getPlayerOrException();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4})
    void changesSurviveFreshStorage(int amount) throws Exception {
        run(amount == 0 ? RESET : SET + amount);
        world.storage().save();
        checkRecords(PlayerCraftUsage.get(TestWorld.open(directory).server()), amount);
    }
}
