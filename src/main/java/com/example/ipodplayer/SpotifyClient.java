package com.example.ipodplayer;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import net.fabricmc.loader.api.FabricLoader;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Minimal Spotify Web API remote (Authorization Code + PKCE). Needs Spotify Premium for playback control. */
public final class SpotifyClient {
    public static final int PORT = 5500;
    public static final String REDIRECT_URI = "http://127.0.0.1:" + PORT + "/callback";
    private static final String SCOPES = "user-read-playback-state user-modify-playback-state user-read-currently-playing";
    private static final String API = "https://api.spotify.com/v1";

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "ipod-spotify");
        t.setDaemon(true);
        return t;
    });

    private static class Config {
        String clientId = "";
        String accessToken = "";
        String refreshToken = "";
        long expiresAtMs = 0;
        boolean showHud = true;
        boolean muteGameMusic = true;
    }

    public record State(boolean playing, String title, String artists, int volume, long progressMs, long durationMs,
                        String albumUrl, long fetchedAtMs) {
        /** Progress in ms, advanced locally between Spotify updates while playing. */
        public long liveProgress() {
            long p = progressMs;
            if (playing) p += System.currentTimeMillis() - fetchedAtMs;
            return Math.max(0, Math.min(durationMs, p));
        }
    }

    private static Config config = new Config();
    private static volatile State state = null;
    private static volatile String status = "";
    private static volatile boolean loggingIn = false;
    private static volatile long holdStateUntilMs = 0;

    private SpotifyClient() {}

    // ---------- config ----------
    private static Path configPath() {
        return FabricLoader.getInstance().getConfigDir().resolve("ipodplayer.json");
    }

    public static synchronized void loadConfig() {
        try {
            Path p = configPath();
            if (Files.exists(p)) config = GSON.fromJson(Files.readString(p), Config.class);
            if (config == null) config = new Config();
        } catch (Exception e) {
            config = new Config();
        }
    }

    private static synchronized void saveConfig() {
        try {
            Files.writeString(configPath(), GSON.toJson(config));
        } catch (Exception ignored) {}
    }

    public static synchronized boolean isHudEnabled() { return config.showHud; }

    public static synchronized void setHudEnabled(boolean on) {
        config.showHud = on;
        saveConfig();
    }

    public static synchronized boolean isMuteGameMusicEnabled() { return config.muteGameMusic; }

    public static synchronized void setMuteGameMusicEnabled(boolean on) {
        config.muteGameMusic = on;
        saveConfig();
    }

    public static synchronized boolean hasClientId() { return !config.clientId.isBlank(); }
    public static synchronized boolean isLoggedIn() { return !config.refreshToken.isBlank(); }
    public static boolean isLoggingIn() { return loggingIn; }
    public static State getState() { return state; }
    public static String getStatus() { return status; }

    public static synchronized void setClientId(String id) {
        config.clientId = id.trim();
        saveConfig();
    }

    public static synchronized void logout() {
        config.accessToken = "";
        config.refreshToken = "";
        config.expiresAtMs = 0;
        state = null;
        saveConfig();
    }

    // ---------- login (PKCE) ----------
    public static void login() {
        if (loggingIn || !hasClientId()) return;
        loggingIn = true;
        status = "Waiting for browser login...";
        EXEC.submit(() -> {
            HttpServer server = null;
            try {
                SecureRandom rnd = new SecureRandom();
                byte[] vb = new byte[64];
                rnd.nextBytes(vb);
                String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(vb);
                String challenge = Base64.getUrlEncoder().withoutPadding()
                        .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
                byte[] sb = new byte[16];
                rnd.nextBytes(sb);
                String expectedState = Base64.getUrlEncoder().withoutPadding().encodeToString(sb);

                final String[] codeHolder = new String[1];
                final Object lock = new Object();
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", PORT), 0);
                server.createContext("/callback", ex -> {
                    Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
                    String msg;
                    if (expectedState.equals(q.get("state")) && q.get("code") != null) {
                        codeHolder[0] = q.get("code");
                        msg = "Logged in! You can close this tab and return to Minecraft.";
                    } else {
                        msg = "Login failed or was denied. You can close this tab.";
                    }
                    byte[] body = ("<html><body style='font-family:sans-serif'><h2>" + msg + "</h2></body></html>")
                            .getBytes(StandardCharsets.UTF_8);
                    ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
                    ex.sendResponseHeaders(200, body.length);
                    ex.getResponseBody().write(body);
                    ex.close();
                    synchronized (lock) { lock.notifyAll(); }
                });
                server.start();

                String url = "https://accounts.spotify.com/authorize?response_type=code"
                        + "&client_id=" + enc(config.clientId)
                        + "&scope=" + enc(SCOPES)
                        + "&redirect_uri=" + enc(REDIRECT_URI)
                        + "&state=" + enc(expectedState)
                        + "&code_challenge_method=S256&code_challenge=" + enc(challenge);
                openBrowser(url);

                synchronized (lock) {
                    long end = System.currentTimeMillis() + 180_000;
                    while (codeHolder[0] == null && System.currentTimeMillis() < end) lock.wait(1000);
                }
                if (codeHolder[0] == null) {
                    status = "Login timed out.";
                    return;
                }
                Map<String, String> form = new HashMap<>();
                form.put("grant_type", "authorization_code");
                form.put("code", codeHolder[0]);
                form.put("redirect_uri", REDIRECT_URI);
                form.put("client_id", config.clientId);
                form.put("code_verifier", verifier);
                if (requestToken(form)) status = "Logged in.";
            } catch (Exception e) {
                status = "Login error: " + e.getMessage();
            } finally {
                if (server != null) server.stop(0);
                loggingIn = false;
            }
        });
    }

    private static synchronized boolean requestToken(Map<String, String> form) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://accounts.spotify.com/api/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(encodeForm(form)))
                .build();
        HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            status = "Token error (" + res.statusCode() + "). Check Client ID / redirect URI.";
            return false;
        }
        JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
        config.accessToken = o.get("access_token").getAsString();
        if (o.has("refresh_token")) config.refreshToken = o.get("refresh_token").getAsString();
        config.expiresAtMs = System.currentTimeMillis() + (o.get("expires_in").getAsLong() - 60) * 1000;
        saveConfig();
        return true;
    }

    private static synchronized boolean ensureToken() throws Exception {
        if (!isLoggedIn()) return false;
        if (System.currentTimeMillis() < config.expiresAtMs && !config.accessToken.isBlank()) return true;
        Map<String, String> form = new HashMap<>();
        form.put("grant_type", "refresh_token");
        form.put("refresh_token", config.refreshToken);
        form.put("client_id", config.clientId);
        return requestToken(form);
    }

    // ---------- playback ----------
    private static HttpResponse<String> call(String method, String path) throws Exception {
        if (!ensureToken()) throw new IllegalStateException("Not logged in");
        HttpRequest req = HttpRequest.newBuilder(URI.create(API + path))
                .header("Authorization", "Bearer " + config.accessToken)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return HTTP.send(req, HttpResponse.BodyHandlers.ofString());
    }

    public static void refreshState() {
        EXEC.submit(() -> {
            try {
                HttpResponse<String> res = call("GET", "/me/player");
                if (res.statusCode() == 204) {
                    state = null;
                    status = "Nothing playing. Open Spotify on any device and press play.";
                    return;
                }
                if (res.statusCode() != 200) {
                    status = "Spotify error " + res.statusCode();
                    return;
                }
                JsonObject o = JsonParser.parseString(res.body()).getAsJsonObject();
                boolean playing = o.has("is_playing") && o.get("is_playing").getAsBoolean();
                long progress = o.has("progress_ms") && !o.get("progress_ms").isJsonNull() ? o.get("progress_ms").getAsLong() : 0;
                int volume = 50;
                if (o.has("device") && o.get("device").isJsonObject()) {
                    JsonElement v = o.getAsJsonObject("device").get("volume_percent");
                    if (v != null && !v.isJsonNull()) volume = v.getAsInt();
                }
                String title = "Unknown", artists = "", albumUrl = "";
                long duration = 0;
                if (o.has("item") && o.get("item").isJsonObject()) {
                    JsonObject item = o.getAsJsonObject("item");
                    title = item.get("name").getAsString();
                    duration = item.has("duration_ms") ? item.get("duration_ms").getAsLong() : 0;
                    if (item.has("artists")) {
                        JsonArray arr = item.getAsJsonArray("artists");
                        StringBuilder sb = new StringBuilder();
                        for (JsonElement a : arr) {
                            if (sb.length() > 0) sb.append(", ");
                            sb.append(a.getAsJsonObject().get("name").getAsString());
                        }
                        artists = sb.toString();
                    }
                    if (item.has("album") && item.get("album").isJsonObject()) {
                        JsonObject album = item.getAsJsonObject("album");
                        if (album.has("images") && album.get("images").isJsonArray()) {
                            String first = "", best = "";
                            int bestW = Integer.MAX_VALUE;
                            for (JsonElement e : album.getAsJsonArray("images")) {
                                JsonObject io = e.getAsJsonObject();
                                String u = io.get("url").getAsString();
                                int w = io.has("width") && !io.get("width").isJsonNull() ? io.get("width").getAsInt() : 0;
                                if (first.isEmpty()) first = u;
                                if (w >= 64 && w < bestW) { bestW = w; best = u; }
                            }
                            albumUrl = best.isEmpty() ? first : best;
                        }
                    }
                }
                if (System.currentTimeMillis() < holdStateUntilMs) return; // Spotify can report the old position right after a seek
                state = new State(playing, title, artists, volume, progress, duration, albumUrl, System.currentTimeMillis());
                status = "";
            } catch (Exception e) {
                status = "Error: " + e.getMessage();
            }
        });
    }

    private static void command(String method, String path) {
        EXEC.submit(() -> {
            try {
                HttpResponse<String> res = call(method, path);
                if (res.statusCode() == 404) status = "No active device. Open Spotify and play something first.";
                else if (res.statusCode() == 403) status = "Spotify Premium is required for controls.";
                else if (res.statusCode() >= 300) status = "Spotify error " + res.statusCode();
            } catch (Exception e) {
                status = "Error: " + e.getMessage();
            }
        });
        // Re-poll shortly after so the UI reflects the change.
        EXEC.submit(() -> {
            try { Thread.sleep(400); } catch (InterruptedException ignored) {}
            refreshState();
        });
    }

    public static void play() { command("PUT", "/me/player/play"); }
    public static void pause() { command("PUT", "/me/player/pause"); }
    public static void next() { command("POST", "/me/player/next"); }
    public static void previous() { command("POST", "/me/player/previous"); }
    /** Jump to a position (milliseconds) in the current track. */
    public static void seek(long positionMs) {
        long pos = Math.max(0, positionMs);
        holdStateUntilMs = System.currentTimeMillis() + 1500;
        State s = state;
        if (s != null) {
            // Update the local copy right away so the bar jumps instantly.
            state = new State(s.playing(), s.title(), s.artists(), s.volume(), pos, s.durationMs(),
                    s.albumUrl(), System.currentTimeMillis());
        }
        command("PUT", "/me/player/seek?position_ms=" + pos);
        EXEC.submit(() -> {
            try { Thread.sleep(1700); } catch (InterruptedException ignored) {}
            refreshState();
        });
    }

    public static void setVolume(int percent) {
        command("PUT", "/me/player/volume?volume_percent=" + Math.max(0, Math.min(100, percent)));
    }

    private static void openBrowser(String url) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
        } else if (os.contains("mac")) {
            new ProcessBuilder("open", url).start();
        } else {
            new ProcessBuilder("xdg-open", url).start();
        }
    }

    // ---------- helpers ----------
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static String encodeForm(Map<String, String> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        return sb.toString();
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> out = new HashMap<>();
        if (raw == null) return out;
        for (String part : raw.split("&")) {
            int i = part.indexOf('=');
            if (i > 0) out.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                    URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
        }
        return out;
    }
}
