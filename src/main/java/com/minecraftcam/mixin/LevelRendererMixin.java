package com.minecraftcam.mixin;

import com.minecraftcam.client.CameraController;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.minecraftcam.client.CameraRenderer;

/**
 * Vanilla (1.18+) ricalcola la lista dei chunk nel frustum (renderChunksInFrustum) solo ogni tanto,
 * quando la camera si muove oltre una soglia. Con DUE camere nello stesso frame la lista resta quella
 * dell'altra camera: terreno mancante, flicker, personaggio "sospeso".
 * Qui la ricalcoliamo ad ogni passaggio (cam virtuale e vista principale) col frustum corretto.
 * Il grafo di visibilita' (async) non dipende dalla direzione di sguardo, quindi resta condiviso.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    protected abstract void applyFrustum(Frustum frustum);

    @Inject(method = "setupRender", at = @At("TAIL"))
    private void minecraftcam$applyOwnFrustum(Camera camera, Frustum frustum, boolean captured,
                                              boolean spectator, CallbackInfo ci) {
        if (captured || !CameraController.isActive() || Minecraft.getInstance().level == null) return;
        try {
            this.applyFrustum(new Frustum(frustum).offsetToFullyIncludeCameraCube(8));
        } catch (RuntimeException ignored) {
            // storage non ancora pronto (cambio dimensione/ricarica): vanilla ci pensa
        }
    }

    /**
     * Prima di disegnare le entita' vanilla fa entityTarget.clear(): questo riporta il viewport a
     * dimensione finestra e, con il render ridotto, ingrandirebbe entita'/acqua/particelle (sfalsate
     * rispetto al terreno). Durante il passaggio ridotto disattiviamo quel ramo (niente contorno luminoso).
     */
    @Inject(method = "shouldShowEntityOutlines", at = @At("HEAD"), cancellable = true)
    private void minecraftcam$noOutlinesInLowRes(CallbackInfoReturnable<Boolean> cir) {
        if (CameraRenderer.rendering && CameraRenderer.scaled) cir.setReturnValue(false);
    }
}
