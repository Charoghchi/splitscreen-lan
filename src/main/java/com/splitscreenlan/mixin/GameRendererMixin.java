package com.splitscreenlan.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.splitscreenlan.client.render.SplitscreenCameraRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Zero-conflict @Inject hooks on GameRenderer (MC 26.3) to render 2-4 player viewports
 * inside the single Minecraft window on both Vulkan and OpenGL.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {

    @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void splitscreen$overrideMainRenderTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget offscreen = SplitscreenCameraRenderer.getActiveOffscreenTarget();
        if (offscreen != null) {
            cir.setReturnValue(offscreen);
        }
    }

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void splitscreen$beforeRenderLevel(CallbackInfo ci) {
        SplitscreenCameraRenderer.beginPrimaryViewport(Minecraft.getInstance());
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void splitscreen$afterRenderLevel(CallbackInfo ci) {
        SplitscreenCameraRenderer.renderExtraViewports((GameRenderer) (Object) this);
    }
}
