package com.splitscreenlan.mixin;

import com.splitscreenlan.client.render.SplitscreenCameraRenderer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Zero-conflict @Inject hooks on GameRenderer#renderLevel to render 2-4 player viewports
 * inside the single Minecraft window while always restoring full framebuffer state for other mods.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void splitscreen$beforeRenderLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        SplitscreenCameraRenderer.beginPrimaryViewport(Minecraft.getInstance());
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void splitscreen$afterRenderLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        SplitscreenCameraRenderer.renderExtraViewports((GameRenderer) (Object) this, deltaTracker);
    }
}
