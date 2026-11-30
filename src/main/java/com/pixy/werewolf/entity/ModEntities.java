package com.pixy.werewolf.entity;

import com.pixy.werewolf.PixyWerewolf;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;

public final class ModEntities {
    public static final EntityType<WerewolfBeastEntity> BEAST = build(
            "werewolf_beast",
            EntityType.Builder.create(WerewolfBeastEntity::new, SpawnGroup.MONSTER)
                    .dimensions(1.6f, 1.6f).maxTrackingRange(10));

    public static final EntityType<WerewolfBodyEntity> BODY = build(
            "werewolf_body",
            EntityType.Builder.create(WerewolfBodyEntity::new, SpawnGroup.MISC)
                    .dimensions(0.6f, 1.8f).maxTrackingRange(10).trackingTickInterval(1));

    private static <T extends net.minecraft.entity.Entity> EntityType<T> build(String name, EntityType.Builder<T> b) {
        Identifier id = PixyWerewolf.id(name);
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id);
        return Registry.register(Registries.ENTITY_TYPE, id, b.build(key));
    }

    public static void register() {
        FabricDefaultAttributeRegistry.register(BEAST, WerewolfBeastEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(BODY, WerewolfBodyEntity.createAttributes());
    }

    private ModEntities() {}
}
