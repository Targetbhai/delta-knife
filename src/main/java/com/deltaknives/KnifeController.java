package com.deltaknives;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Mirrors the pack's Lua state machine:
 * draw (random draw / draw_1), inspect, left click = melee_1 / melee_2 alternating, right click = melee_3.
 * Everything is visual only. Nothing is sent to the server.
 */
public final class KnifeController {
    public static final String[] KNIVES = {
            "polaris", "annihil", "null_annihil", "cobra_vanguard", "executor", "mercy",
            "quenching", "shadowkiller", "silencefd", "thieve_sea", "treasure_kn"
    };

    private final Map<String, KnifeSet> cache = new HashMap<>();
    private final Map<String, SoundEvent> soundCache = new HashMap<>();
    private final Random rng = new Random();

    private int index = -1;
    private KnifeSet set;
    private KnifeAnim current;
    private long startNs;
    private int soundIdx;
    private Map<String, float[]> blendFrom;
    private float blendDur;
    private int attackIdx;
    private boolean angel;
    private final List<SoundInstance> playing = new ArrayList<>();
    private boolean sprinting;
    private String moveName;
    private long moveNs;

    public boolean isActive() {
        return set != null;
    }

    public KnifeSet set() {
        return set;
    }

    /** K: equip the first knife, press again for the next one. */
    public void equipNext() {
        for (int tries = 0; tries < KNIVES.length; tries++) {
            index = (index + 1) % KNIVES.length;
            String id = KNIVES[index];
            try {
                KnifeSet s = cache.get(id);
                if (s == null) {
                    s = KnifeSet.load(id);
                    cache.put(id, s);
                }
                set = s;
                attackIdx = 0;
                angel = s.anims.containsKey("draw_angel") && rng.nextBoolean();
                current = null;
                blendFrom = null;
                moveName = null;
                play(pickDraw(), 0f);
                message(id);
                return;
            } catch (Exception e) {
                DeltaKnivesClient.LOGGER.error("Failed to load knife {}", id, e);
            }
        }
        set = null;
    }

    /** O: back to the normal hand. */
    public void unequip() {
        stopSounds();
        moveName = null;
        set = null;
        current = null;
        blendFrom = null;
        index = -1;
    }

    /** H */
    public void inspect() {
        if (set == null) return;
        String name = (set.anims.containsKey(anim("inspect_1")) && rng.nextBoolean()) ? "inspect_1" : "inspect";
        play(name, 0f);
    }

    /** left click */
    public void attackLeft() {
        if (set == null) return;
        String name = "melee_" + (attackIdx + 1);
        attackIdx = (attackIdx + 1) % 2;
        play(name, 0.2f);
    }

    /** right click */
    public void attackRight() {
        if (set == null) return;
        play("melee_3", 0.2f);
    }

    private String pickDraw() {
        return (set.anims.containsKey(anim("draw_1")) && rng.nextBoolean()) ? "draw_1" : "draw";
    }

    /** Resolve the annihil "_angel" variants. */
    private String anim(String base) {
        if (angel && set.anims.containsKey(base + "_angel")) return base + "_angel";
        return base;
    }

    private void play(String base, float blend) {
        String name = anim(base);
        KnifeAnim a = set.anims.get(name);
        if (a == null) return;
        Map<String, float[]> snap = blend > 0f ? computePose() : null;
        stopSounds();
        current = a;
        startNs = System.nanoTime();
        soundIdx = 0;
        blendFrom = snap;
        blendDur = blend;
        update();
    }

    private float elapsed() {
        return (System.nanoTime() - startNs) / 1.0e9f;
    }

    /** Fires animation sounds and ends finished animations. Call once per frame. */
    public void update() {
        updateMovement();
        if (current == null) return;
        float t = elapsed();
        while (soundIdx < current.sounds.size() && current.sounds.get(soundIdx).time <= t) {
            playSound(current.sounds.get(soundIdx).effect);
            soundIdx++;
        }
        if (t >= current.length) {
            current = null;
            blendFrom = null;
        }
    }

    public void setSprinting(boolean value) {
        sprinting = value;
    }

    /** run_start, then run on a loop while sprinting, then run_end. */
    private void updateMovement() {
        if (set == null) return;
        boolean moving = "run_start".equals(moveName) || "run".equals(moveName);
        KnifeAnim m = moveName == null ? null : set.anims.get(anim(moveName));
        boolean done = m != null && (System.nanoTime() - moveNs) / 1.0e9f >= m.length;
        if (sprinting && !moving) startMovement("run_start");
        else if (!sprinting && moving) startMovement("run_end");
        else if (done && "run_start".equals(moveName)) startMovement("run");
        else if (done && "run_end".equals(moveName)) moveName = null;
    }

    private void startMovement(String name) {
        moveName = set.anims.containsKey(anim(name)) ? name : null;
        moveNs = System.nanoTime();
    }

    public Map<String, float[]> computePose() {
        Map<String, float[]> pose = new HashMap<>();
        if (set == null) return pose;
        KnifeAnim idle = set.anims.get(anim("static_idle"));
        if (idle != null) idle.apply(0f, pose);
        if (current == null && moveName != null) {
            KnifeAnim m = set.anims.get(anim(moveName));
            float t = (System.nanoTime() - moveNs) / 1.0e9f;
            if ("run".equals(moveName) && m.length > 0f) t %= m.length;
            m.apply(Math.min(t, m.length), pose);
        }
        if (current != null) {
            float t = elapsed();
            if (t < current.length) {
                current.apply(t, pose);
                if (blendFrom != null && t < blendDur) {
                    float k = t / blendDur;
                    for (Map.Entry<String, float[]> e : pose.entrySet()) {
                        float[] from = blendFrom.getOrDefault(e.getKey(), KnifeAnim.identity());
                        float[] to = e.getValue();
                        for (int i = 0; i < 9; i++) to[i] = from[i] + (to[i] - from[i]) * k;
                    }
                }
            }
        }
        return pose;
    }

    /** Pose with no animation playing (the pack's static_idle). */
    public Map<String, float[]> restPose() {
        Map<String, float[]> pose = new HashMap<>();
        if (set != null) {
            KnifeAnim idle = set.anims.get(anim("static_idle"));
            if (idle != null) idle.apply(0f, pose);
        }
        return pose;
    }

    /** Bones that must not be drawn (hand placeholders and the inactive annihil form). */
    public boolean isHidden(String bone) {
        if (bone.equals("lefthand_pos") || bone.equals("righthand_pos")) return true;
        if (set != null && set.model.bones.containsKey("angel") && set.model.bones.containsKey("devil")) {
            return angel ? bone.equals("devil") : bone.equals("angel");
        }
        return false;
    }

    private void playSound(String effect) {
        int c = effect.indexOf(':');
        String path = c >= 0 ? effect.substring(c + 1) : effect;
        SoundEvent ev = soundCache.computeIfAbsent(path, p -> SoundEvent.createVariableRangeEvent(DeltaKnivesClient.id(p)));
        SoundInstance sound = SimpleSoundInstance.forUI(ev, 1.0f, 1.0f);
        playing.add(sound);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    public void stopSounds() {
        playing.forEach(Minecraft.getInstance().getSoundManager()::stop);
        playing.clear();
    }

    private void message(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.displayClientMessage(Component.literal("Knife: " + id), true);
    }
}
