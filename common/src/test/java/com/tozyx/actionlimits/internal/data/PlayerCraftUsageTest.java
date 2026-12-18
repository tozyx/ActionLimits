package com.tozyx.actionlimits.internal.data;

import com.tozyx.actionlimits.support.TestWorld;
import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.saveddata.SavedData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PlayerCraftUsageTest {
    private static final UUID PLAYER = UUID.fromString("00000001-0001-0001-0001-000000000001");
    private static final ResourceLocation RULE = ResourceLocation.parse("actionlimits:test");
    private static final String CURRENT = "actionlimits_craft";
    private static final String LEGACY = "craftlimits_usage";

    @TempDir
    Path worldDirectory;

    @BeforeAll
    static void initializeMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void nbtRoundTripPreservesIndependentPlayersAndRules() throws Exception {
        UUID otherPlayer = UUID.randomUUID();
        ResourceLocation otherRule = ResourceLocation.parse("actionlimits:other");
        PlayerCraftUsage original = new PlayerCraftUsage();
        original.addUsedAmount(PLAYER, RULE, 3);
        original.addUsedAmount(PLAYER, otherRule, Integer.MAX_VALUE);
        original.addUsedAmount(otherPlayer, RULE, 7);

        PlayerCraftUsage restored = deserialize(original.save(new CompoundTag(), RegistryAccess.EMPTY));

        assertEquals(3, restored.getUsedAmount(PLAYER, RULE));
        assertEquals(Integer.MAX_VALUE, restored.getUsedAmount(PLAYER, otherRule));
        assertEquals(7, restored.getUsedAmount(otherPlayer, RULE));
        assertEquals(0, restored.getUsedAmount(otherPlayer, otherRule));
        assertFalse(restored.isDirty());
        restored.addUsedAmount(PLAYER, RULE, 1);
        assertEquals(3, original.getUsedAmount(PLAYER, RULE));
    }

    @Test
    void acceptsEmptyPlayersAndZeroUsage() throws Exception {
        CompoundTag empty = new CompoundTag();
        empty.put("players", new CompoundTag());
        assertEquals(0, deserialize(empty).getUsedAmount(PLAYER, RULE));
        assertEquals(0, deserialize(payload(0)).getUsedAmount(PLAYER, RULE));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPayloads")
    void rejectsMalformedRecords(String description, CompoundTag payload) {
        assertThrows(RuntimeException.class, () -> deserialize(payload));
    }

    static Stream<Arguments> invalidPayloads() {
        CompoundTag wrongPlayers = new CompoundTag();
        wrongPlayers.putString("players", "invalid");
        CompoundTag badUuid = payload(1);
        badUuid.getCompound("players").put("not-a-uuid", new CompoundTag());
        CompoundTag badPlayer = payload(1);
        badPlayer.getCompound("players").putInt(PLAYER.toString(), 1);
        CompoundTag badRule = payload(1);
        rules(badRule).putInt("INVALID RULE", 1);
        CompoundTag stringCount = payload(1);
        rules(stringCount).putString(RULE.toString(), "2");
        CompoundTag longCount = payload(1);
        rules(longCount).putLong(RULE.toString(), 2L);
        CompoundTag duplicatePlayer = payload(1);
        duplicatePlayer.getCompound("players").put("1-1-1-1-1", new CompoundTag());
        return Stream.of(
                Arguments.of("missing players", new CompoundTag()),
                Arguments.of("wrong players type", wrongPlayers),
                Arguments.of("invalid UUID", badUuid),
                Arguments.of("wrong player compound type", badPlayer),
                Arguments.of("invalid rule ID", badRule),
                Arguments.of("string usage", stringCount),
                Arguments.of("long usage instead of int", longCount),
                Arguments.of("negative usage", payload(-1)),
                Arguments.of("duplicate normalized UUID", duplicatePlayer)
        );
    }

    @Test
    void newWorldReusesCachedUsage() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        PlayerCraftUsage usage = PlayerCraftUsage.get(world.server());

        assertSame(usage, PlayerCraftUsage.get(world.server()));
        assertEquals(0, usage.getUsedAmount(PLAYER, RULE));
        usage.addUsedAmount(PLAYER, RULE, 2);
        assertEquals(2, PlayerCraftUsage.get(world.server()).getUsedAmount(PLAYER, RULE));
    }

    @Test
    void savesAndReloadsThroughRealMinecraftStorage() throws Exception {
        TestWorld firstSession = TestWorld.open(worldDirectory);
        PlayerCraftUsage usage = PlayerCraftUsage.get(firstSession.server());
        usage.addUsedAmount(PLAYER, RULE, 3);
        firstSession.storage().save();
        assertTrue(Files.isRegularFile(firstSession.dataDirectory().resolve(CURRENT + ".dat")));

        // A fresh storage instance is essential: a cache hit would hide disk-loading errors.
        TestWorld secondSession = TestWorld.open(worldDirectory);
        PlayerCraftUsage restored = PlayerCraftUsage.get(secondSession.server());

        assertEquals(3, restored.getUsedAmount(PLAYER, RULE));
        assertFalse(restored.isDirty());
    }

    @Test
    void currentFileTakesPriorityOverLegacyFile() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        write(world, CURRENT, payload(8));
        write(world, LEGACY, payload(2));

        assertEquals(8, PlayerCraftUsage.get(world.server()).getUsedAmount(PLAYER, RULE));
    }

    @Test
    void migrationCopiesUsageAndWritesNewFileWithoutChangingLegacy() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        Path legacyFile = write(world, LEGACY, payload(4));
        byte[] originalBytes = Files.readAllBytes(legacyFile);

        PlayerCraftUsage migrated = PlayerCraftUsage.get(world.server());
        PlayerCraftUsage legacy = world.storage().get(factory(), LEGACY);

        assertNotNull(legacy);
        assertNotSame(legacy, migrated);
        assertTrue(migrated.isDirty());
        assertEquals(4, migrated.getUsedAmount(PLAYER, RULE));
        migrated.addUsedAmount(PLAYER, RULE, 1);
        assertEquals(4, legacy.getUsedAmount(PLAYER, RULE));
        world.storage().save();
        assertArrayEquals(originalBytes, Files.readAllBytes(legacyFile));
        assertEquals(5, PlayerCraftUsage.get(TestWorld.open(worldDirectory).server())
                .getUsedAmount(PLAYER, RULE));
    }

    @Test
    void corruptCurrentFileDoesNotFallBackOrGetOverwritten() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        Path currentFile = world.dataDirectory().resolve(CURRENT + ".dat");
        byte[] corrupt = {0, 1, 2, 3};
        Files.write(currentFile, corrupt);
        Path legacyFile = write(world, LEGACY, payload(9));
        byte[] legacyBytes = Files.readAllBytes(legacyFile);

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> PlayerCraftUsage.get(world.server()));
        assertTrue(failure.getMessage().contains(CURRENT + ".dat"));
        assertThrows(IllegalStateException.class, () -> PlayerCraftUsage.get(world.server()));
        world.storage().save();

        assertArrayEquals(corrupt, Files.readAllBytes(currentFile));
        assertArrayEquals(legacyBytes, Files.readAllBytes(legacyFile));
    }

    @Test
    void corruptLegacyFileDoesNotCreateBlankCurrentData() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        Path legacyFile = world.dataDirectory().resolve(LEGACY + ".dat");
        byte[] corrupt = {0, 1, 2, 3};
        Files.write(legacyFile, corrupt);

        assertThrows(IllegalStateException.class, () -> PlayerCraftUsage.get(world.server()));
        assertThrows(IllegalStateException.class, () -> PlayerCraftUsage.get(world.server()));
        world.storage().save();

        assertFalse(Files.exists(world.dataDirectory().resolve(CURRENT + ".dat")));
        assertArrayEquals(corrupt, Files.readAllBytes(legacyFile));
    }

    @Test
    void malformedNbtIsPreservedInsteadOfReplacedWithEmptyUsage() throws Exception {
        TestWorld world = TestWorld.open(worldDirectory);
        Path currentFile = write(world, CURRENT, payload(-1));
        byte[] originalBytes = Files.readAllBytes(currentFile);

        assertThrows(IllegalStateException.class, () -> PlayerCraftUsage.get(world.server()));
        world.storage().save();

        assertArrayEquals(originalBytes, Files.readAllBytes(currentFile));
    }

    private static CompoundTag payload(int amount) {
        CompoundTag ruleTag = new CompoundTag();
        ruleTag.putInt(RULE.toString(), amount);
        CompoundTag playersTag = new CompoundTag();
        playersTag.put(PLAYER.toString(), ruleTag);
        CompoundTag payload = new CompoundTag();
        payload.put("players", playersTag);
        return payload;
    }

    private static CompoundTag rules(CompoundTag payload) {
        return payload.getCompound("players").getCompound(PLAYER.toString());
    }

    private static Path write(TestWorld world, String name, CompoundTag payload) throws Exception {
        CompoundTag root = new CompoundTag();
        root.put("data", payload);
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        Path file = world.dataDirectory().resolve(name + ".dat");
        NbtIo.writeCompressed(root, file);
        return file;
    }

    @SuppressWarnings("unchecked")
    private static SavedData.Factory<PlayerCraftUsage> factory() throws ReflectiveOperationException {
        Field field = PlayerCraftUsage.class.getDeclaredField("FACTORY");
        field.setAccessible(true);
        return (SavedData.Factory<PlayerCraftUsage>) field.get(null);
    }

    private static PlayerCraftUsage deserialize(CompoundTag payload) throws ReflectiveOperationException {
        return factory().deserializer().apply(payload, RegistryAccess.EMPTY);
    }
}