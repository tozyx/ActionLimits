package com.tozyx.actionlimits.internal.reload;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import dev.latvian.mods.rhino.ContextFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

class KubeJsDynamicRuleTest extends IsolatedProviders {
    @TempDir Path root;

    private JsonObject execute(String script) throws Exception {
        var cx = new ContextFactory().enter();
        var scope = cx.initStandardObjects();
        var harness = Files.readString(Path.of("src/test/js/elytra-harness.js"));
        var quoted = new com.google.gson.JsonPrimitive(script).toString();
        var result = cx.evaluateString(scope, harness + "\nJSON.stringify(collectElytraData(" + quoted + "))",
                "elytra-harness.js", 1, null);
        return JsonParser.parseString(result.toString()).getAsJsonObject();
    }

    private void reload(MinecraftServer server, String script) throws Exception {
        var data = execute(script);
        var file = ResourceLocation.parse(data.get("path").getAsString());
        Path path = root.resolve("pack/data").resolve(file.getNamespace()).resolve(file.getPath());
        Files.createDirectories(path.getParent());
        Files.writeString(path, data.getAsJsonObject("rule").toString());
        var info = new PackLocationInfo("generated", Component.literal("generated"), PackSource.DEFAULT, Optional.empty());
        try (var packs = new MultiPackResourceManager(PackType.SERVER_DATA,
                List.of(new PathPackResources(info, root.resolve("pack"))))) {
            SimpleReloadInstance.create(packs, List.of(new CraftRuleReloadListener()), Runnable::run,
                    Runnable::run, CompletableFuture.completedFuture(Unit.INSTANCE), false).done().join();
            CraftRuleReloadListener.install(server, packs, () -> {});
        }
    }

    @Test
    void generatedRulesReloadWithoutResettingUsage() throws Exception {
        var server = TestWorld.open(root.resolve("world")).server();
        when(server.isSameThread()).thenReturn(true);
        var script = Files.readString(Path.of("../developer-docs/kubejs/server_scripts/elytra.js"));
        var recipe = ResourceLocation.parse("example:craft_elytra");
        var rule = ResourceLocation.parse("example:elytra_once");
        var player = UUID.randomUUID();
        var stack = new ItemStack(Items.ELYTRA);
        try {
            ActionLimitsRuntime.initialize(server);
            reload(server, script);
            assertFalse(CraftLimitsApi.canAutomatedCraft(server, recipe, stack));
            assertTrue(CraftLimitsApi.canCraft(server, player, recipe, stack));
            ActionLimitsRuntime.getCraftLimitService(server).recordSuccessfulCraft(player, recipe, stack);
            assertFalse(CraftLimitsApi.canCraft(server, player, recipe, stack));
            reload(server, script.replace("limit: 1", "limit: 3"));
            assertEquals(2, CraftLimitsApi.getUsage(server, player, rule).orElseThrow().remaining());
            assertTrue(CraftLimitsApi.canCraft(server, player, recipe, stack));
            assertThrows(CompletionException.class, () -> reload(server, script.replace("limit: 1", "limit: -1")));
            assertEquals(3, CraftLimitsApi.findRule(server, rule).orElseThrow().limit());
        } finally {
            ActionLimitsRuntime.release(server);
        }
    }
}
