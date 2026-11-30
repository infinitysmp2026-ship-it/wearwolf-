package com.pixy.werewolf.client;

import com.pixy.werewolf.network.ModNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Client-side visuals of the Summoning Domain. Nothing here touches the world's blocks.
 * - a dark/grey screen "fog" overlay that fades in when the player is inside the domain radius
 * - a cheap expanding ring of smoke, plus a few smoke/red-ember particles near the camera (not across 50 blocks)
 */
public final class DomainClient {
    private static final int EXPAND_TICKS = 15;
    private static final int FADE_OUT_TICKS = 20;

    private static boolean active;
    private static ClientWorld world;
    private static Vec3d center = Vec3d.ZERO;
    private static int radius;
    private static long clientTicks;
    private static long startTick;
    private static long endTick;

    private DomainClient() {}

    public static void apply(ModNetworking.DomainS2C p) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (p.durationTicks() <= 0) { active = false; return; }
        active = true;
        world = mc.world;
        center = new Vec3d(p.x(), p.y(), p.z());
        radius = p.radius();
        startTick = clientTicks;
        endTick = clientTicks + p.durationTicks();
    }

    public static void clear() { active = false; world = null; }

    private static float currentRadius() {
        float t = MathHelper.clamp((clientTicks - startTick) / (float) EXPAND_TICKS, 0f, 1f);
        float eased = 1f - (1f - t) * (1f - t);
        return radius * eased;
    }

    private static float fade() {
        long left = endTick - clientTicks;
        return MathHelper.clamp(left / (float) FADE_OUT_TICKS, 0f, 1f);
    }

    /** 0..1: how strongly the domain affects the local player right now. */
    private static float intensity(MinecraftClient mc) {
        if (!active || mc.player == null || mc.world != world) return 0f;
        double dist = new Vec3d(mc.player.getX(), mc.player.getY(), mc.player.getZ()).distanceTo(center);
        float r = currentRadius();
        float edge = MathHelper.clamp((r - (float) dist) / 6f, 0f, 1f);
        return edge * fade();
    }

    public static void tick(MinecraftClient client) {
        clientTicks++;
        if (!active) return;
        if (client.world != world || clientTicks >= endTick) { if (client.world != world || clientTicks > endTick) active = false; return; }
        if (client.player == null) return;
        var rnd = client.player.getRandom();
        var pm = client.particleManager;

        // expanding ring (24 points per tick, only points near the camera)
        long age = clientTicks - startTick;
        if (age <= EXPAND_TICKS) {
            float r = currentRadius();
            for (int i = 0; i < 24; i++) {
                double a = rnd.nextDouble() * Math.PI * 2;
                double x = center.x + Math.cos(a) * r, z = center.z + Math.sin(a) * r;
                if (client.player.squaredDistanceTo(x, client.player.getY(), z) > 48 * 48) continue;
                pm.addParticle(ParticleTypes.LARGE_SMOKE, x, client.player.getY() + rnd.nextDouble() * 3, z, 0, 0.02, 0);
            }
        }

        if (intensity(client) <= 0.05f) return;
        // ambient: a handful of particles around the player, ~every tick
        double px = client.player.getX(), py = client.player.getY(), pz = client.player.getZ();
        for (int i = 0; i < 4; i++) {
            pm.addParticle(ParticleTypes.SMOKE, px + (rnd.nextDouble() - 0.5) * 28, py + rnd.nextDouble() * 6, pz + (rnd.nextDouble() - 0.5) * 28,
                    (rnd.nextDouble() - 0.5) * 0.02, 0.01, (rnd.nextDouble() - 0.5) * 0.02);
        }
        if (clientTicks % 2 == 0) {
            pm.addParticle(ParticleTypes.LARGE_SMOKE, px + (rnd.nextDouble() - 0.5) * 24, py + rnd.nextDouble() * 3, pz + (rnd.nextDouble() - 0.5) * 24, 0, 0.01, 0);
        }
        if (clientTicks % 3 == 0) {
            pm.addParticle(new DustParticleEffect(0xAA0000, 0.8f), px + (rnd.nextDouble() - 0.5) * 20, py + rnd.nextDouble() * 4, pz + (rnd.nextDouble() - 0.5) * 20, 0, 0.03, 0);
        }
    }

    public static void renderOverlay(DrawContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        float k = intensity(mc);
        if (k <= 0.01f) return;
        int w = ctx.getScaledWindowWidth(), h = ctx.getScaledWindowHeight();
        ctx.fill(0, 0, w, h, argb(0.50f * k, 0, 0, 0));                  // darkness
        ctx.fill(0, 0, w, h, argb(0.16f * k, 45, 45, 52));               // grey haze
        ctx.fillGradient(0, 0, w, h / 3, argb(0.35f * k, 40, 0, 0), 0);  // faint red energy at the top
        ctx.fillGradient(0, h * 2 / 3, w, h, 0, argb(0.35f * k, 0, 0, 0)); // heavy dark at the bottom
    }

    private static int argb(float a, int r, int g, int b) {
        int ai = MathHelper.clamp((int) (a * 255f), 0, 255);
        return (ai << 24) | (r << 16) | (g << 8) | b;
    }
}
