package com.haku.hakulib.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.haku.hakulib.HakuLib;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Reusable JSON config store for any Fabric mod using HakuLib.
 */
public final class JsonConfigStore<T> {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path configPath;
    private final Class<T> configClass;
    private final Supplier<T> defaultFactory;
    private final Consumer<T> postLoadNormalizer;
    private T config;

    public JsonConfigStore(
            String fileName,
            Class<T> configClass,
            Supplier<T> defaultFactory,
            Consumer<T> postLoadNormalizer
    ) {
        this.configPath = FabricLoader.getInstance().getConfigDir().resolve(fileName);
        this.configClass = configClass;
        this.defaultFactory = defaultFactory;
        this.postLoadNormalizer = postLoadNormalizer;
        this.config = defaultFactory.get();
    }

    public T load() {
        if (Files.exists(configPath)) {
            try (Reader reader = Files.newBufferedReader(configPath)) {
                T loaded = GSON.fromJson(reader, configClass);
                if (loaded != null) {
                    if (postLoadNormalizer != null) {
                        postLoadNormalizer.accept(loaded);
                    }
                    this.config = loaded;
                    return this.config;
                }
            } catch (IOException | RuntimeException e) {
                HakuLib.LOGGER.error("Failed to read config {}, using defaults.", configPath, e);
            }
        }
        this.config = defaultFactory.get();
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
            HakuLib.LOGGER.error("Failed to save config to {}.", configPath, e);
        }
    }

    public T get() {
        return config;
    }
}
