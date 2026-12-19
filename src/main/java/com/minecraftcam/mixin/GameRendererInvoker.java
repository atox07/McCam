package com.minecraftcam.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Rende richiamabile renderLevel a prescindere dalla sua visibilita'. */
@Mixin(GameRenderer.class)
public interface GameRendererInvoker {
    @Invoker("renderLevel")
    void minecraftcam$renderLevel(float partialTick, long finishTimeNano, PoseStack poseStack);
}
