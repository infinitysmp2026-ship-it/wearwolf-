package com.pixy.werewolf.client;

import net.minecraft.client.MinecraftClient;

/** Tiny camera shake: jitters the local player's view for a few ticks. */
public final class ShakeClient {
    private static int ticks;
    private static float intensity;

    private ShakeClient() {}

    public static void start(int t, float i) {
        if (t > ticks || i > intensity) { ticks = Math.max(ticks, t); intensity = Math.max(intensity, i); }
    }

    public static void clear() { ticks = 0; intensity = 0; }

    public static void tick(MinecraftClient client) {
        if (ticks <= 0 || client.player == null) { intensity = 0; return; }
        float s = intensity * Math.min(1f, ticks / 4f);
        client.player.setYaw(client.player.getYaw() + (client.player.getRandom().nextFloat() - 0.5f) * 2f * s);
        client.player.setPitch(client.player.getPitch() + (client.player.getRandom().nextFloat() - 0.5f) * 2f * s * 0.7f);
        ticks--;
    }
}
