package com.tozyx.actionlimits.internal.runtime;

import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.support.IsolatedProviders;
import net.minecraft.resources.ResourceLocation;
import com.tozyx.actionlimits.internal.data.CraftLimitService;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.internal.rule.CraftLimitManager;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.mockito.Mockito.mock;
import static org.junit.jupiter.api.Assertions.*;

class ActionLimitsRuntimeTest extends IsolatedProviders {
    @TempDir
    Path directory;

    private final List<MinecraftServer> servers = new ArrayList<>();

    @AfterEach
    void releaseTestContexts() {
        servers.forEach(ActionLimitsRuntime::release);
    }

    @Test
    void sameServerReusesItsContext() throws Exception {
        TestWorld world = open("first");

        assertSame(ActionLimitsRuntime.getCraftLimitService(world.server()),
                ActionLimitsRuntime.getCraftLimitService(world.server()));
        assertSame(ActionLimitsRuntime.getRuleManager(world.server()),
                ActionLimitsRuntime.getRuleManager(world.server()));
    }

    @Test
    void releaseRecreatesOnlyTheTargetContextAndKeepsUsage() throws Exception {
        TestWorld first = open("first");
        TestWorld second = open("second");
        CraftLimitService firstService = ActionLimitsRuntime.getCraftLimitService(first.server());
        CraftLimitManager firstRules = ActionLimitsRuntime.getRuleManager(first.server());
        CraftLimitService secondService = ActionLimitsRuntime.getCraftLimitService(second.server());
        PlayerCraftUsage usage = PlayerCraftUsage.get(first.server());

        ActionLimitsRuntime.release(first.server());

        assertNotSame(firstService, ActionLimitsRuntime.getCraftLimitService(first.server()));
        assertNotSame(firstRules, ActionLimitsRuntime.getRuleManager(first.server()));
        assertSame(secondService, ActionLimitsRuntime.getCraftLimitService(second.server()));
        assertSame(usage, PlayerCraftUsage.get(first.server()));
    }

    @Test
    void repeatedReleaseAndReleaseBeforeInitializationAreSafe() throws Exception {
        TestWorld first = open("first");
        TestWorld second = open("second");
        CraftLimitService secondService = ActionLimitsRuntime.getCraftLimitService(second.server());

        ActionLimitsRuntime.release(first.server());
        ActionLimitsRuntime.release(first.server());

        assertSame(secondService, ActionLimitsRuntime.getCraftLimitService(second.server()));
        assertNotNull(ActionLimitsRuntime.getCraftLimitService(first.server()));
    }

    @Test
    void failedStorageLoadDoesNotLeaveACachedContext() throws Exception {
        TestWorld world = open("failed");
        Files.write(world.dataDirectory().resolve("actionlimits_craft.dat"), new byte[]{0, 1, 2, 3});
        assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.getCraftLimitService(world.server()));

        // Simulate an administrator restoring the storage cache after the failed initialization.
        world.storage().set("actionlimits_craft", new PlayerCraftUsage());

        assertNotNull(ActionLimitsRuntime.getCraftLimitService(world.server()));
    }

    @Test
    void startupLoadsRulesAndSavedUsageBeforeQueries() throws Exception {
        var id = ResourceLocation.parse("test:startup");
        var player = UUID.randomUUID();
        var initial = open("saved");
        PlayerCraftUsage.get(initial.server()).addUsedAmount(player, id, 3);
        initial.storage().save();

        var world = open("saved");
        var calls = new AtomicInteger();
        CraftLimitsApi.registerRules(id, registrar -> {
            calls.incrementAndGet();
            registrar.register(new CraftLimitRule(id, (recipe, output) -> true, CountUnit.CRAFTS, 5));
        });
        ActionLimitsRuntime.initialize(world.server());
        assertEquals(1, calls.get());
        assertThrows(IllegalStateException.class, () ->
                CraftLimitsApi.registerRules(ResourceLocation.parse("test:late"), r -> {}));
        ActionLimitsRuntime.initialize(world.server());
        assertEquals(3, CraftLimitsApi.getUsage(world.server(), player, id).orElseThrow().used());
        assertEquals(1, calls.get());

        ActionLimitsRuntime.release(world.server());
        var next = open("next");
        ActionLimitsRuntime.initialize(next.server());
        assertEquals(2, calls.get());
        assertEquals(0, CraftLimitsApi.getUsage(next.server(), player, id).orElseThrow().used());
    }

    @Test
    void startupReusesAnEarlierContext() throws Exception {
        var server = open("early").server();
        var service = ActionLimitsRuntime.getCraftLimitService(server);
        ActionLimitsRuntime.initialize(server);
        assertSame(service, ActionLimitsRuntime.getCraftLimitService(server));
    }

    @Test
    void missingOverworldDoesNotCloseRegistration() {
        var server = mock(MinecraftServer.class);
        assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.initialize(server));
        CraftLimitsApi.registerRules(ResourceLocation.parse("test:ready"), registrar -> {});
    }

    @Test
    void startupRejectsDuplicateRulesBeforeAnyQuery() throws Exception {
        var server = open("conflict").server();
        var id = ResourceLocation.parse("test:duplicate");
        var rule = new CraftLimitRule(id, (recipe, output) -> true, CountUnit.CRAFTS, 1);
        CraftLimitsApi.registerRules(ResourceLocation.parse("test:first"), r -> r.register(rule));
        CraftLimitsApi.registerRules(ResourceLocation.parse("test:second"), r -> r.register(rule));
        var failure = assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.initialize(server));
        assertTrue(failure.getMessage().contains("test:second"));
        assertTrue(failure.getCause().getMessage().contains(id.toString()));
    }

    @Test
    void corruptUsageStopsStartupWithoutOverwritingTheFile() throws Exception {
        var world = open("corrupt");
        Path file = world.dataDirectory().resolve("actionlimits_craft.dat");
        byte[] original = {0, 1, 2};
        Files.write(file, original);
        var failure = assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.initialize(world.server()));
        assertTrue(failure.getMessage().contains(file.getFileName().toString()));
        world.storage().save();
        assertArrayEquals(original, Files.readAllBytes(file));
    }

    private TestWorld open(String name) throws Exception {
        TestWorld world = TestWorld.open(directory.resolve(name));
        servers.add(world.server());
        return world;
    }
}