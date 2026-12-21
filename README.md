# Redstone Player

A Fabric mod for Minecraft that adds a craftable **Redstone Player**. Right-click it to open an in-game Spotify remote: see what's playing, play/pause, skip tracks and adjust the volume without leaving the game.

> **Note:** This mod is a *remote control*. Audio plays from your Spotify app (on your PC, phone or speaker), not through Minecraft's sound engine. Spotify does not allow third-party apps to stream its audio.

## Features

- Craftable Redstone Player item with its own texture
- In-game player screen with now playing (title, artist, time) and playback controls
- Previous / play-pause / next and volume up/down
- Secure Spotify login (PKCE), so no password or client secret is stored
- Client-side only: works on any server, and nothing needs to be installed on it

## Requirements

| Requirement | Version |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | 0.20.1 or newer |
| Fabric API | Matching 26.3 |
| Java | 25 |
| Spotify | **Premium** account |

Spotify Premium is required because Spotify only allows playback control through its Web API for Premium accounts.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft 26.3.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api) for 26.3.
3. Download the latest `.jar` from the [Releases](../../releases) page. If it came as a `.zip`, unzip it first.
4. Put both `.jar` files in your `.minecraft/mods` folder.
5. Launch Minecraft using the Fabric 26.3 profile.

## Spotify setup (one time)

Each player uses their own free Spotify Developer app, so no shared keys are involved.

1. Go to the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) and log in.
2. Click **Create app**. Any name and description work.
3. Set the **Redirect URI** to exactly:
   ```
   http://127.0.0.1:5500/callback
   ```
4. Under "Which API/SDKs are you planning to use?", select **Web API**, then save.
5. Open the app's settings and copy the **Client ID**.
6. In Minecraft, right-click the Redstone Player, paste the Client ID, and click **Save**.
7. Click **Log in with Spotify**. Your browser opens; approve access, then return to the game.

Your login is saved in `.minecraft/config/ipodplayer.json`, so you only need to do this once. Click **Log out** on the Redstone Player screen to remove it.

## Usage

1. Open Spotify on any device and start playing something. The mod controls an active Spotify player, so one must be running.
2. Hold the Redstone Player and **right-click** to open the screen, or press the key bind while the Redstone Player is in your inventory (Defaulted to M)
3. Use the buttons to play/pause, skip, and change the volume.

## Crafting

Also available in the **Tools & Utilities** creative tab.

| | | |
| --- | --- | --- |
| Iron Ingot | Glass Pane | Iron Ingot |
| Iron Ingot | Note Block | Iron Ingot |
| Iron Ingot | Redstone | Iron Ingot |

## Troubleshooting

- **"No active device" or "Nothing playing":** open Spotify on a device and press play once, then try again.
- **"Spotify Premium is required for controls":** playback control needs a Premium account.
- **Login fails or the browser shows an error:** make sure the Redirect URI in your Spotify app is exactly `http://127.0.0.1:5500/callback`, and that nothing else on your PC is using port 5500.
- **Browser doesn't open:** open the Spotify authorization page manually, or check the game log for errors.
- **Game crashes on launch:** check that you have Java 25, Fabric API for 26.3, and Fabric Loader 0.20.1 or newer.

## Building from source

Requires JDK 25.

```
git clone https://github.com/imthesmokey/Minecraft-RedstonePlayer-Mod.git
cd Minecraft-RedstonePlayer-Mod
./gradlew build
```

On Windows, use `gradlew build`. The built jar is in `build/libs/` (use the one without `-sources` in its name).

## Disclaimer

This project is not affiliated with, endorsed by, or sponsored by Spotify or Mojang. It uses the official Spotify Web API and does not play, download or redistribute any music.

## License

Released under the [MIT License](LICENSE).
