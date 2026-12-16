package com.deltaknives;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;

/**
 * Draws the Bedrock model with its own matrix stack (JOML) inside a custom geometry callback.
 * Conventions follow Blockbench: x is mirrored and X/Y rotations are inverted compared to the JSON values.
 *
 * Placement: the centre of the knife's resting pose is put at a fixed spot in front of the camera
 * (lower right), so every knife sits in the same place and the animations move it around that spot.
 */
public final class KnifeRenderer {
    private KnifeRenderer() {
    }

    /** The knife only replaces a sword or an empty main hand, so other items stay visible. */
    public static boolean shouldReplace(ItemStack stack) {
        return DeltaKnivesClient.CONTROLLER.isActive() && (stack.isEmpty() || stack.is(ItemTags.SWORDS));
    }

    public static void render(PoseStack poseStack, SubmitNodeCollector collector, int light) {
        KnifeController ctl = DeltaKnivesClient.CONTROLLER;
        KnifeSet set = ctl.set();
        ctl.update();
        if (set.center == null) set.center = computeCenter(ctl, set); // only used when useIdleView is false
        Map<String, float[]> pose = ctl.computePose();
        DeltaKnivesConfig cfg = DeltaKnivesConfig.get();
        RenderType type = RenderTypes.entityCutoutNoCull(set.texture);

        collector.submitCustomGeometry(poseStack, type, (entry, vc) -> {
            Matrix4f m = baseMatrix(entry.pose(), cfg, set);
            for (KnifeModel.Bone root : set.model.roots) {
                renderBone(ctl, root, pose, m, vc, light);
            }
        });

        // Arms: drawn at the pack's lefthand_pos / righthand_pos bones, so they follow every animation.
        if (cfg.showHands && Minecraft.getInstance().player != null) {
            Identifier skin = Minecraft.getInstance().player.getSkin().body().texturePath();
            RenderType skinType = RenderTypes.entityCutoutNoCull(skin);
            collector.submitCustomGeometry(poseStack, skinType, (entry, vc) -> {
                Matrix4f m = baseMatrix(entry.pose(), cfg, set);
                for (KnifeModel.Bone root : set.model.roots) {
                    renderHands(ctl, root, pose, m, vc, light);
                }
            });
        }
    }

    private static Matrix4f baseMatrix(Matrix4f p, DeltaKnivesConfig cfg, KnifeSet set) {
        Matrix4f m = new Matrix4f(p);
        m.translate(cfg.x, cfg.y, cfg.z);
        m.rotateZ(rad(cfg.rotZ)).rotateY(rad(cfg.rotY)).rotateX(rad(cfg.rotX));
        if (cfg.useIdleView && set.model.bones.containsKey("idle_view")) {
            // Same as the pack (TACZ): the model's idle_view bone is the player's eye.
            // Inverting its transform puts that bone at the camera, looking down -z, 16 model units = 1 block.
            m.scale(cfg.scale / 16f);
            m.mul(idleViewInverse(set));
        } else {
            float[] c = set.center;
            m.translate(cfg.anchorX, cfg.anchorY, cfg.anchorZ);
            m.scale(cfg.scale / 16f);
            m.translate(-c[0], -c[1], -c[2]);
        }
        return m;
    }

    /** Inverse of the idle_view bone's frame (its parent chain included, no animation applied). */
    private static Matrix4f idleViewInverse(KnifeSet set) {
        java.util.ArrayDeque<KnifeModel.Bone> chain = new java.util.ArrayDeque<>();
        for (KnifeModel.Bone b = set.model.bones.get("idle_view"); b != null; b = b.parent) chain.push(b);
        Matrix4f m = new Matrix4f();
        KnifeModel.Bone last = null;
        for (KnifeModel.Bone b : chain) {
            m = boneMatrix(m, b, null);
            last = b;
        }
        // frame of the locator: sits at the bone's pivot
        m.translate(-last.px, last.py, last.pz);
        return m.invert();
    }

