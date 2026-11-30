package com.pixy.werewolf.entity;

import com.pixy.werewolf.Compat;
import com.pixy.werewolf.ability.AbilityManager;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * The visible Werewolf body of a transformed player.
 * It is a real server-side entity that mirrors the owner's position/rotation every tick, so vanilla entity
 * tracking synchronises it to every nearby player. The player themself is made invisible while it exists.
 * It can not be hit, pushed, saved or damaged.
 */
public class WerewolfBodyEntity extends PathAwareEntity {
    public static final TrackedData<Integer> OWNER_ID = DataTracker.registerData(WerewolfBodyEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private UUID ownerUuid;
    private boolean wasSwinging;

    public WerewolfBodyEntity(EntityType<? extends WerewolfBodyEntity> type, World world) {
        super(type, world);
        this.setInvulnerable(true);
        this.setNoGravity(true);
        this.noClip = true;
        this.setAiDisabled(true);
        this.setPersistent();
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes().add(EntityAttributes.MAX_HEALTH, 20.0);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(OWNER_ID, -1);
    }

    public void setOwner(ServerPlayerEntity owner) {
        this.ownerUuid = owner.getUuid();
        this.dataTracker.set(OWNER_ID, owner.getId());
        syncTo(owner);
    }

    /** Entity id of the owning player (valid on both sides). */
    public int getOwnerEntityId() { return this.dataTracker.get(OWNER_ID); }

    private void syncTo(ServerPlayerEntity owner) {
        this.setPosition(owner.getX(), owner.getY(), owner.getZ());
        this.setYaw(owner.getYaw());
        this.setPitch(owner.getPitch());
        this.setBodyYaw(owner.getBodyYaw());
        this.setHeadYaw(owner.getHeadYaw());
        this.setOnGround(owner.isOnGround());
    }

    @Override
    public void tick() {
        super.tick();
        if (Compat.isClient(this)) return;
        ServerWorld world = Compat.serverWorld(this);
        if (ownerUuid == null || !AbilityManager.isTransformed(ownerUuid)) { discard(); return; }
        if (!(world.getPlayerByUuid(ownerUuid) instanceof ServerPlayerEntity owner) || owner.isRemoved()) { discard(); return; }
        syncTo(owner);
        boolean swinging = owner.handSwinging;
        if (swinging && !wasSwinging) this.swingHand(Hand.MAIN_HAND);
        wasSwinging = swinging;
    }

    @Override public boolean isPushable() { return false; }
    @Override public boolean canHit() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean shouldSave() { return false; }
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
}
