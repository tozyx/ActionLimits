package com.tozyx.actionlimits.support;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Supplies real temporary SavedData storage behind a mocked server. */
public record TestWorld(MinecraftServer server, DimensionDataStorage storage, Path dataDirectory) {
    public static TestWorld open(Path worldDirectory) throws IOException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Path dataDirectory = Files.createDirectories(worldDirectory.resolve("data"));
        DimensionDataStorage storage = new DimensionDataStorage(
                dataDirectory.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
        MinecraftServer server = mock(MinecraftServer.class);
        ServerLevel level = mock(ServerLevel.class);
        when(server.overworld()).thenReturn(level);
        when(server.getWorldPath(LevelResource.ROOT)).thenReturn(worldDirectory);
        when(level.getDataStorage()).thenReturn(storage);
        return new TestWorld(server, storage, dataDirectory);
    }
}