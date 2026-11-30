package com.pixy.werewolf;

import net.minecraft.entity.Entity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/**
 * Single place for Minecraft calls whose names changed between versions.
 * If a Yarn rename breaks compilation, fix it here only.
 */
public final class Compat {
    private Compat() {}

    public static World world(Entity e) {
        return e.getEntityWorld(); // Entity#getWorld was renamed to getEntityWorld in 1.21.9
    }

    public static Vec3d pos(Entity e) {
        return new Vec3d(e.getX(), e.getY(), e.getZ());
    }

    public static boolean isClient(Entity e) {
        return world(e).isClient();
    }

    public static ServerWorld serverWorld(Entity e) {
        return (ServerWorld) world(e);
    }
}
