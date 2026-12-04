package com.splitscreenlan.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.splitscreenlan.SplitscreenLanClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads and saves SplitscreenConfig from Fabric's standard config directory.
 */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private final Path configPath;
    private SplitscreenConfig config;

    public ConfigManager() {
        this.configPath = FabricLoader.getInstance()
                .getConfigDir()
                .resolve(SplitscreenLanClient.MOD_ID + ".json");
        this.config = new SplitscreenConfig();
    }

    public SplitscreenConfig load() {
        if (Files.exists(configPath)) {
            try (Reader reader = Files.newBufferedReader(configPath)) {
                SplitscreenConfig loaded = GSON.fromJson(reader, SplitscreenConfig.class);
                if (loaded != null) {
                    loaded.ensureDefaultProfiles();
                    this.config = loaded;
                    return this.config;
                }
            } catch (IOException | RuntimeException e) {
                SplitscreenLanClient.LOGGER.error("Failed to read config {}, using defaults.", configPath, e);
            }
        }
        this.config = new SplitscreenConfig();
        save();
        return this.config;
    }

    public void save() {
        try {
            Files.createDirectories(configPath.getParent());
            try (Writer writer = Files.newBufferedWriter(configPath)) {
                GSON.toJson(this.config, writer);
            }
        } catch (IOException e) {
            SplitscreenLanClient.LOGGER.error("Failed to save config to {}.", configPath, e);
        }
    }

    public SplitscreenConfig getConfig() {
        return config;
    }
}
