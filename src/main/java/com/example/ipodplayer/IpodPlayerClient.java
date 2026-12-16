package com.example.ipodplayer;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public class IpodPlayerClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SpotifyClient.loadConfig();
        // Right-click with the iPod to open the player screen (client-side only).
        UseItemCallback.EVENT.register((player, level, hand) -> {
            ItemStack stack = player.getItemInHand(hand);
            if (level.isClientSide() && stack.is(IpodPlayerMod.MUSIC_PLAYER)) {
                Minecraft.getInstance().gui.setScreen(new IpodScreen());
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }
}
