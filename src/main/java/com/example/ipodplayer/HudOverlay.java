package com.example.ipodplayer;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** "Now playing" panel in the top-right corner of the screen. */
public final class HudOverlay {
    // Easy knobs: move or resize the panel here.
    private static final int MARGIN_X = 6;
    private static final int MARGIN_Y = 6;
    private static final int W = 170;
    private static final int H = 46;
    private static final int PAD = 5;
    private static final int ART = 36;

    private static final int BARS = 8;
    private static final int BAR_W = 4;
    private static final int BAR_GAP = 2;
    private static final int BAR_MAX_H = 12;
    private static final float[] heights = new float[BARS];

    /** Set every tick: is the iPod somewhere in the player's inventory? */
    static volatile boolean carrying = false;

    private HudOverlay() {}

    public static void register() {
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(IpodPlayerMod.MOD_ID, "now_playing"), HudOverlay::extract);
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!carrying || !SpotifyClient.isHudEnabled() || !SpotifyClient.isLoggedIn()) return;
        SpotifyClient.State s = SpotifyClient.getState();
        if (s == null) return;

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int x = mc.getWindow().getGuiScaledWidth() - W - MARGIN_X;
        int y = MARGIN_Y;

        // panel
        g.fill(x, y, x + W, y + H, 0xC0101218);
        g.fill(x, y, x + W, y + 1, 0xFF2A2F3A);
        g.fill(x, y + H - 1, x + W, y + H, 0xFF2A2F3A);
        g.fill(x, y, x + 1, y + H, 0xFF2A2F3A);
        g.fill(x + W - 1, y, x + W, y + H, 0xFF2A2F3A);

        // album art
        int ax = x + PAD, ay = y + PAD;
        if (AlbumArt.isReady(s.albumUrl())) {
            g.blit(RenderPipelines.GUI_TEXTURED, AlbumArt.ID, ax, ay, 0, 0, ART, ART,
                    AlbumArt.SIZE, AlbumArt.SIZE, AlbumArt.SIZE, AlbumArt.SIZE);
        } else {
            g.fill(ax, ay, ax + ART, ay + ART, 0xFF14171D);
        }

        // text
        int tx = ax + ART + 6;
        int tw = x + W - PAD - tx;
        g.text(font, fit(font, s.title(), tw), tx, y + 5, 0xFFFFFFFF, false);
        g.text(font, fit(font, s.artists(), tw), tx, y + 16, 0xFFA8ADB8, false);

        long progress = s.liveProgress();
        long duration = s.durationMs();
        g.text(font, fmt(progress) + " / " + fmt(duration), tx, y + 28, 0xFFB3B3B3, false);

        // thin progress bar along the bottom
        int bx = x + PAD, bw = W - PAD * 2, by = y + H - 4;
        g.fill(bx, by, bx + bw, by + 2, 0xFF2A2F3A);
        if (duration > 0) g.fill(bx, by, bx + (int) (bw * progress / duration), by + 2, 0xFF1DB954);

        drawVisualizer(g, s, x + W - PAD - (BARS * BAR_W + (BARS - 1) * BAR_GAP), y + H - 8);
    }

    /**
     * Decorative equalizer. Spotify does not give apps access to the audio itself, so the bars are
     * animated from the clock (and vary per song), and settle flat when playback is paused.
     */
    private static void drawVisualizer(GuiGraphicsExtractor g, SpotifyClient.State s, int left, int baseline) {
        double t = System.currentTimeMillis() / 1000.0;
        double phase = (s.title().hashCode() & 0xFFFF) / 10000.0;
        for (int i = 0; i < BARS; i++) {
            float target = 1.5f;
            if (s.playing()) {
                double a = Math.sin(t * (2.2 + 0.55 * i) + phase + i * 1.7) * 0.5 + 0.5;
                double b = Math.sin(t * (5.1 + 0.30 * i) + phase * 2 + i) * 0.5 + 0.5;
                target = (float) (2 + (a * 0.6 + b * 0.4) * (BAR_MAX_H - 2));
            }
            heights[i] += (target - heights[i]) * 0.3f;
            int h = Math.max(1, Math.round(heights[i]));
            int bx = left + i * (BAR_W + BAR_GAP);
            int color = h > BAR_MAX_H * 0.75 ? 0xFF7CFFB0 : 0xFF1DB954;
            g.fill(bx, baseline - h, bx + BAR_W, baseline, color);
        }
    }

    private static String fit(Font font, String text, int maxPx) {
        if (font.width(text) <= maxPx) return text;
        String t = text;
        while (t.length() > 1 && font.width(t + "...") > maxPx) t = t.substring(0, t.length() - 1);
        return t + "...";
    }

    private static String fmt(long ms) {
        long sec = ms / 1000;
        return String.format("%d:%02d", sec / 60, sec % 60);
    }
}
