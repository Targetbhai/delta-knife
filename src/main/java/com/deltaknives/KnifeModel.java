package com.deltaknives;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bedrock geometry (format 1.12.0) loaded from the pack's *_geo.json files.
 * Pure data, no Minecraft classes, so it can be unit tested.
 */
public final class KnifeModel {
    // face indices: north, east, south, west, up, down
    public static final int N = 0, E = 1, S = 2, W = 3, U = 4, D = 5;
    private static final String[] FACE_NAMES = {"north", "east", "south", "west", "up", "down"};

    public static final class Cube {
        public float ox, oy, oz, sx, sy, sz, inflate;
        public boolean hasRot;
        public float px, py, pz, rx, ry, rz;
        /** per face: {u, v, w, h} or null */
        public final float[][] uv = new float[6][];
    }

    public static final class Bone {
        public String name;
        public String parentName;
        public Bone parent;
        public float px, py, pz, rx, ry, rz;
        public final List<Cube> cubes = new ArrayList<>();
        public final List<Bone> children = new ArrayList<>();
    }

    public int texW = 64, texH = 64;
    public final List<Bone> roots = new ArrayList<>();
    public final Map<String, Bone> bones = new HashMap<>();

    public static KnifeModel parse(JsonObject root) {
        KnifeModel m = new KnifeModel();
        JsonObject geo = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        JsonObject desc = geo.getAsJsonObject("description");
        if (desc.has("texture_width")) m.texW = desc.get("texture_width").getAsInt();
        if (desc.has("texture_height")) m.texH = desc.get("texture_height").getAsInt();

        for (JsonElement be : geo.getAsJsonArray("bones")) {
            JsonObject bo = be.getAsJsonObject();
            Bone b = new Bone();
            b.name = bo.get("name").getAsString();
            b.parentName = bo.has("parent") ? bo.get("parent").getAsString() : null;
            float[] pv = vec(bo, "pivot");
            b.px = pv[0]; b.py = pv[1]; b.pz = pv[2];
            float[] rt = vec(bo, "rotation");
            b.rx = rt[0]; b.ry = rt[1]; b.rz = rt[2];
            if (bo.has("cubes")) {
                for (JsonElement ce : bo.getAsJsonArray("cubes")) {
                    b.cubes.add(parseCube(ce.getAsJsonObject(), b));
                }
            }
            m.bones.put(b.name, b);
        }
        for (Bone b : m.bones.values()) {
            if (b.parentName != null && m.bones.containsKey(b.parentName)) {
                b.parent = m.bones.get(b.parentName);
                b.parent.children.add(b);
            }
        }
        // keep file order for roots
        for (JsonElement be : geo.getAsJsonArray("bones")) {
            Bone b = m.bones.get(be.getAsJsonObject().get("name").getAsString());
            if (b.parent == null) m.roots.add(b);
        }
        return m;
    }

    private static Cube parseCube(JsonObject co, Bone bone) {
        Cube c = new Cube();
        float[] o = vec(co, "origin");
        float[] s = vec(co, "size");
        c.ox = o[0]; c.oy = o[1]; c.oz = o[2];
        c.sx = s[0]; c.sy = s[1]; c.sz = s[2];
        c.inflate = co.has("inflate") ? co.get("inflate").getAsFloat() : 0f;
        if (co.has("rotation")) {
            float[] r = vec(co, "rotation");
            c.hasRot = true;
            c.rx = r[0]; c.ry = r[1]; c.rz = r[2];
            float[] p = co.has("pivot") ? vec(co, "pivot") : new float[]{bone.px, bone.py, bone.pz};
            c.px = p[0]; c.py = p[1]; c.pz = p[2];
        }
        JsonElement uv = co.get("uv");
        if (uv != null && uv.isJsonObject()) {
            JsonObject uo = uv.getAsJsonObject();
            for (int i = 0; i < 6; i++) {
                if (!uo.has(FACE_NAMES[i])) continue;
                JsonObject f = uo.getAsJsonObject(FACE_NAMES[i]);
                JsonArray a = f.getAsJsonArray("uv");
                JsonArray z = f.has("uv_size") ? f.getAsJsonArray("uv_size") : null;
                float w = z != null ? z.get(0).getAsFloat() : 0f;
                float h = z != null ? z.get(1).getAsFloat() : 0f;
                c.uv[i] = new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), w, h};
            }
        } else if (uv != null && uv.isJsonArray()) {
            JsonArray a = uv.getAsJsonArray();
            float u = a.get(0).getAsFloat(), v = a.get(1).getAsFloat();
            float w = c.sx, h = c.sy, d = c.sz;
            c.uv[U] = new float[]{u + d, v, w, d};
            c.uv[D] = new float[]{u + d + w, v, w, -d};
            c.uv[E] = new float[]{u, v + d, d, h};
            c.uv[N] = new float[]{u + d, v + d, w, h};
            c.uv[W] = new float[]{u + d + w, v + d, d, h};
            c.uv[S] = new float[]{u + d + d + w, v + d, w, h};
        }
        return c;
    }

    static float[] vec(JsonObject o, String key) {
        float[] r = new float[3];
        if (o.has(key) && o.get(key).isJsonArray()) {
            JsonArray a = o.getAsJsonArray(key);
            for (int i = 0; i < 3 && i < a.size(); i++) r[i] = a.get(i).getAsFloat();
        }
        return r;
    }
}
