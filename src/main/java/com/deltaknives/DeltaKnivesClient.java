package com.deltaknives;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class DeltaKnivesClient implements ClientModInitializer {
    public static final String MOD_ID = "deltaknives";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final KnifeController CONTROLLER = new KnifeController();

    private static KeyMapping next, inspect, clear;
    private boolean wasAttack, wasUse;
    private int ticks;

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
        if (++ticks % 20 == 0) DeltaKnivesConfig.reloadIfChanged();

        boolean showing = KnifeRenderer.shouldReplace(mc.player.getMainHandItem());
        if (!showing) CONTROLLER.stopSounds();
        CONTROLLER.setSprinting(showing && mc.player.isSprinting());

        boolean free = mc.screen == null;
        boolean attack = free && mc.options.keyAttack.isDown();
        boolean use = free && mc.options.keyUse.isDown();
        if (showing && attack && !wasAttack) CONTROLLER.attackLeft();
        if (showing && use && !wasUse && !isUsingSomething(mc)) CONTROLLER.attackRight();
        wasAttack = attack;
        wasUse = use;
    }

    /** True when a right click is meant for a block or the offhand item rather than the knife. */
    private static boolean isUsingSomething(Minecraft mc) {
        ItemStack off = mc.player.getOffhandItem();
        boolean block = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        return block || off.getItem() instanceof BlockItem || off.getUseAnimation() != ItemUseAnimation.NONE;
    }
}
