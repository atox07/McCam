package com.minecraftcam.client;

import com.minecraftcam.MinecraftCam;
import com.minecraftcam.config.CamConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Finestra GLFW separata (contesto OpenGL condiviso) che mostra l'output della cam.
 * Catturabile in OBS con "Cattura finestra" (titolo: "MinecraftCam Output").
 * Si copia la texture condivisa con glBlitFramebuffer: nessuno shader/VAO necessario.
 */
public final class ExternalWindow {
    private static long handle = 0L;
    private static int readFbo = 0;

    public static boolean isOpen() { return handle != 0L; }

    public static void ensureOpen() {
        if (handle != 0L) return;
        try {
            long main = Minecraft.getInstance().getWindow().getWindow();
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
            long h = GLFW.glfwCreateWindow(1280, 720, "MinecraftCam Output", 0L, main);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_TRUE);
            GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_TRUE);
            if (h == 0L) throw new IllegalStateException("glfwCreateWindow ha restituito 0");

            long prev = GLFW.glfwGetCurrentContext();
            GLFW.glfwMakeContextCurrent(h);
            GLFW.glfwSwapInterval(0);
            GLFW.glfwMakeContextCurrent(prev);
            handle = h;
        } catch (Throwable t) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Impossibile aprire la finestra separata", t);
            CamConfig.get().separateWindow = false;
            CamConfig.save();
        }
    }

    public static void present(RenderTarget t) {
        if (handle == 0L || t == null) return;
        if (GLFW.glfwWindowShouldClose(handle)) {
            close();
            CamConfig.get().separateWindow = false;
            CamConfig.save();
            return;
        }
        GL11.glFlush(); // rende visibili al contesto condiviso le scritture fatte nel contesto principale
        long prev = GLFW.glfwGetCurrentContext();
        GLFW.glfwMakeContextCurrent(handle);
        try {
            if (readFbo == 0) readFbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                    GL11.GL_TEXTURE_2D, t.getColorTextureId(), 0);
            int[] w = new int[1], h = new int[1];
            GLFW.glfwGetFramebufferSize(handle, w, h);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
            // y invertita in destinazione: i framebuffer GL sono "capovolti"
            GL30.glBlitFramebuffer(0, 0, t.width, t.height, 0, h[0], w[0], 0,
                    GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GLFW.glfwSwapBuffers(handle);
        } catch (Throwable e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Errore presentando la finestra separata", e);
        } finally {
            GLFW.glfwMakeContextCurrent(prev);
        }
    }

    public static void close() {
        if (handle == 0L) return;
        long prev = GLFW.glfwGetCurrentContext();
        try {
            if (readFbo != 0) {
                GLFW.glfwMakeContextCurrent(handle);
                GL30.glDeleteFramebuffers(readFbo);
                readFbo = 0;
            }
        } catch (Throwable ignored) {
        } finally {
            GLFW.glfwMakeContextCurrent(prev);
        }
        GLFW.glfwDestroyWindow(handle);
        handle = 0L;
    }

    private ExternalWindow() {}
}
