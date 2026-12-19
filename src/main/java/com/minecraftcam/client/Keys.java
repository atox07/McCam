package com.minecraftcam.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

public final class Keys {
    public static final String CATEGORY = "key.categories.minecraftcam";

    public static final KeyMapping TOGGLE = make("toggle", GLFW.GLFW_KEY_H);
    public static final KeyMapping LOCK   = make("lock",   GLFW.GLFW_KEY_J);
    public static final KeyMapping GUI    = make("gui",    GLFW.GLFW_KEY_F7);
    public static final KeyMapping[] EXPR = {
        make("expr1", GLFW.GLFW_KEY_KP_1),
        make("expr2", GLFW.GLFW_KEY_KP_2),
        make("expr3", GLFW.GLFW_KEY_KP_3),
        make("expr4", GLFW.GLFW_KEY_KP_4),
        make("expr5", GLFW.GLFW_KEY_KP_5)
    };

    private static KeyMapping make(String name, int key) {
        return new KeyMapping("key.minecraftcam." + name, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, key, CATEGORY);
    }

    private Keys() {}
}
