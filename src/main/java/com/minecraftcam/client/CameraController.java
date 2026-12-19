package com.minecraftcam.client;

import com.minecraftcam.config.CamConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Calcola posa (posizione + rotazione) della cam virtuale. */
public final class CameraController {
    private static boolean active = false;
    private static boolean locked = false;
    private static Vec3 smoothPos = null;
    private static Vec3 lockedPos = null;
    private static Vec3 pos = Vec3.ZERO;
    private static float yaw, pitch;
    private static long lastNanos = 0;

    public static boolean isActive() { return active; }
    public static boolean isLocked() { return locked; }
    public static Vec3 getPos() { return pos; }
    public static float getYaw() { return yaw; }
    public static float getPitch() { return pitch; }

    public static void setActive(boolean a) {
        active = a;
        if (!a) { locked = false; smoothPos = null; lockedPos = null; lastNanos = 0; }
    }

    public static void toggleLock() {
        if (!locked) { lockedPos = pos; locked = true; }
        else { locked = false; smoothPos = pos; }
    }

    /** Da chiamare una volta per frame. */
    public static void update(float partialTick) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        CamConfig c = CamConfig.get();

        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.016 : Math.min(0.25, (now - lastNanos) / 1.0e9);
        lastNanos = now;

        Vec3 eye = p.getEyePosition(partialTick);

        if (locked && lockedPos != null) {
            pos = lockedPos;
            smoothPos = lockedPos;
        } else {
            double r = Math.toRadians(p.getViewYRot(partialTick));
            Vec3 fwd = new Vec3(-Math.sin(r), 0, Math.cos(r));
            Vec3 right = new Vec3(-Math.cos(r), 0, -Math.sin(r)); // destra del giocatore
            Vec3 target = eye.add(fwd.scale(c.distance))
                             .add(right.scale(c.sideOffset))
                             .add(0, c.heightOffset, 0);
            if (smoothPos == null || c.smoothing <= 0f || smoothPos.distanceToSqr(target) > 32 * 32) {
                smoothPos = target;
            } else {
                double a = 1.0 - Math.exp(-c.smoothing * dt);
                smoothPos = smoothPos.lerp(target, a);
            }
            pos = smoothPos;
        }

        // La cam punta sempre al volto (occhi) del giocatore: in modalita' treppiede fa pan/tilt.
        double dx = eye.x - pos.x, dy = eye.y - pos.y, dz = eye.z - pos.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        yaw = (float) (Mth.atan2(-dx, dz) * 57.2957795D);
        pitch = (float) (-(Mth.atan2(dy, horiz) * 57.2957795D));
    }

    private CameraController() {}
}
