package com.pixy.werewolf.entity;

import com.pixy.werewolf.Compat;
import com.pixy.werewolf.config.PixyConfig;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.Goal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * Four-legged hunting beast summoned by the Summoning Domain.
 * All targeting is server-side. The summoner is never a valid target, regardless of game mode.
 * The entity is never saved to disk, so it can not linger in the world after a restart.
 */
public class WerewolfBeastEntity extends PathAwareEntity {
    private @Nullable UUID ownerUuid;
    private Vec3d domainCenter = Vec3d.ZERO;
    private double domainRadius = 50;
    private int lifetimeTicks = 1200;

    public WerewolfBeastEntity(EntityType<? extends WerewolfBeastEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 0;
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        PixyConfig c = PixyConfig.INSTANCE;
        return MobEntity.createMobAttributes()
                .add(EntityAttributes.MAX_HEALTH, c.beastMaxHealth)
                .add(EntityAttributes.MOVEMENT_SPEED, c.beastMoveSpeed)
                .add(EntityAttributes.ATTACK_DAMAGE, c.beastAttackDamage)
                .add(EntityAttributes.FOLLOW_RANGE, 64.0)
                .add(EntityAttributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    // ---------- setup (called by AbilityManager before spawning) ----------
    public void configure(UUID owner, Vec3d center, double radius, int lifetimeTicks) {
        this.ownerUuid = owner;
        this.domainCenter = center;
        this.domainRadius = radius;
        this.lifetimeTicks = lifetimeTicks;
    }

    public @Nullable UUID getOwnerUuid() { return ownerUuid; }

    // ---------- AI ----------
    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(1, new MeleeAttackGoal(this, 1.3, true));
        this.goalSelector.add(2, new PatrolGoal(this));
        this.goalSelector.add(3, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f));
        this.goalSelector.add(4, new LookAroundGoal(this));
        this.targetSelector.add(1, new HuntPlayerGoal(this));
    }

    /** Server-side eligibility rule used by every targeting path. */
    public boolean isEligibleTarget(@Nullable Entity e) {
        if (!(e instanceof ServerPlayerEntity p)) return false;
        if (!p.isAlive() || p.isRemoved()) return false;
        if (ownerUuid != null && ownerUuid.equals(p.getUuid())) return false; // never the summoner
        if (p.isCreative() || p.isSpectator()) return false;
        if (p.interactionManager.getGameMode() != GameMode.SURVIVAL) return false;
        return p.squaredDistanceTo(domainCenter) <= (domainRadius + 8) * (domainRadius + 8);
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && !isEligibleTarget(target)) target = null;
        super.setTarget(target);
    }

    @Override
    public boolean canTarget(LivingEntity target) {
        return isEligibleTarget(target) && super.canTarget(target);
    }

    @Override
    public boolean tryAttack(ServerWorld world, Entity target) {
        if (!isEligibleTarget(target)) return false;
        return super.tryAttack(world, target);
    }

    // ---------- lifecycle ----------
    @Override
    public void tick() {
        super.tick();
        if (!Compat.isClient(this) && this.age >= lifetimeTicks) {
            ServerWorld sw = Compat.serverWorld(this);
            sw.spawnParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 0.8, getZ(), 25, 0.5, 0.6, 0.5, 0.02);
            sw.playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_ZOMBIE_VILLAGER_CURE,
                    net.minecraft.sound.SoundCategory.HOSTILE, 0.8f, 0.6f);
            this.discard();
        }
    }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }

    @Override protected @Nullable SoundEvent getAmbientSound() { return SoundEvents.ENTITY_RAVAGER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.ENTITY_RAVAGER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENTITY_RAVAGER_DEATH; }

    // ---------- goals ----------
    /** Finds the nearest eligible survival player inside the domain; prefers the sibling's target. */
    private static final class HuntPlayerGoal extends Goal {
        private final WerewolfBeastEntity beast;
        private @Nullable ServerPlayerEntity found;

        HuntPlayerGoal(WerewolfBeastEntity beast) {
            this.beast = beast;
            this.setControls(EnumSet.of(Control.TARGET));
        }

        @Override
        public boolean canStart() {
            if (beast.age % 10 != 0) return false; // throttled scan
            ServerWorld world = Compat.serverWorld(beast);
            double r = beast.domainRadius + 8;
            Box box = Box.of(beast.domainCenter, r * 2, r * 2, r * 2);

            // coordinate with the other beast(s) of the same summoner
            List<WerewolfBeastEntity> siblings = world.getEntitiesByClass(WerewolfBeastEntity.class, box,
                    b -> b != beast && b.isAlive() && beast.ownerUuid != null && beast.ownerUuid.equals(b.ownerUuid));
            for (WerewolfBeastEntity s : siblings) {
                LivingEntity t = s.getTarget();
                if (t instanceof ServerPlayerEntity sp && beast.isEligibleTarget(sp)) {
                    found = sp;
                    return true;
                }
            }

            List<ServerPlayerEntity> players = world.getEntitiesByClass(ServerPlayerEntity.class, box, beast::isEligibleTarget);
            ServerPlayerEntity best = null;
            double bestD = Double.MAX_VALUE;
            for (ServerPlayerEntity p : players) {
                double d = p.squaredDistanceTo(beast);
                if (d < bestD) { bestD = d; best = p; }
            }
            found = best;
            return best != null;
        }

        @Override public boolean shouldContinue() {
            LivingEntity t = beast.getTarget();
            return t != null && beast.isEligibleTarget(t);
        }

        @Override public void start() { beast.setTarget(found); }
        @Override public void stop() { if (beast.getTarget() != null && !beast.isEligibleTarget(beast.getTarget())) beast.setTarget(null); }
    }

    /** With no target: stay near the summoner, otherwise roam around the domain centre. */
    private static final class PatrolGoal extends Goal {
        private final WerewolfBeastEntity beast;
        private int cooldown;

        PatrolGoal(WerewolfBeastEntity beast) {
            this.beast = beast;
            this.setControls(EnumSet.of(Control.MOVE));
        }

        @Override public boolean canStart() { return beast.getTarget() == null; }
        @Override public boolean shouldContinue() { return beast.getTarget() == null; }

        @Override
        public void tick() {
            if (--cooldown > 0) return;
            cooldown = 40 + beast.getRandom().nextInt(40);
            World world = Compat.world(beast);
            PlayerEntity owner = beast.ownerUuid == null ? null : world.getPlayerByUuid(beast.ownerUuid);
            double speed = 1.0;
            if (owner != null && owner.squaredDistanceTo(beast) < 64 * 64) {
                if (owner.squaredDistanceTo(beast) > 8 * 8) {
                    beast.getNavigation().startMovingTo(owner.getX() + rnd(3), owner.getY(), owner.getZ() + rnd(3), 1.2);
                } else if (beast.getRandom().nextInt(3) == 0) {
                    beast.getNavigation().startMovingTo(owner.getX() + rnd(6), owner.getY(), owner.getZ() + rnd(6), speed);
                }
            } else {
                Vec3d c = beast.domainCenter;
                beast.getNavigation().startMovingTo(c.x + rnd(10), c.y, c.z + rnd(10), speed);
            }
        }

        private double rnd(double range) { return (beast.getRandom().nextDouble() - 0.5) * 2 * range; }
    }
}
