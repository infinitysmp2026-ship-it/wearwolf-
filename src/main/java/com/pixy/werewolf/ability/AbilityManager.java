package com.pixy.werewolf.ability;

import com.pixy.werewolf.Compat;
import com.pixy.werewolf.PixyWerewolf;
import com.pixy.werewolf.config.PixyConfig;
import com.pixy.werewolf.entity.ModEntities;
import com.pixy.werewolf.entity.WerewolfBeastEntity;
import com.pixy.werewolf.entity.WerewolfBodyEntity;
import com.pixy.werewolf.network.ModNetworking;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.Monster;
import net.minecraft.network.packet.s2c.play.EntityVelocityUpdateS2CPacket;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side brain of the mod: cooldowns, Summoning Domain instances, Werewolf transformations, super punch.
 * Everything is server-authoritative; the client only sends requests and renders results.
 */
public final class AbilityManager {
    private AbilityManager() {}

    private static final Identifier MOD_SPEED = PixyWerewolf.id("were_speed");
    private static final Identifier MOD_JUMP = PixyWerewolf.id("were_jump");
    private static final Identifier MOD_ATTACK = PixyWerewolf.id("were_attack");
    private static final Identifier MOD_STEP = PixyWerewolf.id("were_step");
    private static final Identifier MOD_FALL = PixyWerewolf.id("were_fall");

    private static long serverTicks = 0;
    private static final Map<UUID, Long> DOMAIN_CD = new HashMap<>();
    private static final Map<UUID, Long> TRANSFORM_CD = new HashMap<>();
    private static final Map<UUID, Long> PUNCH_CD = new HashMap<>();
    private static final Map<UUID, Domain> DOMAINS = new HashMap<>();
    private static final Map<UUID, Transform> TRANSFORMS = new HashMap<>();

    private static final class Domain {
        UUID owner;
        RegistryKey<World> dimension;
        Vec3d center;
        int radius;
        long endTick;
        final List<UUID> beasts = new ArrayList<>();
        final Set<UUID> notified = new HashSet<>();
    }

    private static final class Transform {
        UUID player;
        long animEndTick;
        long endTick;
        boolean applied;
        UUID bodyId;
    }