    private static final KnifeModel ARM_MODEL = new KnifeModel();

    private static void renderHands(KnifeController ctl, KnifeModel.Bone b, Map<String, float[]> pose,
                                    Matrix4f parent, VertexConsumer vc, int light) {
        boolean left = b.name.equals("lefthand_pos");
        boolean hand = left || b.name.equals("righthand_pos");
        if (!hand && ctl.isHidden(b.name)) return;
        Matrix4f m = boneMatrix(parent, b, pose.get(b.name));
        if (hand) {
            // standard 64x64 skin layout: right arm at (40,16), left arm at (32,48)
            float u = left ? 32 : 40, v = left ? 48 : 16;
            for (KnifeModel.Cube c : b.cubes) {
                float d = c.sz, w = c.sx, h = c.sy;
                KnifeModel.Cube arm = new KnifeModel.Cube();
                arm.ox = c.ox; arm.oy = c.oy; arm.oz = c.oz;
                arm.sx = c.sx; arm.sy = c.sy; arm.sz = c.sz;
                arm.hasRot = c.hasRot;
                arm.px = c.px; arm.py = c.py; arm.pz = c.pz; arm.rx = c.rx; arm.ry = c.ry; arm.rz = c.rz;
                arm.uv[KnifeModel.U] = new float[]{u + d, v, w, d};
                arm.uv[KnifeModel.D] = new float[]{u + d + w, v, w, -d};
                arm.uv[KnifeModel.E] = new float[]{u, v + d, d, h};
                arm.uv[KnifeModel.N] = new float[]{u + d, v + d, w, h};
                arm.uv[KnifeModel.W] = new float[]{u + d + w, v + d, d, h};
                arm.uv[KnifeModel.S] = new float[]{u + d + d + w, v + d, w, h};
                drawCube(ARM_MODEL, arm, cubeMatrix(m, arm), vc, light);
            }
        }
        for (KnifeModel.Bone ch : b.children) renderHands(ctl, ch, pose, m, vc, light);
    }

    // ---------------------------------------------------------------- transforms

    private static Matrix4f boneMatrix(Matrix4f parent, KnifeModel.Bone b, float[] p) {
        Matrix4f m = new Matrix4f(parent);
        float ax = 0, ay = 0, az = 0, arx = 0, ary = 0, arz = 0, sx = 1, sy = 1, sz = 1;
        if (p != null) {
            ax = -p[0]; ay = p[1]; az = p[2];
            arx = p[3]; ary = p[4]; arz = p[5];
            sx = p[6]; sy = p[7]; sz = p[8];
        }
        float px = -b.px, py = b.py, pz = b.pz;
        m.translate(px + ax, py + ay, pz + az);
        m.rotateZ(rad(b.rz + arz)).rotateY(rad(-(b.ry + ary))).rotateX(rad(-(b.rx + arx)));
        m.scale(sx, sy, sz);
        m.translate(-px, -py, -pz);
        return m;
    }

    private static Matrix4f cubeMatrix(Matrix4f bone, KnifeModel.Cube c) {
        if (!c.hasRot) return bone;
        Matrix4f m = new Matrix4f(bone);
        float px = -c.px, py = c.py, pz = c.pz;
        m.translate(px, py, pz).rotateZ(rad(c.rz)).rotateY(rad(-c.ry)).rotateX(rad(-c.rx)).translate(-px, -py, -pz);
        return m;
    }

    private static float rad(float deg) {
        return (float) Math.toRadians(deg);
    }

    // ---------------------------------------------------------------- centre of the resting pose

