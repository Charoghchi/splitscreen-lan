package com.splitscreenlan.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Minimal accessor to temporarily swap Minecraft's mainRenderTarget inside a try/finally scope
 * for offscreen split-screen viewport rendering (works on both Vulkan and OpenGL, zero mod conflicts).
 */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Accessor("mainRenderTarget")
    @Mutable
    void splitscreen$setMainRenderTarget(RenderTarget target);
}