    // =====================================================================
    // Registration
    // =====================================================================
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(AbilityManager::tick);

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUuid();
            endDomain(server, id, false);
            endTransform(server, id, false);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (UUID id : new ArrayList<>(DOMAINS.keySet())) endDomain(server, id, false);
            for (UUID id : new ArrayList<>(TRANSFORMS.keySet())) endTransform(server, id, false);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            DOMAINS.clear(); TRANSFORMS.clear();
            DOMAIN_CD.clear(); TRANSFORM_CD.clear(); PUNCH_CD.clear();
            serverTicks = 0;
        });

        // dying removes the transformation
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity p) endTransform(Compat.serverWorld(p).getServer(), p.getUuid(), true);
        });
        ServerPlayerEvents.AFTER_RESPAWN.register((oldP, newP, alive) ->
                endTransform(Compat.serverWorld(newP).getServer(), newP.getUuid(), false));

        // changing dimension: body is re-created in the new world by the tick loop
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, dest) -> {
            Transform t = TRANSFORMS.get(player.getUuid());
            if (t != null && t.applied) removeBody(dest.getServer(), t);
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClient() || !(player instanceof ServerPlayerEntity sp)) return ActionResult.PASS;
            if (!TRANSFORMS.containsKey(sp.getUuid()) || !TRANSFORMS.get(sp.getUuid()).applied) return ActionResult.PASS;
            return superPunch(sp, entity) ? ActionResult.SUCCESS : ActionResult.PASS;
        });
    }

    public static boolean isTransformed(UUID id) { return TRANSFORMS.containsKey(id); }

    // =====================================================================
    // Tick
    // =====================================================================
    private static void tick(MinecraftServer server) {
        serverTicks++;
        if (!DOMAINS.isEmpty()) tickDomains(server);
        if (!TRANSFORMS.isEmpty()) tickTransforms(server);
    }

    private static boolean powersAllowed(MinecraftServer server) {
        return !server.isDedicated() || PixyConfig.INSTANCE.powersEnabledInMultiplayer;
    }

    private static long remaining(Map<UUID, Long> map, UUID id) {
        Long end = map.get(id);
        return end == null ? 0 : Math.max(0, end - serverTicks);
    }

    // =====================================================================
    // SUMMONING DOMAIN
    // =====================================================================
    public static boolean activateDomain(ServerPlayerEntity p, boolean ignoreCooldown) {
        PixyConfig cfg = PixyConfig.INSTANCE;
        ServerWorld world = Compat.serverWorld(p);
        MinecraftServer server = world.getServer();
        if (!powersAllowed(server)) { p.sendMessage(Text.literal("Werewolf powers are disabled on this server."), true); return false; }
        if (DOMAINS.containsKey(p.getUuid())) { p.sendMessage(Text.literal("Your domain is already active."), true); return false; }
        if (!ignoreCooldown) {
            long cd = remaining(DOMAIN_CD, p.getUuid());
            if (cd > 0) { p.sendMessage(Text.literal("Summoning Domain cooldown: " + (cd / 20 + 1) + "s"), true); return false; }
        }

        Domain d = new Domain();
        d.owner = p.getUuid();
        d.dimension = world.getRegistryKey();
        d.center = Compat.pos(p);
        d.radius = cfg.domainRadius;
        d.endTick = serverTicks + cfg.domainDurationSeconds * 20L;
        DOMAINS.put(d.owner, d);
        DOMAIN_CD.put(d.owner, serverTicks + cfg.summonCooldownSeconds * 20L);

        // effects + sound
        play(world, d.center, SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.HOSTILE, 2.0f, 0.5f);
        play(world, d.center, SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 1.5f, 0.6f);
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, d.center.x, d.center.y + 0.5, d.center.z, 60, 2.5, 0.8, 2.5, 0.05);
        world.spawnParticles(new DustParticleEffect(0xB00000, 1.4f), d.center.x, d.center.y + 1.0, d.center.z, 40, 2.0, 1.0, 2.0, 0.0);
        notifyPlayers(world, d);

        // exactly cfg.beastCount beasts
        for (int i = 0; i < cfg.beastCount; i++) {
            WerewolfBeastEntity beast = new WerewolfBeastEntity(ModEntities.BEAST, world);
            double ang = (Math.PI * 2 / cfg.beastCount) * i + world.random.nextDouble() * 0.5;
            Vec3d pos = findSafePos(world, p.getX() + Math.cos(ang) * 4, p.getY(), p.getZ() + Math.sin(ang) * 4, p);
            beast.setPosition(pos.x, pos.y, pos.z);
            beast.setYaw(world.random.nextFloat() * 360f);
            beast.configure(d.owner, d.center, d.radius, cfg.beastLifetimeSeconds * 20);
            if (world.spawnEntity(beast)) d.beasts.add(beast.getUuid());
            world.spawnParticles(new DustParticleEffect(0xB00000, 1.5f), pos.x, pos.y + 1, pos.z, 25, 0.6, 0.8, 0.6, 0.0);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, pos.x, pos.y + 0.5, pos.z, 15, 0.5, 0.5, 0.5, 0.03);
        }
        play(world, d.center, SoundEvents.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 2.0f, 0.7f);
        return true;
    }

    private static Vec3d findSafePos(ServerWorld world, double x, double y, double z, ServerPlayerEntity fallback) {
        BlockPos.Mutable m = new BlockPos.Mutable();
        for (int dy = 3; dy >= -5; dy--) {
            m.set(MathHelper.floor(x), MathHelper.floor(y) + dy, MathHelper.floor(z));
            BlockPos below = m.down();
            if (world.getBlockState(below).isSolidBlock(world, below)
                    && world.getBlockState(m).getCollisionShape(world, m).isEmpty()
                    && world.getBlockState(m.up()).getCollisionShape(world, m.up()).isEmpty()
                    && world.getBlockState(m.up(2)).getCollisionShape(world, m.up(2)).isEmpty()) {
                return new Vec3d(m.getX() + 0.5, m.getY(), m.getZ() + 0.5);
            }
        }
        return Compat.pos(fallback);
    }

    private static void notifyPlayers(ServerWorld world, Domain d) {
        int remaining = (int) Math.max(1, d.endTick - serverTicks);
        double range = d.radius + 16;
        for (ServerPlayerEntity sp : world.getPlayers()) {
            if (d.notified.contains(sp.getUuid())) continue;
            if (sp.squaredDistanceTo(d.center) <= range * range) {
                d.notified.add(sp.getUuid());
                ServerPlayNetworking.send(sp, new ModNetworking.DomainS2C(d.center.x, d.center.y, d.center.z, d.radius, remaining));
            }
        }
    }

    private static void tickDomains(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Domain>> it = DOMAINS.entrySet().iterator();
        List<UUID> expired = new ArrayList<>();
        while (it.hasNext()) {
            Domain d = it.next().getValue();
            ServerWorld world = server.getWorld(d.dimension);
            if (world == null || serverTicks >= d.endTick) { expired.add(d.owner); continue; }
            if (serverTicks % 20 == 0) {
                notifyPlayers(world, d); // players who walk into the domain later
                world.spawnParticles(ParticleTypes.LARGE_SMOKE, d.center.x, d.center.y + 1, d.center.z, 6, 1.5, 0.5, 1.5, 0.02);
            }
        }
        for (UUID id : expired) endDomain(server, id, true);
    }

    private static void endDomain(MinecraftServer server, UUID owner, boolean natural) {
        Domain d = DOMAINS.remove(owner);
        if (d == null) return;
        // tell clients to drop the visual effect
        for (UUID u : d.notified) {
            ServerPlayerEntity sp = server.getPlayerManager().getPlayer(u);
            if (sp != null) ServerPlayNetworking.send(sp, new ModNetworking.DomainS2C(d.center.x, d.center.y, d.center.z, d.radius, 0));
        }
        ServerWorld world = server.getWorld(d.dimension);
        if (world != null && natural) play(world, d.center, SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, SoundCategory.HOSTILE, 1.5f, 0.5f);
        // beasts live for their own lifetime unless the summoner left
        if (!natural && world != null) {
            for (UUID b : d.beasts) {
                Entity e = world.getEntity(b);
                if (e != null) e.discard();
            }
        }
    }

    // =====================================================================
    // WEREWOLF TRANSFORMATION
    // =====================================================================
    public static boolean toggleTransform(ServerPlayerEntity p, boolean ignoreCooldown) {
        if (TRANSFORMS.containsKey(p.getUuid())) {
            endTransform(Compat.serverWorld(p).getServer(), p.getUuid(), true);
            return true;
        }
        return startTransform(p, ignoreCooldown);
    }

    public static boolean startTransform(ServerPlayerEntity p, boolean ignoreCooldown) {
        PixyConfig cfg = PixyConfig.INSTANCE;
        ServerWorld world = Compat.serverWorld(p);
        if (!powersAllowed(world.getServer())) { p.sendMessage(Text.literal("Werewolf powers are disabled on this server."), true); return false; }
        if (TRANSFORMS.containsKey(p.getUuid())) return false;
        if (p.isSpectator()) return false;
        if (!ignoreCooldown) {
            long cd = remaining(TRANSFORM_CD, p.getUuid());
            if (cd > 0) { p.sendMessage(Text.literal("Transformation cooldown: " + (cd / 20 + 1) + "s"), true); return false; }
        }
        Transform t = new Transform();
        t.player = p.getUuid();
        t.animEndTick = serverTicks + cfg.transformAnimationTicks;
        t.endTick = t.animEndTick + cfg.transformDurationSeconds * 20L;
        TRANSFORMS.put(t.player, t);

        play(world, Compat.pos(p), SoundEvents.ENTITY_WARDEN_ROAR, SoundCategory.PLAYERS, 1.5f, 0.8f);
        if (cfg.transformAnimationTicks > 0) {
            // the player is held still while the transformation plays
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, cfg.transformAnimationTicks + 2, 6, true, false, false));
            ServerPlayNetworking.send(p, new ModNetworking.ShakeS2C(cfg.transformAnimationTicks, 0.5f));
        } else {
            applyTransform(p, t);
        }
        return true;
    }

    private static void tickTransforms(MinecraftServer server) {
        PixyConfig cfg = PixyConfig.INSTANCE;
        List<UUID> toEnd = new ArrayList<>();
        for (Transform t : TRANSFORMS.values()) {
            ServerPlayerEntity p = server.getPlayerManager().getPlayer(t.player);
            if (p == null || !p.isAlive()) { toEnd.add(t.player); continue; }
            ServerWorld world = Compat.serverWorld(p);

            if (!t.applied) {
                // --- transformation animation: spiralling smoke and red energy ---
                long left = t.animEndTick - serverTicks;
                double age = (cfg.transformAnimationTicks - left);
                double r = Math.max(0.3, 1.6 - age * 0.04);
                for (int k = 0; k < 2; k++) {
                    double a = age * 0.55 + k * Math.PI;
                    double h = (age % 20) * 0.1;
                    world.spawnParticles(ParticleTypes.LARGE_SMOKE, p.getX() + Math.cos(a) * r, p.getY() + h, p.getZ() + Math.sin(a) * r, 1, 0, 0.02, 0, 0.0);
                    world.spawnParticles(new DustParticleEffect(0x6A0DAD, 1.0f), p.getX() + Math.cos(a + 1) * r, p.getY() + h + 0.3, p.getZ() + Math.sin(a + 1) * r, 1, 0, 0, 0, 0);
                }
                if (serverTicks % 6 == 0) world.spawnParticles(ParticleTypes.SQUID_INK, p.getX(), p.getY() + 1, p.getZ(), 4, 0.4, 0.7, 0.4, 0.01);
                if (serverTicks >= t.animEndTick) applyTransform(p, t);
                continue;
            }

            if (serverTicks >= t.endTick) { toEnd.add(t.player); continue; }

            if (serverTicks % 20 == 0) {
                refreshEffects(p);
                ensureBody(world, p, t);
            }
            if (serverTicks % 8 == 0) {
                world.spawnParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 2, 0.35, 0.7, 0.35, 0.01);
            }
        }
        for (UUID id : toEnd) endTransform(server, id, true);
    }

    private static void applyTransform(ServerPlayerEntity p, Transform t) {
        PixyConfig cfg = PixyConfig.INSTANCE;
        ServerWorld world = Compat.serverWorld(p);
        t.applied = true;
        addMod(p, EntityAttributes.MOVEMENT_SPEED, MOD_SPEED, cfg.transformSpeedBonus, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addMod(p, EntityAttributes.JUMP_STRENGTH, MOD_JUMP, cfg.transformJumpBonus, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addMod(p, EntityAttributes.ATTACK_DAMAGE, MOD_ATTACK, cfg.transformAttackBonus, EntityAttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addMod(p, EntityAttributes.STEP_HEIGHT, MOD_STEP, 0.5, EntityAttributeModifier.Operation.ADD_VALUE);
        addMod(p, EntityAttributes.SAFE_FALL_DISTANCE, MOD_FALL, 6.0, EntityAttributeModifier.Operation.ADD_VALUE);
        refreshEffects(p);
        ensureBody(world, p, t);

        play(world, Compat.pos(p), SoundEvents.ENTITY_RAVAGER_ROAR, SoundCategory.PLAYERS, 1.5f, 0.6f);
        world.spawnParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 40, 0.5, 0.9, 0.5, 0.08);
        world.spawnParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1, p.getZ(), 25, 0.5, 0.9, 0.5, 0.1);
        world.spawnParticles(new DustParticleEffect(0x6A0DAD, 1.5f), p.getX(), p.getY() + 1, p.getZ(), 30, 0.6, 1.0, 0.6, 0.0);
        p.sendMessage(Text.literal("You become the Werewolf."), true);
    }

    private static void addMod(ServerPlayerEntity p, RegistryEntry<EntityAttribute> attr, Identifier id, double v, EntityAttributeModifier.Operation op) {
        EntityAttributeInstance inst = p.getAttributeInstance(attr);
        if (inst == null) return;
        inst.removeModifier(id);
        inst.addTemporaryModifier(new EntityAttributeModifier(id, v, op)); // temporary = never saved to disk
    }

    private static void removeMod(ServerPlayerEntity p, RegistryEntry<EntityAttribute> attr, Identifier id) {
        EntityAttributeInstance inst = p.getAttributeInstance(attr);
        if (inst != null) inst.removeModifier(id);
    }

    private static void refreshEffects(ServerPlayerEntity p) {
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 60, 0, true, false, false));
        int amp = PixyConfig.INSTANCE.transformResistanceAmplifier;
        if (amp >= 0) p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, amp, true, false, false));
    }

    private static void ensureBody(ServerWorld world, ServerPlayerEntity p, Transform t) {
        if (t.bodyId != null) {
            Entity e = world.getEntity(t.bodyId);
            if (e != null && !e.isRemoved()) return;
        }
        WerewolfBodyEntity body = new WerewolfBodyEntity(ModEntities.BODY, world);
        body.setOwner(p);
        if (world.spawnEntity(body)) t.bodyId = body.getUuid();
    }

    private static void removeBody(MinecraftServer server, Transform t) {
        if (t.bodyId == null) return;
        for (ServerWorld w : server.getWorlds()) {
            Entity e = w.getEntity(t.bodyId);
            if (e != null) e.discard();
        }
        t.bodyId = null;
    }

    public static boolean endTransform(MinecraftServer server, UUID id, boolean notify) {
        Transform t = TRANSFORMS.remove(id);
        if (t == null) return false;
        removeBody(server, t);
        ServerPlayerEntity p = server.getPlayerManager().getPlayer(id);
        if (p != null) {
            removeMod(p, EntityAttributes.MOVEMENT_SPEED, MOD_SPEED);
            removeMod(p, EntityAttributes.JUMP_STRENGTH, MOD_JUMP);
            removeMod(p, EntityAttributes.ATTACK_DAMAGE, MOD_ATTACK);
            removeMod(p, EntityAttributes.STEP_HEIGHT, MOD_STEP);
            removeMod(p, EntityAttributes.SAFE_FALL_DISTANCE, MOD_FALL);
            p.removeStatusEffect(StatusEffects.INVISIBILITY);
            p.removeStatusEffect(StatusEffects.SLOWNESS);
            if (PixyConfig.INSTANCE.transformResistanceAmplifier >= 0) p.removeStatusEffect(StatusEffects.RESISTANCE);
            if (notify && t.applied) {
                ServerWorld w = Compat.serverWorld(p);
                play(w, Compat.pos(p), SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE, SoundCategory.PLAYERS, 1.5f, 0.7f);
                w.spawnParticles(ParticleTypes.LARGE_SMOKE, p.getX(), p.getY() + 1, p.getZ(), 30, 0.5, 0.9, 0.5, 0.05);
                w.spawnParticles(ParticleTypes.POOF, p.getX(), p.getY() + 1, p.getZ(), 20, 0.4, 0.9, 0.4, 0.08);
                p.sendMessage(Text.literal("You return to human form."), true);
            }
        }
        if (notify) TRANSFORM_CD.put(id, serverTicks + PixyConfig.INSTANCE.transformCooldownSeconds * 20L);
        return true;
    }

    // =====================================================================
    // SUPER PUNCH
    // =====================================================================
    private static boolean isValidPunchTarget(ServerPlayerEntity attacker, Entity e) {
        if (!(e instanceof LivingEntity le) || !le.isAlive() || e == attacker) return false;
        if (e instanceof WerewolfBodyEntity) return false;
        if (e instanceof ServerPlayerEntity sp) {
            return !sp.isCreative() && !sp.isSpectator();       // creative/spectator are immune to the super punch
        }
        return PixyConfig.INSTANCE.punchHitsHostileMobs && (e instanceof Monster || e instanceof WerewolfBeastEntity);
    }

    /** @return true if the super punch was applied (vanilla attack is then cancelled, so no double damage). */
    private static boolean superPunch(ServerPlayerEntity attacker, Entity target) {
        PixyConfig cfg = PixyConfig.INSTANCE;
        if (!isValidPunchTarget(attacker, target)) return false;
        long now = serverTicks;
        Long next = PUNCH_CD.get(attacker.getUuid());
        if (next != null && now < next) return false;                // on cooldown: normal vanilla hit
        PUNCH_CD.put(attacker.getUuid(), now + Math.max(1, Math.round(cfg.punchCooldownSeconds * 20)));

        ServerWorld world = Compat.serverWorld(attacker);
        LivingEntity victim = (LivingEntity) target;
        float base = (float) attacker.getAttributeValue(EntityAttributes.ATTACK_DAMAGE);
        float dmg = (float) (base * cfg.punchDamageMultiplier);
        boolean hurt = victim.damage(world, world.getDamageSources().playerAttack(attacker), dmg);
        if (!hurt) return true;

        // directional knockback from the attacker's facing direction
        float yawRad = attacker.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        victim.takeKnockback(cfg.punchKnockback, MathHelper.sin(yawRad), -MathHelper.cos(yawRad));
        victim.addVelocity(0, cfg.punchUpwardBoost, 0);
        victim.velocityModified = true;
        if (victim instanceof ServerPlayerEntity vp) {
            vp.networkHandler.sendPacket(new EntityVelocityUpdateS2CPacket(vp));
            ServerPlayNetworking.send(vp, new ModNetworking.ShakeS2C(8, 1.0f));
        }
        ServerPlayNetworking.send(attacker, new ModNetworking.ShakeS2C(4, 0.4f));

        // impact feedback + shockwave ring
        Vec3d at = Compat.pos(victim).add(0, victim.getHeight() * 0.6, 0);
        play(world, at, SoundEvents.ENTITY_WARDEN_ATTACK_IMPACT, SoundCategory.PLAYERS, 1.6f, 0.8f);
        play(world, at, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS, 1.2f, 0.6f);
        world.spawnParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        ParticleEffect ring = ParticleTypes.CLOUD;
        int points = 20;
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            double dx = Math.cos(a), dz = Math.sin(a);
            world.spawnParticles(ring, at.x + dx * 0.5, victim.getY() + 0.15, at.z + dz * 0.5, 0, dx, 0.02, dz, cfg.shockwaveRadius * 0.12);
        }
        world.spawnParticles(new DustParticleEffect(0x333344, 1.2f), at.x, at.y, at.z, 12, 0.4, 0.4, 0.4, 0);
        return true;
    }

    // =====================================================================
    // helpers
    // =====================================================================
    private static void play(ServerWorld world, Vec3d pos, SoundEvent ev, SoundCategory cat, float vol, float pitch) {
        world.playSound(null, pos.x, pos.y, pos.z, ev, cat, vol, pitch);
    }

    public static long domainCooldownLeft(UUID id) { return remaining(DOMAIN_CD, id); }
    public static boolean hasDomain(UUID id) { return DOMAINS.containsKey(id); }
}
