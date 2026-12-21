package com.example.ipodplayer;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class IpodPlayerClient implements ClientModInitializer {
    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(IpodPlayerMod.MOD_ID, "main"));

    private static KeyMapping openKey;
    private static int hudTicks = 0;

    @Override
    public void onInitializeClient() {
        SpotifyClient.loadConfig();

        // Right-click with the item to open the player screen (client-side only).
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() && stack.is(IpodPlayerMod.MUSIC_PLAYER)) {
                Minecraft.getInstance().gui.setScreen(new IpodScreen());
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        // Keybind (default M, rebindable in Options > Controls > Key Binds).
        // Only opens the player if the item is somewhere in the player's inventory.
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ipodplayer.open",
                InputConstants.KEY_M,
                CATEGORY));

        HudOverlay.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            // While the player carries the item, keep Spotify's state fresh (for the HUD and the music mute).
            HudOverlay.carrying = client.player != null && hasPlayer(client.player);
            boolean muteOn = SpotifyClient.isMuteGameMusicEnabled();
            boolean polling = HudOverlay.carrying && SpotifyClient.isLoggedIn()
                    && (SpotifyClient.isHudEnabled() || muteOn);
            if (polling) {
                if (hudTicks++ % 80 == 0) SpotifyClient.refreshState();
                SpotifyClient.State st = SpotifyClient.getState();
                if (st != null) AlbumArt.request(st.albumUrl());

                // Spotify is playing (and the data is recent): silence Minecraft's background music.
                // When Spotify pauses or stops, we simply stop interfering and the game music returns by itself.
                if (muteOn && st != null && st.playing()
                        && System.currentTimeMillis() - st.fetchedAtMs() < 15_000) {
                    client.getMusicManager().stopPlaying();
                }
            }

            while (openKey.consumeClick()) {
                if (client.player != null && hasPlayer(client.player)) {
                    client.gui.setScreen(new IpodScreen());
                }
            }
        });
    }

    private static boolean hasPlayer(Player player) {
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(IpodPlayerMod.MUSIC_PLAYER)) return true;
        }
        return false;
    }
}
