package com.minecraftcam.mixin;

import com.minecraftcam.client.ExpressionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * PlayerRenderer#getTextureLocation chiama getSkinTextureLocation, quindi questo unico punto copre
 * terza persona, cam virtuale, inventario, ecc. Solo per il giocatore locale (100% client-side).
 */
@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerMixin {
    @Inject(method = "getSkinTextureLocation", at = @At("HEAD"), cancellable = true)
    private void minecraftcam$expressionSkin(CallbackInfoReturnable<ResourceLocation> cir) {
        if ((Object) this == Minecraft.getInstance().player) {
            ResourceLocation tex = ExpressionManager.getActiveTexture();
            if (tex != null) cir.setReturnValue(tex);
        }
    }
}
