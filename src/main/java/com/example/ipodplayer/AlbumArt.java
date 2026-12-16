package com.example.ipodplayer;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Downloads the current album cover, shrinks it to 64x64 and exposes it as a GUI texture. */
public final class AlbumArt {
    public static final int SIZE = 64;
    public static final Identifier ID = Identifier.fromNamespaceAndPath(IpodPlayerMod.MOD_ID, "album_art");

    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ipod-albumart");
        t.setDaemon(true);
        return t;
    });

    private static volatile String requestedUrl = "";
    private static volatile String loadedUrl = "";

    private AlbumArt() {}

    /** True when the texture currently registered under ID shows the cover for this URL. */
    public static boolean isReady(String url) {
        return url != null && !url.isEmpty() && url.equals(loadedUrl);
    }

    /** Starts loading the cover for this URL, unless it is already loaded or loading. */
    public static void request(String url) {
        if (url == null || url.isEmpty() || url.equals(requestedUrl)) return;
        requestedUrl = url;
        EXEC.submit(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(url)).build();
                HttpResponse<byte[]> res = HTTP.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (res.statusCode() != 200) { requestedUrl = ""; return; }

                BufferedImage src = ImageIO.read(new ByteArrayInputStream(res.body()));
                if (src == null) { requestedUrl = ""; return; }

                BufferedImage scaled = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = scaled.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(src, 0, 0, SIZE, SIZE, null);
                g.dispose();

                // Re-encode as PNG so Minecraft's own reader can load it (Spotify covers are JPEGs).
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                ImageIO.write(scaled, "png", png);
                byte[] bytes = png.toByteArray();

                Minecraft mc = Minecraft.getInstance();
                mc.execute(() -> {
                    try {
                        NativeImage image = NativeImage.read(new ByteArrayInputStream(bytes));
                        mc.getTextureManager().register(ID, new DynamicTexture(() -> "ipodplayer album art", image));
                        loadedUrl = url;
                    } catch (Exception e) {
                        requestedUrl = "";
                    }
                });
            } catch (Exception e) {
                requestedUrl = "";
            }
        });
    }
}
