package com.tozyx.actionlimits.internal.runtime;

import com.tozyx.actionlimits.ActionLimits;
import com.tozyx.actionlimits.api.craft.CountUnit;
import com.tozyx.actionlimits.api.craft.CraftLimitRule;
import com.tozyx.actionlimits.api.craft.CraftLimitsApi;
import com.tozyx.actionlimits.internal.data.PlayerCraftUsage;
import com.tozyx.actionlimits.support.IsolatedProviders;
import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ActionLimitsLoggingTest extends IsolatedProviders {
    private final ResourceLocation id = ResourceLocation.parse("demo:one");
    private final List<LogEvent> events = new ArrayList<>();
    private final AbstractAppender capture = new AbstractAppender("capture", null, null, false, Property.EMPTY_ARRAY) {
        @Override
        public void append(LogEvent event) {
            events.add(event.toImmutable());
        }
    };
    private Logger logger;
    private Level original;
    private TestWorld world;

    @BeforeEach
    void setup(@TempDir Path directory) throws IOException {
        world = TestWorld.open(directory);
        logger = (Logger) LogManager.getLogger(ActionLimits.MOD_ID);
        original = logger.getLevel();
        capture.start();
        logger.addAppender(capture);
        logger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void cleanup() {
        if (logger != null) {
            logger.removeAppender(capture);
            logger.setLevel(original);
            capture.stop();
        }
        if (world != null) ActionLimitsRuntime.release(world.server());
    }

    private List<String> messages(Level level) {
        return events.stream().filter(e -> e.getLevel() == level)
                .map(e -> e.getMessage().getFormattedMessage()).toList();
    }

    @Test
    void summariesAreOncePerContextAndCraftingIsSilent() {
        ActionLimits.init();
        CraftLimitsApi.registerRules(id, r -> r.register(new CraftLimitRule(id, (recipe, stack) -> true, CountUnit.CRAFTS, 2)));
        CraftLimitsApi.registerRules(ResourceLocation.parse("demo:empty"), r -> {});
        ActionLimitsRuntime.initialize(world.server());
        ActionLimitsRuntime.initialize(world.server());
        assertEquals(List.of("Initializing Action Limits",
                "Initialized crafting limits (providers=2, rules=1)"), messages(Level.INFO));
        var debug = messages(Level.DEBUG);
        assertTrue(debug.contains("Registered crafting rule provider: demo:one"));
        assertTrue(debug.contains("Registered crafting rule demo:one with unit CRAFTS and limit 2"));
        assertTrue(debug.contains("Applied crafting provider demo:one (rules=1)"));
        assertTrue(debug.contains("Applied crafting provider demo:empty (rules=0)"));
        assertTrue(debug.contains("Created new crafting usage data"));
        events.clear();
        var stack = new ItemStack(Items.STICK);
        var player = UUID.randomUUID();
        var service = ActionLimitsRuntime.getCraftLimitService(world.server());
        assertTrue(service.canCraft(player, id, stack));
        service.recordSuccessfulCraft(player, id, stack);
        assertTrue(events.isEmpty());
        ActionLimitsRuntime.release(world.server());
        ActionLimitsRuntime.release(world.server());
        assertEquals(List.of("Released server context"), messages(Level.DEBUG));
    }

    @Test
    void migrationIsAnnouncedOnlyOnce() {
        var legacy = new PlayerCraftUsage();
        legacy.addUsedAmount(UUID.randomUUID(), id, 1);
        legacy.save(world.dataDirectory().resolve("craftlimits_usage.dat").toFile(), net.minecraft.core.RegistryAccess.EMPTY);
        ActionLimitsRuntime.initialize(world.server());
        PlayerCraftUsage.get(world.server());
        assertTrue(messages(Level.DEBUG).contains("Loaded crafting usage data (players=1)"));
        assertEquals(1, messages(Level.INFO).stream().filter(m -> m.contains("craftlimits_usage.dat")
                && m.contains("actionlimits_craft.dat")).count());
    }

    @Test
    void providerFailureIsRethrownWithOneSummary() {
        var cause = new IllegalArgumentException("broken rule");
        CraftLimitsApi.registerRules(id, r -> { throw cause; });
        var failure = assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.initialize(world.server()));
        assertSame(cause, failure.getCause());
        assertFailure("demo:one");
    }

    @Test
    void storageFailureIdentifiesFile() throws IOException {
        Files.write(world.dataDirectory().resolve("actionlimits_craft.dat"), new byte[]{0, 1});
        assertThrows(IllegalStateException.class, () -> ActionLimitsRuntime.initialize(world.server()));
        assertFailure("actionlimits_craft.dat");
    }

    private void assertFailure(String detail) {
        assertTrue(messages(Level.INFO).isEmpty());
        var errors = messages(Level.ERROR);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().contains(detail));
        assertTrue(events.stream().allMatch(e -> e.getThrown() == null));
    }
}
