package com.minecraftcam.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.minecraftcam.MinecraftCam;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** Config JSON: .minecraft/config/minecraftcam/config.json (modificabile anche live con /minecraftcam ...). */
public class CamConfig {
    // --- Posizione fisica della cam rispetto al giocatore ---
    public float distance = 2.5f;      // blocchi davanti al giocatore
    public float heightOffset = 0.0f;  // offset Y rispetto agli occhi del giocatore
    public float sideOffset = 0.0f;    // offset laterale (positivo = verso la destra del giocatore)
    public float fov = 60.0f;          // FOV verticale della cam virtuale
    public float smoothing = 10.0f;    // 0 = rigida, valori alti = segue velocemente, bassi = "drone" morbido

    // --- PiP ---
    public boolean showPip = true;
    public int pipWidth = 220;         // larghezza in pixel GUI (altezza = 16:9)
    public int pipCorner = 1;          // 0 = alto-sx, 1 = alto-dx, 2 = basso-sx, 3 = basso-dx
    public int pipMargin = 8;

    // --- Cattura / finestra OBS ---
    public boolean separateWindow = false;
    public int captureHeight = 720;    // risoluzione verticale del RenderTarget (larghezza = 16:9)
    public int maxFps = 60;            // framerate massimo di rendering della cam (0 = illimitato)
    public boolean lowResPass = false; // SPERIMENTALE: renderizza la cam a risoluzione ridotta (piu' veloce)

    // --- Varie ---
    public boolean showIndicator = true;
    public boolean showMessages = true; // messaggi in action bar (cam on/off, espressioni, modalita')

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static CamConfig instance = new CamConfig();

    public static CamConfig get() { return instance; }

    public static Path dir() { return FMLPaths.CONFIGDIR.get().resolve("minecraftcam"); }

    /** Cartella della mod dentro mods/: .minecraft/mods/minecraftcam/ */
    public static Path modFolder() { return FMLPaths.MODSDIR.get().resolve("minecraftcam"); }

    /** Dove vanno le skin delle espressioni: .minecraft/mods/minecraftcam/expressions/ */
    public static Path expressionsDir() { return modFolder().resolve("expressions"); }

    /** Crea le cartelle (e un LEGGIMI) al primo avvio. */
    public static void ensureFolders() {
        try {
            Files.createDirectories(expressionsDir());
            Path readme = modFolder().resolve("LEGGIMI.txt");
            if (!Files.exists(readme)) {
                Files.writeString(readme,
                    "MinecraftCam\r\n\r\n"
                  + "expressions/  ->  metti qui le skin delle espressioni (PNG, qualsiasi risoluzione, layout skin 64x64 o multipli):\r\n"
                  + "                 neutral.png, happy.png, angry.png, surprised.png, sad.png\r\n"
                  + "                 Dopo averle sostituite: /minecraftcam reload (o riavvia il gioco).\r\n"
                  + "La configurazione e' in config/minecraftcam/config.json (o dal menu F7 in gioco).\r\n");
            }
        } catch (Exception e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Impossibile creare la cartella in mods/", e);
        }
    }

    public static void load() {
        try {
            Files.createDirectories(dir());
            ensureFolders();
            Path p = dir().resolve("config.json");
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    CamConfig c = GSON.fromJson(r, CamConfig.class);
                    if (c != null) instance.copyFrom(c); // stessa istanza: i comandi/GUI restano validi
                }
            }
            instance.clamp();
            save();
        } catch (Exception e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Impossibile leggere la config", e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(dir());
            try (Writer w = Files.newBufferedWriter(dir().resolve("config.json"))) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            MinecraftCam.LOGGER.error("[MinecraftCam] Impossibile salvare la config", e);
        }
    }

    /** Copia i campi in questa istanza (non sostituisce mai l'oggetto globale). */
    public void copyFrom(CamConfig o) {
        for (java.lang.reflect.Field f : CamConfig.class.getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            try { f.set(this, f.get(o)); } catch (IllegalAccessException ignored) {}
        }
    }

    public void clamp() {
        distance = Math.max(0.3f, Math.min(20f, distance));
        heightOffset = Math.max(-5f, Math.min(5f, heightOffset));
        sideOffset = Math.max(-10f, Math.min(10f, sideOffset));
        fov = Math.max(10f, Math.min(110f, fov));
        smoothing = Math.max(0f, Math.min(50f, smoothing));
        pipWidth = Math.max(64, Math.min(3840, pipWidth));
        pipCorner = Math.max(0, Math.min(3, pipCorner));
        pipMargin = Math.max(0, Math.min(200, pipMargin));
        captureHeight = Math.max(144, Math.min(2160, captureHeight));
        maxFps = Math.max(0, Math.min(240, maxFps));
    }
}
