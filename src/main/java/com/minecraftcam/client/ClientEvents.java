package com.minecraftcam.client;

import com.minecraftcam.MinecraftCam;
import com.minecraftcam.client.ExpressionManager.Expression;
import com.minecraftcam.config.CamConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.joml.Matrix4f;

public final class ClientEvents {

    // ------------------------------------------------------------------ MOD bus
    @Mod.EventBusSubscriber(modid = MinecraftCam.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void onKeys(RegisterKeyMappingsEvent e) {
            e.register(Keys.TOGGLE);
            e.register(Keys.LOCK);
            e.register(Keys.GUI);
            for (var k : Keys.EXPR) e.register(k);
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent e) {
            e.enqueueWork(ExpressionManager::reload);
        }

        @SubscribeEvent
        public static void onOverlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("pip", ClientEvents::renderPip);
        }
    }

    // ------------------------------------------------------------------ FORGE bus
    @Mod.EventBusSubscriber(modid = MinecraftCam.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;

            while (Keys.TOGGLE.consumeClick()) {
                CameraController.setActive(!CameraController.isActive());
                CameraRenderer.resetFailure();
                bar(mc, CameraController.isActive() ? "Cam ON" : "Cam OFF");
            }
            while (Keys.LOCK.consumeClick()) {
                if (CameraController.isActive()) {
                    CameraController.toggleLock();
                    bar(mc, CameraController.isLocked() ? "Cam: modalita' TREPPIEDE (fissa)" : "Cam: modalita' DRONE (segue)");
                }
            }
            while (Keys.GUI.consumeClick()) {
                mc.setScreen(new CamSettingsScreen());
            }
            Expression[] all = Expression.values();
            for (int i = 0; i < Keys.EXPR.length; i++) {
                while (Keys.EXPR[i].consumeClick()) {
                    Expression now = ExpressionManager.toggle(all[i]);
                    bar(mc, now == null ? "Espressione: skin originale" : "Espressione: " + now.label);
                }
            }
        }

        /** Inizio frame: render della cam prima del render normale del mondo. */
        @SubscribeEvent
        public static void onRenderTick(TickEvent.RenderTickEvent e) {
            if (e.phase == TickEvent.Phase.START) CameraRenderer.onFrameStart(e.renderTickTime);
        }

        /**
         * Forza yaw/pitch della cam virtuale: viene applicato dopo Camera#setup, quindi vale a prescindere
         * dalla rotazione dell'entita' fantasma (che risultava ignorata: la cam guardava sempre a sud).
         */
        @SubscribeEvent
        public static void onCameraAngles(ViewportEvent.ComputeCameraAngles e) {
            if (!CameraRenderer.rendering) return;
            e.setYaw(CameraController.getYaw());
            e.setPitch(CameraController.getPitch());
            e.setRoll(0f);
        }

        @SubscribeEvent
        public static void onFov(ViewportEvent.ComputeFov e) {
            if (CameraRenderer.rendering) e.setFOV(CamConfig.get().fov);
        }

        /** Indicatore (wireframe) della cam nel mondo: visibile solo nella vista principale. */
        @SubscribeEvent
        public static void onLevelStage(RenderLevelStageEvent e) {
            if (CameraRenderer.rendering && CameraRenderer.scaled) {
                RenderSystem.viewport(0, 0, CameraRenderer.viewW, CameraRenderer.viewH);
            }
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            if (CameraRenderer.rendering || !CameraController.isActive() || !CamConfig.get().showIndicator) return;

            Minecraft mc = Minecraft.getInstance();
            PoseStack ps = e.getPoseStack();
            Vec3 cam = e.getCamera().getPosition();
            Vec3 p = CameraController.getPos();

            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            VertexConsumer vc = buf.getBuffer(RenderType.lines());
            ps.pushPose();
            ps.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
            ps.mulPose(Axis.YP.rotationDegrees(-CameraController.getYaw()));
            ps.mulPose(Axis.XP.rotationDegrees(CameraController.getPitch()));
            LevelRenderer.renderLineBox(ps, vc, -0.18, -0.12, -0.20, 0.18, 0.12, 0.20, 0f, 1f, 1f, 1f); // corpo
            LevelRenderer.renderLineBox(ps, vc, -0.07, -0.07, 0.20, 0.07, 0.07, 0.32, 1f, 0.2f, 0.2f, 1f); // obiettivo
            ps.popPose();
            buf.endBatch(RenderType.lines());
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
            CameraController.setActive(false);
            ExternalWindow.close();
        }

        @SubscribeEvent
        public static void onCommands(RegisterClientCommandsEvent e) {
            CamCommands.register(e.getDispatcher());
        }

        private static void bar(Minecraft mc, String msg) {
            if (!CamConfig.get().showMessages) return;
            mc.player.displayClientMessage(Component.literal("[MinecraftCam] " + msg), true);
        }
    }

    // ------------------------------------------------------------------ PiP overlay
    private static void renderPip(ForgeGui gui, GuiGraphics g, float partialTick, int sw, int sh) {
        CamConfig c = CamConfig.get();
        Minecraft mc = Minecraft.getInstance();
        if (!CameraController.isActive() || !c.showPip || mc.options.hideGui) return;
        var t = CameraRenderer.getTarget();
        if (t == null) return;

        int w = c.pipWidth, h = w * 9 / 16, m = c.pipMargin;
        int x = (c.pipCorner % 2 == 0) ? m : sw - w - m;
        int y = (c.pipCorner < 2) ? m : sh - h - m;

        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, CameraController.isLocked() ? 0xFFFFAA00 : 0xFF00D0FF);

        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, t.getColorTextureId());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
        Matrix4f mat = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.vertex(mat, x,     y + h, 0).uv(0, 0).endVertex(); // v invertita: i framebuffer GL sono capovolti
        b.vertex(mat, x + w, y + h, 0).uv(1, 0).endVertex();
        b.vertex(mat, x + w, y,     0).uv(1, 1).endVertex();
        b.vertex(mat, x,     y,     0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableBlend();
    }

    private ClientEvents() {}
}