    private static float[] computeCenter(KnifeController ctl, KnifeSet set) {
        float[] mn = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] mx = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        Map<String, float[]> rest = ctl.restPose();
        for (KnifeModel.Bone root : set.model.roots) {
            bounds(ctl, root, rest, new Matrix4f(), mn, mx);
        }
        if (mn[0] > mx[0]) return new float[]{0, 0, 0};
        return new float[]{(mn[0] + mx[0]) / 2f, (mn[1] + mx[1]) / 2f, (mn[2] + mx[2]) / 2f};
    }

    private static void bounds(KnifeController ctl, KnifeModel.Bone b, Map<String, float[]> pose, Matrix4f parent,
                               float[] mn, float[] mx) {
        if (ctl.isHidden(b.name)) return;
        Matrix4f m = boneMatrix(parent, b, pose.get(b.name));
        Vector3f v = new Vector3f();
        for (KnifeModel.Cube c : b.cubes) {
            Matrix4f cm = cubeMatrix(m, c);
            float x0 = -(c.ox + c.sx), x1 = -c.ox, y0 = c.oy, y1 = c.oy + c.sy, z0 = c.oz, z1 = c.oz + c.sz;
            for (int i = 0; i < 8; i++) {
                cm.transformPosition((i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1, v);
                mn[0] = Math.min(mn[0], v.x); mx[0] = Math.max(mx[0], v.x);
                mn[1] = Math.min(mn[1], v.y); mx[1] = Math.max(mx[1], v.y);
                mn[2] = Math.min(mn[2], v.z); mx[2] = Math.max(mx[2], v.z);
            }
        }
        for (KnifeModel.Bone ch : b.children) bounds(ctl, ch, pose, m, mn, mx);
    }

    // ---------------------------------------------------------------- drawing

    private static void renderBone(KnifeController ctl, KnifeModel.Bone b, Map<String, float[]> pose,
                                   Matrix4f parent, VertexConsumer vc, int light) {
        if (ctl.isHidden(b.name)) return;
        Matrix4f m = boneMatrix(parent, b, pose.get(b.name));
        for (KnifeModel.Cube c : b.cubes) drawCube(ctl.set().model, c, cubeMatrix(m, c), vc, light);
        for (KnifeModel.Bone ch : b.children) renderBone(ctl, ch, pose, m, vc, light);
    }

    private static void drawCube(KnifeModel model, KnifeModel.Cube c, Matrix4f m, VertexConsumer vc, int light) {
        float inf = c.inflate;
        float x0 = -(c.ox + c.sx) - inf, x1 = -c.ox + inf;
        float y0 = c.oy - inf, y1 = c.oy + c.sy + inf;
        float z0 = c.oz - inf, z1 = c.oz + c.sz + inf;

        // corners are top-left, top-right, bottom-right, bottom-left as seen from outside
        face(model, c.uv[KnifeModel.N], m, vc, light, 0, 0, -1, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0);
        face(model, c.uv[KnifeModel.S], m, vc, light, 0, 0, 1, x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1);
        face(model, c.uv[KnifeModel.E], m, vc, light, 1, 0, 0, x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1);
        face(model, c.uv[KnifeModel.W], m, vc, light, -1, 0, 0, x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0);
        face(model, c.uv[KnifeModel.U], m, vc, light, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        face(model, c.uv[KnifeModel.D], m, vc, light, 0, -1, 0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
    }

    private static void face(KnifeModel model, float[] uv, Matrix4f m, VertexConsumer vc, int light,
                             float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        if (uv == null) return;
        float u0 = uv[0] / model.texW, v0 = uv[1] / model.texH;
        float u1 = (uv[0] + uv[2]) / model.texW, v1 = (uv[1] + uv[3]) / model.texH;
        Vector3f n = m.transformDirection(nx, ny, nz, new Vector3f()).normalize();
        // top-left, bottom-left, bottom-right, top-right
        vertex(vc, m, light, n, ax, ay, az, u0, v0);
        vertex(vc, m, light, n, dx, dy, dz, u0, v1);
        vertex(vc, m, light, n, cx, cy, cz, u1, v1);
        vertex(vc, m, light, n, bx, by, bz, u1, v0);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, int light, Vector3f n, float x, float y, float z, float u, float v) {
        vc.addVertex(m, x, y, z)
                .setColor(0xFFFFFFFF)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light)
                .setNormal(n.x, n.y, n.z);
    }
}
