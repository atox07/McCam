package com.minecraftcam.client;

import com.minecraftcam.MinecraftCam;
import com.minecraftcam.config.CamConfig;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.Map;

/**
 * Sostituisce la skin del giocatore locale con PNG di qualsiasi risoluzione (64x64, 128x128, 512x512...)
 * letti da .minecraft/config/minecraftcam/expressions/<id>.png  (come MorePlayerModels: NativeImage + DynamicTexture).
 * I PNG vanno nel formato skin moderno (rapporto 1:1, stesso layout UV della 64x64).
 */
public final class ExpressionManager {
    public enum Expression {
        NEUTRAL("neutral", "Neutrale"),
        HAPPY("happy", "Felice"),
        ANGRY("angry", "Arrabbiato"),
        SURPRISED("surprised", "Sorpreso"),
        SAD("sad", "Triste");

        public final String id, label;
        Expression(String id, String label) { this.id = id; this.label = label; }
    }

    private static final Map<Expression, ResourceLocation> TEXTURES = new EnumMap<>(Expression.class);
    private static Expression current = null; // null = skin originale

    public static Path dir() { return CamConfig.expressionsDir(); }

    /** Vecchie versioni usavano config/minecraftcam/expressions: copia i PNG nella nuova cartella. */
    private static void migrateOld() {
        Path old = CamConfig.dir().resolve("expressions");
        if (!Files.isDirectory(old)) return;
        for (Expression ex : Expression.values()) {
            Path o = old.resolve(ex.id + ".png"), n = dir().resolve(ex.id + ".png");
            try {
                if (Files.exists(o) && !Files.exists(n)) Files.copy(o, n);
            } catch (Exception ignored) {}
        }
    }

    /** Da chiamare sul render thread (FMLClientSetupEvent#enqueueWork). */
    public static void reload() {
        TextureManager tm = Minecraft.getInstance().getTextureManager();
        try {
            Files.createDirectories(dir());
            migrateOld();
        } catch (Exception e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Impossibile creare la cartella expressions", e);
            return;
        }
        for (Expression ex : Expression.values()) {
            Path f = dir().resolve(ex.id + ".png");
            if (!Files.exists(f)) copyDefault(ex, f);

            ResourceLocation old = TEXTURES.remove(ex);
            if (old != null) tm.release(old);

            try (InputStream in = Files.newInputStream(f)) {
                NativeImage img = NativeImage.read(in); // qualsiasi dimensione
                ResourceLocation rl = new ResourceLocation(MinecraftCam.MODID, "expression/" + ex.id);
                tm.register(rl, new DynamicTexture(img));
                TEXTURES.put(ex, rl);
                MinecraftCam.LOGGER.info("[MinecraftCam] Espressione '{}' caricata ({}x{})", ex.id, img.getWidth(), img.getHeight());
            } catch (Exception e) {
                MinecraftCam.LOGGER.error("[MinecraftCam] PNG non valido: " + f, e);
            }
        }
    }

    private static void copyDefault(Expression ex, Path dest) {
        String res = "/assets/" + MinecraftCam.MODID + "/textures/expressions/" + ex.id + ".png";
        try (InputStream in = ExpressionManager.class.getResourceAsStream(res)) {
            if (in != null) Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Copia texture di default fallita: " + res, e);
        }
    }

    /** Premere due volte la stessa espressione torna alla skin originale. */
    public static Expression toggle(Expression ex) {
        current = (current == ex) ? null : ex;
        return current;
    }

    public static Expression getCurrent() { return current; }

    public static ResourceLocation getActiveTexture() {
        return current == null ? null : TEXTURES.get(current);
    }

    private ExpressionManager() {}
}
