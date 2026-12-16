package com.deltaknives;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Tuning values in config/deltaknives.json. Reloaded automatically when the file changes.
 */
public final class DeltaKnivesConfig {
    /** extra offset in blocks, camera space (x right, y up, z back) */
    public float x = 0f, y = 0f, z = 0f;
    /** extra rotation in degrees */
    public float rotX = 0f, rotY = 0f, rotZ = 0f;
    /** overall size multiplier */
    public float scale = 1f;
    /** where the knife's resting centre sits, in blocks, camera space (x right, y up, -z forward) */
    public float anchorX = 0.39f, anchorY = -0.19f, anchorZ = -0.9f;
    /** true: place the knife and hands exactly like the pack (model's idle_view bone = camera). x/y/z/rot/scale are then small extra offsets. */
    public boolean useIdleView = true;
    /** draw the player's arms holding the knife (follows the animations) */
    public boolean showHands = true;

    private static DeltaKnivesConfig instance = new DeltaKnivesConfig();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static DeltaKnivesConfig get() {
        return instance;
    }

    private static long loadedAt;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("deltaknives.json");
    }

    public static void reloadIfChanged() {
        try {
            if (Files.getLastModifiedTime(path()).toMillis() != loadedAt) reload();
        } catch (IOException ignored) {
            // no file yet
        }
    }

    public static void reload() {
        Path p = path();
        try {
            if (Files.exists(p)) {
                DeltaKnivesConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), DeltaKnivesConfig.class);
                if (c != null) instance = c;
            } else {
                Files.writeString(p, GSON.toJson(instance), StandardCharsets.UTF_8);
            }
            loadedAt = Files.getLastModifiedTime(p).toMillis();
        } catch (IOException | RuntimeException e) {
            DeltaKnivesClient.LOGGER.warn("Could not read {}: {}", p, e.toString());
        }
    }
}
