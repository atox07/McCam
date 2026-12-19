package com.minecraftcam.client;

import com.minecraftcam.client.ExpressionManager.Expression;
import com.minecraftcam.config.CamConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * Impostazioni della cam (default F7). Non mette in pausa il gioco e non oscura lo sfondo:
 * il PiP resta visibile e ogni modifica e' applicata in tempo reale. Salva alla chiusura.
 * Il pannello si sposta sul lato opposto al PiP, cosi' l'anteprima resta sempre visibile.
 */
public class CamSettingsScreen extends Screen {
    private static final int[] RES = {360, 540, 720, 1080, 1440};
    private static final String[] CORNER_ICONS = {"\u2196", "\u2197", "\u2199", "\u2198"}; // TL TR BL BR
    private static final int COL_W = 150, GAP = 6, PANEL_W = COL_W * 2 + GAP;

    private final List<Button> exprButtons = new ArrayList<>();
    private int panelLeft, panelBottom;

    public CamSettingsScreen() { super(Component.literal("MinecraftCam")); }

    @Override
    protected void init() {
        exprButtons.clear();
        CamConfig c = CamConfig.get();
        int top = 24;
        int rows = 11;
        int step = Math.max(18, Math.min(22, (height - 30) / rows));
        int bh = step - 2;

        // pannello sul lato opposto al PiP
        boolean pipOnLeft = c.pipCorner % 2 == 0;
        panelLeft = pipOnLeft ? Math.max(12, width - PANEL_W - 12) : 12;
        int x1 = panelLeft, x2 = panelLeft + COL_W + GAP;

        // ----- colonna 1: slider -----
        int y = top;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Zoom (FOV)", 10, 110, c.fov, v -> c.fov = (float) v)); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Distanza", 0.3, 20, c.distance, v -> c.distance = (float) v)); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Altezza", -5, 5, c.heightOffset, v -> c.heightOffset = (float) v)); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Laterale", -10, 10, c.sideOffset, v -> c.sideOffset = (float) v)); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Morbidezza", 0, 50, c.smoothing, v -> c.smoothing = (float) v)); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "FPS cam", 0, 120, c.maxFps, v -> c.maxFps = (int) Math.round(v))); y += step;
        addRenderableWidget(new CfgSlider(x1, y, COL_W, bh, "Grandezza PiP", 64, Math.max(128, width - 24), c.pipWidth,
                v -> c.pipWidth = (int) Math.round(v))); y += step;
        addRenderableWidget(toggle(x1, y, COL_W, bh, "Cam", CameraController::isActive, v -> {
            CameraController.setActive(v);
            CameraRenderer.resetFailure();
        })); y += step;
        addRenderableWidget(toggle(x1, y, COL_W, bh, "Messaggi", () -> c.showMessages, v -> c.showMessages = v));

        // ----- colonna 2 -----
        y = top;
        // 4 angoli: selezione diretta
        int cw = (COL_W - 3 * 2) / 4;
        for (int i = 0; i < 4; i++) {
            final int corner = i;
            Component label = Component.literal(CORNER_ICONS[i]);
            if (c.pipCorner == i) label = Component.literal(CORNER_ICONS[i]).withStyle(ChatFormatting.GREEN);
            addRenderableWidget(Button.builder(label, b -> {
                c.pipCorner = corner;
                rebuildWidgets(); // il pannello si sposta dall'altro lato se serve
            }).bounds(x2 + i * (cw + 2), y, cw, bh).build());
        }
        y += step;

        addRenderableWidget(Button.builder(Component.literal("Risoluzione: " + c.captureHeight + "p"), b -> {
            int idx = 0;
            for (int i = 0; i < RES.length; i++) if (RES[i] <= c.captureHeight) idx = i;
            c.captureHeight = RES[(idx + 1) % RES.length];
            b.setMessage(Component.literal("Risoluzione: " + c.captureHeight + "p"));
        }).bounds(x2, y, COL_W, bh).build()); y += step;

        addRenderableWidget(toggle(x2, y, COL_W, bh, "PiP", () -> c.showPip, v -> c.showPip = v)); y += step;
        addRenderableWidget(toggle(x2, y, COL_W, bh, "Indicatore", () -> c.showIndicator, v -> c.showIndicator = v)); y += step;
        addRenderableWidget(toggle(x2, y, COL_W, bh, "Finestra OBS", () -> c.separateWindow, v -> c.separateWindow = v)); y += step;
        addRenderableWidget(toggle(x2, y, COL_W, bh, "Render ridotto (beta)", () -> c.lowResPass, v -> c.lowResPass = v)); y += step;

        addRenderableWidget(Button.builder(lockLabel(), b -> {
            if (CameraController.isActive()) CameraController.toggleLock();
            b.setMessage(lockLabel());
        }).bounds(x2, y, COL_W, bh).build()); y += step;

        addRenderableWidget(Button.builder(Component.literal("Ripristina default"), b -> {
            c.copyFrom(new CamConfig());
            rebuildWidgets();
        }).bounds(x2, y, COL_W, bh).build()); y += step;

        // ----- riga espressioni -----
        y = top + 9 * step;
        Expression[] all = Expression.values();
        int ew = (PANEL_W - 4 * 3) / 5;
        for (int i = 0; i < all.length; i++) {
            Expression ex = all[i];
            Button b = Button.builder(exprLabel(ex), btn -> {
                ExpressionManager.toggle(ex);
                refreshExpr();
            }).bounds(panelLeft + i * (ew + 3), y, ew, bh).build();
            exprButtons.add(b);
            addRenderableWidget(b);
        }
        y += step;

        addRenderableWidget(Button.builder(Component.literal("Fatto"), b -> onClose())
                .bounds(panelLeft, y, PANEL_W, bh).build());
        panelBottom = y + bh + 6;
    }

    private Component lockLabel() {
        return Component.literal("Modo: " + (CameraController.isLocked() ? "Treppiede (fissa)" : "Drone (segue)"));
    }

    private Component exprLabel(Expression ex) {
        return Component.literal((ExpressionManager.getCurrent() == ex ? "> " : "") + ex.label);
    }

    private void refreshExpr() {
        Expression[] all = Expression.values();
        for (int i = 0; i < exprButtons.size(); i++) exprButtons.get(i).setMessage(exprLabel(all[i]));
    }

    private Button toggle(int x, int y, int w, int h, String label, BooleanSupplier get, Consumer<Boolean> set) {
        return Button.builder(toggleText(label, get.getAsBoolean()), b -> {
            set.accept(!get.getAsBoolean());
            b.setMessage(toggleText(label, get.getAsBoolean()));
        }).bounds(x, y, w, h).build();
    }

    private static Component toggleText(String label, boolean on) {
        return Component.literal(label + ": " + (on ? "ON" : "OFF"));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        g.fill(panelLeft - 6, 6, panelLeft + PANEL_W + 6, panelBottom, 0xB0000000);
        g.drawString(font, "MinecraftCam  -  impostazioni (F7)", panelLeft, 12, 0xFFFFFF, false);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (Keys.GUI.matches(keyCode, scanCode)) { onClose(); return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        CamConfig.get().clamp();
        CamConfig.save();
    }

    /** Slider generico: applica il valore in tempo reale. */
    private static final class CfgSlider extends AbstractSliderButton {
        private final String label;
        private final double min, max;
        private final DoubleConsumer setter;

        CfgSlider(int x, int y, int w, int h, String label, double min, double max, double cur, DoubleConsumer setter) {
            super(x, y, w, h, Component.empty(), (Math.max(min, Math.min(max, cur)) - min) / (max - min));
            this.label = label; this.min = min; this.max = max; this.setter = setter;
            updateMessage();
        }

        private double real() { return min + value * (max - min); }

        @Override
        protected void updateMessage() {
            double r = real();
            String s = (max - min) > 30 ? String.format("%.0f", r) : String.format("%.2f", r);
            setMessage(Component.literal(label + ": " + s));
        }

        @Override
        protected void applyValue() { setter.accept(real()); }
    }
}
