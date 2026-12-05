package com.splitscreenlan.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.splitscreenlan.client.render.SplitscreenCameraRenderer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Temporarily redirects Minecraft#getMainRenderTarget() to the active player's offscreen TextureTarget
 * during split-screen extra viewport passes (works on both Vulkan and OpenGL, zero field mutation).
 */
@Mixin(Minecraft.class)
public abstract class MinecraftRenderTargetMixin {

    @Inject(method = "getMainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void splitscreen$overrideMainRenderTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget offscreen = SplitscreenCameraRenderer.getActiveOffscreenTarget();
        if (offscreen != null) {
            cir.setReturnValue(offscreen);
        }
    }
}
