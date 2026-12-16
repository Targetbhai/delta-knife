package com.deltaknives;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Tuning values in config/deltaknives.json. Reloaded every time you press the "next knife" key,
 * so you can edit the file while the game is running and just press K again.
 */
public final class DeltaKnivesConfig {
    /** extra offset in blocks, camera space (x right, y up, z back) */
    public float x = 0f, y = 0f, z = 0f;
    /** extra rotation in degrees */
    public float rotX = 0f, rotY = 0f, rotZ = 0f;
    /** overall size multiplier */
    public float scale = 1f;
    /** keeps the knife fixed on screen when you turn. If the knife gets worse, set this to false. */
    public boolean lockToCamera = true;

    private static DeltaKnivesConfig instance = new DeltaKnivesConfig();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static DeltaKnivesConfig get() {
        return instance;
    }

    public static void reload() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("deltaknives.json");
        try {
            if (Files.exists(p)) {
                DeltaKnivesConfig c = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), DeltaKnivesConfig.class);
                if (c != null) instance = c;
            } else {
                Files.writeString(p, GSON.toJson(instance), StandardCharsets.UTF_8);
            }
        } catch (IOException | RuntimeException e) {
            DeltaKnivesClient.LOGGER.warn("Could not read {}: {}", p, e.toString());
        }
    }
}
