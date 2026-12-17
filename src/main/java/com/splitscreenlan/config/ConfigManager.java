package com.splitscreenlan.config;

import com.haku.hakulib.config.JsonConfigStore;
import com.splitscreenlan.SplitscreenLanClient;

/**
 * Loads and saves SplitscreenConfig via HakuLib's JsonConfigStore.
 */
public final class ConfigManager {
    private final JsonConfigStore<SplitscreenConfig> store;

    public ConfigManager() {
        this.store = new JsonConfigStore<>(
                SplitscreenLanClient.MOD_ID + ".json",
                SplitscreenConfig.class,
                SplitscreenConfig::new,
                SplitscreenConfig::ensureDefaultProfiles
        );
    }

    public SplitscreenConfig load() {
        return store.load();
    }

    public void save() {
        store.save();
    }

    public SplitscreenConfig getConfig() {
        return store.get();
    }
}
