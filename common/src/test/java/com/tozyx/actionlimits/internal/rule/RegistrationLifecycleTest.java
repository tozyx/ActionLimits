package com.tozyx.actionlimits.internal.rule;

import com.tozyx.actionlimits.api.craft.*;
import com.tozyx.actionlimits.api.craft.matcher.RecipeMatcher;
import com.tozyx.actionlimits.internal.runtime.ActionLimitsRuntime;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationLifecycleTest extends IsolatedProviders {
    private final ResourceLocation a = ResourceLocation.parse("test:a");
    private final ResourceLocation b = ResourceLocation.parse("test:b");
    private final AtomicReference<CraftRuleRegistrar> saved = new AtomicReference<>();

    private CraftLimitRule rule(ResourceLocation id) {
        return new CraftLimitRule(id, new RecipeMatcher(Set.of(id)), CountUnit.CRAFTS, 1);
    }

    @Test
    void duplicateProviderDoesNotReplaceOriginal() {
        CraftLimitsApi.registerRules(a, r -> r.register(rule(a)));
        assertThrows(IllegalArgumentException.class, () -> CraftLimitsApi.registerRules(a, r -> fail()));
        assertTrue(RuleRegistrationRegistry.global().createManager().findById(a).isPresent());
    }

    @Test
    void callbacksAreScopedAndManagersAreFrozen() {
        CraftLimitsApi.registerRules(a, r -> {
            saved.set(r);
            r.register(rule(a));
            CompletableFuture.runAsync(() ->
                    assertThrows(IllegalStateException.class, () -> r.register(rule(b)))).join();
        });
        CraftLimitsApi.registerRules(b, r -> {
            assertThrows(IllegalStateException.class, () -> saved.get().register(rule(b)));
            assertThrows(IllegalStateException.class, () -> CraftLimitsApi.registerRules(a, ignored -> {}));
            r.register(rule(b));
        });
        var manager = RuleRegistrationRegistry.global().createManager();
        assertEquals(2, manager.getRules().size());
        var extra = rule(ResourceLocation.parse("test:extra"));
        assertThrows(IllegalStateException.class, () -> manager.register(extra));
        assertTrue(manager.findById(extra.id()).isEmpty());
    }

    @Test
    void duplicateRuleReportsProviderAndCause() {
        CraftLimitsApi.registerRules(a, r -> r.register(rule(a)));
        CraftLimitsApi.registerRules(b, r -> r.register(rule(a)));
        var failure = assertThrows(IllegalStateException.class, RuleRegistrationRegistry.global()::createManager);
        assertTrue(failure.getMessage().contains(b.toString()));
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
    }

    @Test
    void failedCallbackCannotLeakPartialStateAndRetryStartsFresh(@TempDir Path directory) throws Exception {
        var server = TestWorld.open(directory).server();
        var calls = new AtomicInteger();
        CraftLimitsApi.registerRules(a, r -> {
            if (calls.incrementAndGet() == 1) {
                saved.set(r);
                r.register(rule(a));
                ActionLimitsRuntime.getRuleManager(server);
            }
            r.register(rule(b));
        });
        try {
            var failure = assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.getRuleManager(server));
            assertTrue(failure.getCause().getMessage().contains("Recursive"));
            assertThrows(IllegalStateException.class, () -> saved.get().register(rule(b)));
            assertThrows(IllegalStateException.class, () -> CraftLimitsApi.registerRules(b, r -> {}));
            var manager = ActionLimitsRuntime.getRuleManager(server);
            assertTrue(manager.findById(a).isEmpty());
            assertTrue(manager.findById(b).isPresent());
            assertEquals(2, calls.get());
        } finally {
            ActionLimitsRuntime.release(server);
        }
    }

    @Test
    void providersSurviveServerReleaseButRegistrationStaysClosed(@TempDir Path directory) throws Exception {
        var first = TestWorld.open(directory.resolve("first")).server();
        var second = TestWorld.open(directory.resolve("second")).server();
        var calls = new AtomicInteger();
        CraftLimitsApi.registerRules(a, r -> {
            calls.incrementAndGet();
            r.register(rule(a));
        });
        try {
            var manager = ActionLimitsRuntime.getRuleManager(first);
            assertSame(manager, ActionLimitsRuntime.getRuleManager(first));
            assertThrows(IllegalStateException.class, () -> manager.register(rule(b)));
            ActionLimitsRuntime.release(first);
            assertThrows(IllegalStateException.class, () -> CraftLimitsApi.registerRules(b, r -> {}));
            var other = ActionLimitsRuntime.getRuleManager(second);
            assertNotSame(manager, other);
            assertTrue(other.findById(a).isPresent());
            assertEquals(2, calls.get());
        } finally {
            ActionLimitsRuntime.release(first);
            ActionLimitsRuntime.release(second);
        }
    }
}
