package com.minecraftcam;

import com.minecraftcam.config.CamConfig;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

@Mod(MinecraftCam.MODID)
public class MinecraftCam {
    public static final String MODID = "minecraftcam";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MinecraftCam() {
        // Solo I/O su file: nessun riferimento a classi client qui (la mod e' client-only via mods.toml).
        CamConfig.load();
    }
}
