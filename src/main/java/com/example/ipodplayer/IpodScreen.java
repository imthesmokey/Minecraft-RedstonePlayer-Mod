package com.example.ipodplayer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

public class IpodScreen extends Screen {
    private enum Mode { NEED_CLIENT_ID, NEED_LOGIN, PLAYER }

    private static final int ART = AlbumArt.SIZE;

    private Mode mode;
    private EditBox clientIdBox;
    private StringWidget titleLine, artistLine, volumeLine, statusLine;
    private Button playPause;
    private int ticks = 0;

    // layout of the player view (set in init)
    private int artX, artY, barX, barY, barW;
    private int lastMouseX;

    public IpodScreen() {
        super(Component.literal("Redstone Tunes"));
    }

    private static Mode currentMode() {
        if (!SpotifyClient.hasClientId()) return Mode.NEED_CLIENT_ID;
        if (!SpotifyClient.isLoggedIn()) return Mode.NEED_LOGIN;
        return Mode.PLAYER;
    }

    @Override
    protected void init() {
        mode = currentMode();
        int cx = this.width / 2;
        int top = this.height / 2 - 70;
        int w = 220;

        switch (mode) {
            case NEED_CLIENT_ID -> {
                addRenderableWidget(new StringWidget(cx - w / 2, top, w, 12, Component.literal("\u266B Redstone Tunes"), this.font));
                addRenderableWidget(new StringWidget(cx - 150, top + 20, 300, 12,
                        Component.literal("1) Create an app at developer.spotify.com/dashboard"), this.font));
                addRenderableWidget(new StringWidget(cx - 150, top + 34, 300, 12,
                        Component.literal("2) Redirect URI: " + SpotifyClient.REDIRECT_URI), this.font));
                addRenderableWidget(new StringWidget(cx - 150, top + 48, 300, 12,
                        Component.literal("3) Paste your Client ID below"), this.font));
                clientIdBox = new EditBox(this.font, cx - w / 2, top + 66, w, 20, Component.literal("Client ID"));
                clientIdBox.setMaxLength(64);
                addRenderableWidget(clientIdBox);
                addRenderableWidget(Button.builder(Component.literal("Save"), b -> {
                    if (!clientIdBox.getValue().isBlank()) {
                        SpotifyClient.setClientId(clientIdBox.getValue());
                        rebuildWidgets();
                    }
                }).bounds(cx - 50, top + 94, 100, 20).build());
            }
            case NEED_LOGIN -> {
                addRenderableWidget(new StringWidget(cx - w / 2, top, w, 12, Component.literal("\u266B Redstone Tunes"), this.font));
                statusLine = addRenderableWidget(new StringWidget(cx - w / 2, top + 24, w, 12, Component.literal(""), this.font));
                addRenderableWidget(Button.builder(Component.literal("Log in with Spotify"), b -> SpotifyClient.login())
                        .bounds(cx - 70, top + 50, 140, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Change Client ID"), b -> {
                    SpotifyClient.setClientId("");
                    rebuildWidgets();
                }).bounds(cx - 70, top + 76, 140, 20).build());
            }
            case PLAYER -> {
                int ptop = this.height / 2 - 92;
                artX = cx - 110;
                artY = ptop + 18;
                int textX = artX + ART + 10;
                int textW = 220 - ART - 10;
                barX = cx - 110;
                barW = 220;
                barY = artY + ART + 8;

                addRenderableWidget(new StringWidget(cx - w / 2, ptop, w, 12, Component.literal("\u266B Redstone Tunes"), this.font));
                titleLine = addRenderableWidget(new StringWidget(textX, artY + 6, textW, 12, Component.literal("..."), this.font));
                artistLine = addRenderableWidget(new StringWidget(textX, artY + 20, textW, 12, Component.literal(""), this.font));
                volumeLine = addRenderableWidget(new StringWidget(textX, artY + 34, textW, 12, Component.literal(""), this.font));
                statusLine = addRenderableWidget(new StringWidget(cx - w / 2, barY + 22, w, 12, Component.literal(""), this.font));

                // Invisible button over the progress bar: clicking it seeks to the clicked spot.
                Button seekButton = Button.builder(Component.empty(), b -> onSeekPressed())
                        .bounds(barX, barY - 3, barW, 11).build();
                seekButton.setAlpha(0.0f);
                addRenderableWidget(seekButton);

                int y = barY + 38;
                addRenderableWidget(Button.builder(Component.literal("\u23EE"), b -> SpotifyClient.previous())
                        .bounds(cx - 70, y, 40, 20).build());
                playPause = addRenderableWidget(Button.builder(Component.literal("\u25B6"), b -> {
                    SpotifyClient.State s = SpotifyClient.getState();
                    if (s != null && s.playing()) SpotifyClient.pause(); else SpotifyClient.play();
                }).bounds(cx - 20, y, 40, 20).build());
                addRenderableWidget(Button.builder(Component.literal("\u23ED"), b -> SpotifyClient.next())
                        .bounds(cx + 30, y, 40, 20).build());

                addRenderableWidget(Button.builder(Component.literal("Vol -"), b -> adjustVolume(-10))
                        .bounds(cx - 105, y + 26, 65, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Log out"), b -> {
                    SpotifyClient.logout();
                    rebuildWidgets();
                }).bounds(cx - 35, y + 26, 70, 20).build());
                addRenderableWidget(Button.builder(Component.literal("Vol +"), b -> adjustVolume(10))
                        .bounds(cx + 40, y + 26, 65, 20).build());

                addRenderableWidget(Button.builder(hudLabel(), b -> {
                    SpotifyClient.setHudEnabled(!SpotifyClient.isHudEnabled());
                    b.setMessage(hudLabel());
                }).bounds(cx - 112, y + 52, 110, 20).build());
                addRenderableWidget(Button.builder(muteLabel(), b -> {
                    SpotifyClient.setMuteGameMusicEnabled(!SpotifyClient.isMuteGameMusicEnabled());
                    b.setMessage(muteLabel());
                }).bounds(cx + 2, y + 52, 110, 20).build());

                SpotifyClient.refreshState();
            }
        }
    }

    private static Component muteLabel() {
        return Component.literal("Mute MC music: " + (SpotifyClient.isMuteGameMusicEnabled() ? "On" : "Off"));
    }

    private static Component hudLabel() {
        return Component.literal("HUD: " + (SpotifyClient.isHudEnabled() ? "On" : "Off"));
    }

    private void adjustVolume(int delta) {
        SpotifyClient.State s = SpotifyClient.getState();
        int v = s == null ? 50 : s.volume();
        SpotifyClient.setVolume(v + delta);
    }

    @Override
    public void tick() {
        super.tick();
        if (currentMode() != mode) {
            rebuildWidgets();
            return;
        }
        if (statusLine != null) statusLine.setMessage(Component.literal(SpotifyClient.getStatus()));
        if (mode != Mode.PLAYER) return;

        if (++ticks % 40 == 0) SpotifyClient.refreshState();

        SpotifyClient.State s = SpotifyClient.getState();
        int textW = 220 - ART - 10;
        if (s == null) {
            titleLine.setMessage(Component.literal("Nothing playing"));
            artistLine.setMessage(Component.literal(""));
            volumeLine.setMessage(Component.literal(""));
            playPause.setMessage(Component.literal("\u25B6"));
        } else {
            AlbumArt.request(s.albumUrl());
            titleLine.setMessage(Component.literal(fit(s.title(), textW)));
            artistLine.setMessage(Component.literal(fit(s.artists(), textW)));
            volumeLine.setMessage(Component.literal("Volume " + s.volume() + "%"));
            playPause.setMessage(Component.literal(s.playing() ? "\u23F8" : "\u25B6"));
        }
    }

    /** Shortens text with "..." so it fits in the given pixel width. */
    private String fit(String text, int maxPx) {
        if (this.font.width(text) <= maxPx) return text;
        String t = text;
        while (t.length() > 1 && this.font.width(t + "...") > maxPx) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractRenderState(graphics, mouseX, mouseY, delta);
        lastMouseX = mouseX;
        if (mode != Mode.PLAYER) return;

        SpotifyClient.State s = SpotifyClient.getState();

        // album art (or a dark placeholder until it has loaded)
        graphics.fill(artX - 1, artY - 1, artX + ART + 1, artY + ART + 1, 0xFF3A3F4B);
        if (s != null && AlbumArt.isReady(s.albumUrl())) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, AlbumArt.ID, artX, artY, 0, 0, ART, ART, ART, ART);
        } else {
            graphics.fill(artX, artY, artX + ART, artY + ART, 0xFF14171D);
            String note = "\u266B";
            graphics.text(this.font, note, artX + (ART - this.font.width(note)) / 2, artY + ART / 2 - 4, 0xFF5A6070, false);
        }

        // progress bar
        long duration = s == null ? 0 : s.durationMs();
        long progress = 0;
        if (s != null) {
            progress = s.progressMs();
            if (s.playing()) progress += System.currentTimeMillis() - s.fetchedAtMs();
            progress = Math.max(0, Math.min(duration, progress));
        }
        graphics.fill(barX, barY, barX + barW, barY + 5, 0xFF2A2F3A);
        if (duration > 0) {
            int filled = (int) (barW * progress / duration);
            graphics.fill(barX, barY, barX + filled, barY + 5, 0xFF1DB954);
        }
        boolean overBar = duration > 0 && isOverBar(mouseX, mouseY);
        if (overBar) {
            // small white handle shows where you are and that the bar is clickable
            int hx = barX + (int) (barW * progress / duration);
            graphics.fill(hx - 1, barY - 2, hx + 1, barY + 7, 0xFFFFFFFF);
        }
        String left = fmt(progress);
        String right = fmt(duration);
        graphics.text(this.font, left, barX, barY + 9, 0xFFB3B3B3, false);
        graphics.text(this.font, right, barX + barW - this.font.width(right), barY + 9, 0xFFB3B3B3, false);
    }

    private boolean isOverBar(double x, double y) {
        return x >= barX && x <= barX + barW && y >= barY - 3 && y <= barY + 8;
    }

    /** Called when the invisible button over the progress bar is pressed. */
    private void onSeekPressed() {
        SpotifyClient.State s = SpotifyClient.getState();
        if (s == null || s.durationMs() <= 0) return;
        double fraction = Math.max(0, Math.min(1, (lastMouseX - barX) / (double) barW));
        SpotifyClient.seek((long) (fraction * s.durationMs()));
    }

    private static String fmt(long ms) {
        long sec = ms / 1000;
        return String.format("%d:%02d", sec / 60, sec % 60);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
