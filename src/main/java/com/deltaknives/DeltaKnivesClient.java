package com.deltaknives;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DeltaKnivesClient implements ClientModInitializer {
    public static final String MOD_ID = "deltaknives";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final KnifeController CONTROLLER = new KnifeController();

    private static KeyMapping next, inspect, clear, mode;
    private boolean wasAttack, wasUse;

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    /** Fabric renamed its key binding helper around 1.21.9, so try both names. */
    private static KeyMapping register(KeyMapping key) {
        String[][] candidates = {
                {"net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper", "registerKeyMapping"},
                {"net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper", "registerKeyBinding"}
        };
        for (String[] c : candidates) {
            try {
                Class.forName(c[0]).getMethod(c[1], KeyMapping.class).invoke(null, key);
                return key;
            } catch (ReflectiveOperationException ignored) {
                // try next
            }
        }
        throw new IllegalStateException("No Fabric key binding helper found");
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(id("main"));
        next = register(new KeyMapping("key.deltaknives.next", InputConstants.Type.KEYSYM, InputConstants.KEY_K, category));
        inspect = register(new KeyMapping("key.deltaknives.inspect", InputConstants.Type.KEYSYM, InputConstants.KEY_H, category));
        clear = register(new KeyMapping("key.deltaknives.clear", InputConstants.Type.KEYSYM, InputConstants.KEY_O, category));

        mode = register(new KeyMapping("key.deltaknives.mode", InputConstants.Type.KEYSYM, InputConstants.KEY_J, category));

        DeltaKnivesConfig.reload();
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        if (mc.player == null) {
            CONTROLLER.unequip();
            wasAttack = wasUse = false;
            return;
        }
        while (next.consumeClick()) CONTROLLER.equipNext();
        while (inspect.consumeClick()) CONTROLLER.inspect();
        while (clear.consumeClick()) CONTROLLER.unequip();
        while (mode.consumeClick()) {
            KnifeRenderer.mode = (KnifeRenderer.mode + 1) % KnifeRenderer.MODE_NAMES.length;
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Placement mode " + KnifeRenderer.MODE_NAMES[KnifeRenderer.mode]), false);
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(KnifeRenderer.debug), false);
        }

        boolean free = mc.screen == null;
        boolean attack = free && mc.options.keyAttack.isDown();
        boolean use = free && mc.options.keyUse.isDown();
        if (attack && !wasAttack) CONTROLLER.attackLeft();
        if (use && !wasUse) CONTROLLER.attackRight();
        wasAttack = attack;
        wasUse = use;
    }
}
