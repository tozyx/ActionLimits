package com.tozyx.actionlimits.internal.reload;

import com.google.gson.JsonParseException;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CraftRuleReloadListenerTest extends IsolatedProviders {
    private static final ResourceLocation ID = ResourceLocation.parse("pack:gear/once");
    private static final ResourceLocation RECIPE = ResourceLocation.parse("pack:elytra");
    private final List<MultiPackResourceManager> managers = new ArrayList<>();
    private final CraftRuleReloadListener listener = new CraftRuleReloadListener();
    private final AtomicInteger providers = new AtomicInteger();
    private MinecraftServer server;
    @TempDir Path root;

    @BeforeEach
    void open() throws Exception {
        server = TestWorld.open(root.resolve("world")).server();
        when(server.isSameThread()).thenReturn(true);
        CraftLimitsApi.registerRules(ResourceLocation.parse("demo:provider"), registrar -> {
            providers.incrementAndGet();
            registrar.register(new CraftLimitRule(ResourceLocation.parse("pack:fixed"),
                    new RecipeMatcher(Set.of(ResourceLocation.parse("demo:fixed"))), CountUnit.CRAFTS, 1));
        });
    }

    @AfterEach
    void close() {
        ActionLimitsRuntime.release(server);
        managers.forEach(MultiPackResourceManager::close);
    }

    private Path write(String pack, String file, String json) throws IOException {
        var path = root.resolve(pack + "/data/pack/crafting_limits/" + file + ".json");
        Files.createDirectories(path.getParent());
        return Files.writeString(path, json);
    }

    private String rule(int limit) {
        return "{\"recipes\":[\"pack:elytra\"],\"limit\":" + limit + "}";
    }

    private MultiPackResourceManager load(String... names) {
        List<PackResources> packs = new ArrayList<>();
        for (String name : names) {
            var info = new PackLocationInfo(name, Component.literal(name), PackSource.DEFAULT, Optional.empty());
            packs.add(new PathPackResources(info, root.resolve(name)));
        }
        var resources = new MultiPackResourceManager(PackType.SERVER_DATA, packs);
        managers.add(resources);
        SimpleReloadInstance.create(resources, List.of(listener), Runnable::run, Runnable::run,
                CompletableFuture.completedFuture(Unit.INSTANCE), false).done().join();
        return resources;
    }

    private void start(String... names) {
        var resources = load(names);
        when(server.getResourceManager()).thenReturn(resources);
        ActionLimitsRuntime.initialize(server);
    }

    private void reload(String... names) {
        var resources = load(names);
        CraftRuleReloadListener.install(server, resources, () -> when(server.getResourceManager()).thenReturn(resources));
    }

    @Test
    void bundledExampleLoadsItsActualRecipeAndLimitTogether() {
        var info = new PackLocationInfo("example", Component.literal("example"), PackSource.DEFAULT, Optional.empty());
        var pack = new PathPackResources(info, Path.of("../developer-docs/example-datapack"));
        var registries = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        var recipes = new RecipeManager(registries);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            SimpleReloadInstance.create(resources, List.of(recipes, listener), Runnable::run, Runnable::run,
                    CompletableFuture.completedFuture(Unit.INSTANCE), false).done().join();
            when(server.getResourceManager()).thenReturn(resources);
            ActionLimitsRuntime.initialize(server);
            var holder = recipes.byKey(ResourceLocation.parse("example:craft_elytra")).orElseThrow();
            var result = holder.value().getResultItem(registries);
            assertTrue(result.is(Items.ELYTRA));
            assertFalse(CraftLimitsApi.canAutomatedCraft(server, holder.id(), result));
            var player = UUID.randomUUID();
            assertTrue(CraftLimitsApi.canCraft(server, player, holder.id(), result));
            ActionLimitsRuntime.getCraftLimitService(server).recordSuccessfulCraft(player, holder.id(), result);
            assertFalse(CraftLimitsApi.canCraft(server, player, holder.id(), result));
        }
    }

    @Test
    void staleCommitCannotOverwriteNewerRules() throws Exception {
        start();
        write("a", "gear/once", rule(2));
        write("b", "gear/once", rule(5));
        var prepared = ActionLimitsRuntime.prepareDynamicRules(server, CraftRuleReloadListener.rulesFor(load("a")));
        reload("b");
        assertThrows(IllegalStateException.class, prepared::run);
        assertEquals(5, CraftLimitsApi.findRule(server, ID).orElseThrow().limit());
    }

    @Test
    void alternateResourceViewStillLoadsRules() throws Exception {
        write("pack", "gear/once", rule(9));
        var info = new PackLocationInfo("pack", Component.literal("pack"), PackSource.DEFAULT, Optional.empty());
        try (var view = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(new PathPackResources(info, root.resolve("pack"))))) {
            when(server.getResourceManager()).thenReturn(view);
            ActionLimitsRuntime.initialize(server);
            assertEquals(9, CraftLimitsApi.findRule(server, ID).orElseThrow().limit());
        }
    }

    @Test
    void packPriorityReloadDeletionAndRestorationKeepUsage() throws Exception {
        write("low", "gear/once", rule(3));
        var file = write("high", "gear/once", rule(1));
        start("low", "high");
        var player = UUID.randomUUID();
        var output = new ItemStack(Items.ELYTRA);
        assertEquals(1, CraftLimitsApi.findRule(server, ID).orElseThrow().limit());
        ActionLimitsRuntime.getCraftLimitService(server).recordSuccessfulCraft(player, RECIPE, output);
        assertFalse(CraftLimitsApi.canCraft(server, player, RECIPE, output));
        Files.delete(file);
        reload("low", "high");
        assertEquals(2, CraftLimitsApi.getUsage(server, player, ID).orElseThrow().remaining());
        assertTrue(CraftLimitsApi.canCraft(server, player, RECIPE, output));
        reload("high");
        assertTrue(CraftLimitsApi.findRule(server, ID).isEmpty());
        assertEquals(1, CraftLimitsApi.getRules(server).size());
        assertTrue(CraftLimitsApi.canAutomatedCraft(server, RECIPE, output));
        reload("low");
        assertEquals(1, CraftLimitsApi.getUsage(server, player, ID).orElseThrow().used());
        assertEquals(1, providers.get());
    }

    @Test
    void invalidJsonFailsPreparationWithoutReplacingTheActiveRules() throws Exception {
        write("ok", "gear/once", rule(1));
        start("ok");
        var before = ActionLimitsRuntime.getRuleManager(server);
        write("bad", "gear/once", "{");
        var failure = assertThrows(CompletionException.class, () -> reload("bad"));
        assertInstanceOf(JsonParseException.class, failure.getCause());
        assertSame(before, ActionLimitsRuntime.getRuleManager(server));
    }

    @Test
    void staticCollisionPreventsPackInstallation() throws Exception {
        start();
        write("bad", "fixed", rule(2));
        var next = load("bad");
        assertThrows(IllegalArgumentException.class, () ->
                CraftRuleReloadListener.install(server, next, () -> fail("Must validate before installing")));
        assertEquals(1, CraftLimitsApi.getRules(server).size());
    }

    @Test
    void startupConflictDoesNotPublishPartialContext() throws Exception {
        write("bad", "fixed", rule(2));
        assertThrows(IllegalArgumentException.class, () -> start("bad"));
        start();
        assertEquals(2, providers.get());
        assertEquals(1, CraftLimitsApi.getRules(server).size());
    }

    @Test
    void independentLoadsAndFailedInstallDoNotPublishStagedRules() throws Exception {
        write("a", "gear/once", rule(2));
        write("b", "gear/once", rule(7));
        start();
        var a = load("a");
        var b = load("b");
        assertTrue(CraftLimitsApi.findRule(server, ID).isEmpty());
        CraftRuleReloadListener.install(server, a, () -> {});
        assertThrows(IllegalStateException.class, () -> CraftRuleReloadListener.install(server, b,
                () -> { throw new IllegalStateException("failed pack install"); }));
        assertEquals(2, CraftLimitsApi.findRule(server, ID).orElseThrow().limit());
    }
}
