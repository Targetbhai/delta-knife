package com.deltaknives;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bedrock animation (format 1.8.0) loaded from the pack's *.animation.json files.
 * Pure data, no Minecraft classes.
 */
public final class KnifeAnim {
    public static final class Channel {
        public float[] times;
        public float[][] values;

        float[] sample(float t) {
            int n = times.length;
            if (n == 1 || t <= times[0]) return values[0];
            if (t >= times[n - 1]) return values[n - 1];
            int i = 1;
            while (i < n && times[i] < t) i++;
            float t0 = times[i - 1], t1 = times[i];
            float k = t1 > t0 ? (t - t0) / (t1 - t0) : 0f;
            float[] a = values[i - 1], b = values[i];
            return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
        }
    }

    public static final class BoneAnim {
        public Channel pos, rot, scale;
    }

    public static final class Sound {
        public final float time;
        public final String effect;

        Sound(float time, String effect) {
            this.time = time;
            this.effect = effect;
        }
    }

    public String name;
    /** seconds; 0 for static poses */
    public float length;
    public final Map<String, BoneAnim> bones = new HashMap<>();
    public final List<Sound> sounds = new ArrayList<>();

    public static Map<String, KnifeAnim> parseAll(JsonObject root) {
        Map<String, KnifeAnim> out = new HashMap<>();
        JsonObject anims = root.getAsJsonObject("animations");
        for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
            JsonObject ao = e.getValue().getAsJsonObject();
            KnifeAnim a = new KnifeAnim();
            a.name = e.getKey();
            a.length = ao.has("animation_length") ? ao.get("animation_length").getAsFloat() : 0f;
            if (ao.has("bones")) {
                for (Map.Entry<String, JsonElement> be : ao.getAsJsonObject("bones").entrySet()) {
                    JsonObject bo = be.getValue().getAsJsonObject();
                    BoneAnim ba = new BoneAnim();
                    ba.pos = channel(bo.get("position"));
                    ba.rot = channel(bo.get("rotation"));
                    ba.scale = channel(bo.get("scale"));
                    a.bones.put(be.getKey(), ba);
                }
            }
            if (ao.has("sound_effects")) {
                for (Map.Entry<String, JsonElement> se : ao.getAsJsonObject("sound_effects").entrySet()) {
                    JsonElement v = se.getValue();
                    if (v.isJsonObject() && v.getAsJsonObject().has("effect")) {
                        a.sounds.add(new Sound(Float.parseFloat(se.getKey()), v.getAsJsonObject().get("effect").getAsString()));
                    }
                }
                a.sounds.sort((x, y) -> Float.compare(x.time, y.time));
            }
            out.put(a.name, a);
        }
        return out;
    }

    private static Channel channel(JsonElement el) {
        if (el == null || el.isJsonNull()) return null;
        Channel c = new Channel();
        if (el.isJsonArray()) {
            c.times = new float[]{0f};
            c.values = new float[][]{vec3(el)};
            return c;
        }
        if (el.isJsonPrimitive()) {
            float v = num(el);
            c.times = new float[]{0f};
            c.values = new float[][]{{v, v, v}};
            return c;
        }
        JsonObject o = el.getAsJsonObject();
        // single keyframe object like {"vector": [...]} / {"post": [...]}
        if (o.has("vector") || o.has("post")) {
            c.times = new float[]{0f};
            c.values = new float[][]{keyValue(o)};
            return c;
        }
        List<Map.Entry<Float, float[]>> list = new ArrayList<>();
        for (Map.Entry<String, JsonElement> ke : o.entrySet()) {
            float t;
            try {
                t = Float.parseFloat(ke.getKey());
            } catch (NumberFormatException ex) {
                continue;
            }
            JsonElement v = ke.getValue();
            float[] val = v.isJsonObject() ? keyValue(v.getAsJsonObject()) : vec3(v);
            list.add(Map.entry(t, val));
        }
        if (list.isEmpty()) return null;
        list.sort((a, b) -> Float.compare(a.getKey(), b.getKey()));
        c.times = new float[list.size()];
        c.values = new float[list.size()][];
        for (int i = 0; i < list.size(); i++) {
            c.times[i] = list.get(i).getKey();
            c.values[i] = list.get(i).getValue();
        }
        return c;
    }

    private static float[] keyValue(JsonObject o) {
        if (o.has("post")) return vec3(o.get("post"));
        if (o.has("vector")) return vec3(o.get("vector"));
        return new float[3];
    }

    private static float[] vec3(JsonElement el) {
        float[] r = new float[3];
        if (el.isJsonArray()) {
            JsonArray a = el.getAsJsonArray();
            for (int i = 0; i < 3 && i < a.size(); i++) r[i] = num(a.get(i));
        } else if (el.isJsonPrimitive()) {
            Arrays.fill(r, num(el));
        }
        return r;
    }

    private static float num(JsonElement e) {
        try {
            return e.getAsFloat();
        } catch (Exception ex) {
            try {
                return Float.parseFloat(e.getAsString().trim());
            } catch (Exception ex2) {
                return 0f; // molang expression, unsupported
            }
        }
    }

    /**
     * Writes this animation's channels at time t into the pose map.
     * Pose layout per bone: pos(0..2), rot(3..5), scale(6..8). Existing entries are overridden per channel.
     */
    public void apply(float t, Map<String, float[]> pose) {
        for (Map.Entry<String, BoneAnim> e : bones.entrySet()) {
            float[] p = pose.computeIfAbsent(e.getKey(), k -> identity());
            BoneAnim ba = e.getValue();
            if (ba.pos != null) System.arraycopy(ba.pos.sample(t), 0, p, 0, 3);
            if (ba.rot != null) System.arraycopy(ba.rot.sample(t), 0, p, 3, 3);
            if (ba.scale != null) System.arraycopy(ba.scale.sample(t), 0, p, 6, 3);
        }
    }

    public static float[] identity() {
        return new float[]{0, 0, 0, 0, 0, 0, 1, 1, 1};
    }
}
