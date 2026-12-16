package com.deltaknives;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

/** One knife: model, animations and texture. */
public final class KnifeSet {
    public final String id;
    public final KnifeModel model;
    public final Map<String, KnifeAnim> anims;
    public final Identifier texture;
    /** centre of the resting pose in model units, computed on first draw */
    public float[] center;

    private KnifeSet(String id, KnifeModel model, Map<String, KnifeAnim> anims, Identifier texture) {
        this.id = id;
        this.model = model;
        this.anims = anims;
        this.texture = texture;
    }

    public static KnifeSet load(String id) throws IOException {
        KnifeModel model = KnifeModel.parse(readJson(DeltaKnivesClient.id("geo_models/melee/" + id + "_geo.json")));
        Map<String, KnifeAnim> anims = KnifeAnim.parseAll(readJson(DeltaKnivesClient.id("animations/melee/" + id + ".animation.json")));
        Identifier tex = DeltaKnivesClient.id("textures/melee/" + id + "_uv.png");
        return new KnifeSet(id, model, anims, tex);
    }

    private static JsonObject readJson(Identifier path) throws IOException {
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(path);
        if (res.isEmpty()) throw new IOException("Missing resource " + path);
        try (InputStream in = res.get().open(); Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }
}
