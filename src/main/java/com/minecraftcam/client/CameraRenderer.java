package com.minecraftcam.client;

import com.minecraftcam.MinecraftCam;
import com.minecraftcam.config.CamConfig;
import com.minecraftcam.mixin.GameRendererInvoker;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Secondo passaggio di rendering del mondo dal punto di vista della cam virtuale.
 *
 * Nota prestazioni: frustum culling e occlusion culling di Minecraft sono gia' calcolati rispetto
 * alla camera attiva, quindi la cam disegna solo cio' che inquadra. I risparmi aggiuntivi sono:
 *  - risoluzione adattiva: si renderizza in una porzione ridotta del framebuffer, grande quanto serve
 *    all'uscita (es. 720p), invece che a tutta la finestra;
 *  - frequenza limitata (maxFps) e nessun render se ne' PiP ne' finestra sono attivi.
 */
public final class CameraRenderer {
    /** true solo durante il passaggio della cam (usato per FOV e per nascondere l'indicatore). */
    public static volatile boolean rendering = false;
    /** true se il passaggio corrente usa un viewport ridotto (vedi LevelRendererMixin / ClientEvents). */
    public static volatile boolean scaled = false;
    public static volatile int viewW = 0, viewH = 0;

    private static TextureTarget target;
    private static ArmorStand dummy;
    private static Level dummyLevel;
    private static long lastRender = 0;
    private static boolean failed = false;

    public static RenderTarget getTarget() { return target; }

    public static void onFrameStart(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        CamConfig cfg = CamConfig.get();

        if (!CameraController.isActive() || mc.level == null || mc.player == null) {
            ExternalWindow.close();
            return;
        }
        CameraController.update(partialTick);
        if (!cfg.showPip && !cfg.separateWindow) return;

        long now = System.nanoTime();
        if (cfg.maxFps > 0) {
            long interval = 1_000_000_000L / cfg.maxFps;
            if (now - lastRender < interval) return;
            // cadenza regolare (evita il "judder" da frame alternati lunghi/corti)
            lastRender = (now - lastRender > 2 * interval) ? now : lastRender + interval;
        } else {
            lastRender = now;
        }

        ensureTarget(cfg);
        if (!renderPass(mc, cfg, partialTick)) return;

        if (cfg.separateWindow) {
            ExternalWindow.ensureOpen();
            ExternalWindow.present(target);
        } else {
            ExternalWindow.close();
        }
    }

    private static void ensureTarget(CamConfig cfg) {
        int h = cfg.captureHeight;
        int w = Math.round(h * 16f / 9f);
        if (target == null) {
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setClearColor(0f, 0f, 0f, 1f);
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
        }
    }

    /**
     * Fattore di scala (0.25..1) del viewport. Solo se "Render ridotto" e' attivo e senza Fabulous
     * (le catene di post-processing usano target a dimensione finestra).
     */
    private static double computeScale(CamConfig cfg, int mw, int mh) {
        if (!cfg.lowResPass || Minecraft.useShaderTransparency()) return 1.0;
        int cropH = (mw * 9 > mh * 16) ? mh : mw * 9 / 16;
        double s = (double) cfg.captureHeight / cropH;
        return s >= 0.95 ? 1.0 : Math.max(0.25, s);
    }

    private static boolean renderPass(Minecraft mc, CamConfig cfg, float pt) {
        Entity oldCam = mc.getCameraEntity();
        boolean oldHide = mc.options.hideGui;
        RenderTarget main = mc.getMainRenderTarget();
        rendering = true;
        try {
            if (dummy == null || dummyLevel != mc.level) {
                dummyLevel = mc.level;
                dummy = new ArmorStand(EntityType.ARMOR_STAND, mc.level);
            }
            double eyeH = mc.player.getEyeHeight(); // Camera#setup somma l'altezza occhi del player
            var p = CameraController.getPos();
            float yaw = CameraController.getYaw(), pitch = CameraController.getPitch();
            double fy = p.y - eyeH;
            dummy.setPos(p.x, fy, p.z);
            dummy.setYRot(yaw);
            dummy.setXRot(pitch);
            dummy.xo = dummy.xOld = p.x;
            dummy.yo = dummy.yOld = fy;
            dummy.zo = dummy.zOld = p.z;
            dummy.yRotO = yaw;
            dummy.xRotO = pitch;

            double scale = computeScale(cfg, main.width, main.height);
            int vw = Math.max(32, (int) Math.round(main.width * scale));
            int vh = Math.max(18, (int) Math.round(main.height * scale));

            mc.setCameraEntity(dummy);
            mc.options.hideGui = true;          // niente nametag/outline
            mc.gameRenderer.setRenderHand(false);
            main.bindWrite(true);
            scaled = scale < 1.0;
            viewW = vw;
            viewH = vh;
            if (scaled) RenderSystem.viewport(0, 0, vw, vh); // stesso aspect ratio della finestra

            ((GameRendererInvoker) mc.gameRenderer).minecraftcam$renderLevel(pt, Util.getNanos(), new PoseStack());

            blit(main, vw, vh);
            return true;
        } catch (Throwable t) {
            if (!failed) {
                failed = true;
                MinecraftCam.LOGGER.error("[MinecraftCam] Errore nel render della cam virtuale", t);
            }
            return false;
        } finally {
            rendering = false;
            scaled = false;
            mc.options.hideGui = oldHide;
            mc.gameRenderer.setRenderHand(true);
            mc.setCameraEntity(oldCam);
            main.bindWrite(true); // ripristina anche il viewport pieno
        }
    }

    /** Copia la porzione centrale 16:9 della regione renderizzata (vw x vh, origine in basso a sinistra). */
    private static void blit(RenderTarget main, int vw, int vh) {
        int sw, sh;
        if (vw * 9 > vh * 16) { sh = vh; sw = vh * 16 / 9; }
        else { sw = vw; sh = vw * 9 / 16; }
        int sx = (vw - sw) / 2, sy = (vh - sh) / 2;

        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
        GL30.glBlitFramebuffer(sx, sy, sx + sw, sy + sh,
                0, 0, target.width, target.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        // Rende opaco il frame: l'alpha del mondo e' 0 su cielo/orizzonte e <1 su acqua/vetro,
        // e nel PiP/finestra farebbe trasparire il bordo (fascia ciano).
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.frameBufferId);
        RenderSystem.colorMask(false, false, false, true);
        RenderSystem.clearColor(0f, 0f, 0f, 1f);
        RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
        RenderSystem.colorMask(true, true, true, true);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
    }

    public static void resetFailure() { failed = false; }

    private CameraRenderer() {}
}
