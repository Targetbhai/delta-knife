package com.deltaknives.mixin;

import com.deltaknives.KnifeRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public class ItemInHandRendererMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void deltaknives$renderKnife(float partialTick, PoseStack poseStack, SubmitNodeCollector collector,
                                         LocalPlayer player, int light, CallbackInfo ci) {
        if (KnifeRenderer.render(poseStack, collector, light)) {
            ci.cancel();
        }
    }
}
