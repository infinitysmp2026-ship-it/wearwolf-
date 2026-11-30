package com.pixy.werewolf.network;

import com.pixy.werewolf.PixyWerewolf;
import com.pixy.werewolf.ability.AbilityManager;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public final class ModNetworking {
    private ModNetworking() {}

    /** Client -> server: 0 = summoning domain, 1 = toggle transformation. */
    public record ActionC2S(int action) implements CustomPayload {
        public static final Id<ActionC2S> ID = new Id<>(PixyWerewolf.id("action"));
        public static final PacketCodec<RegistryByteBuf, ActionC2S> CODEC =
                PacketCodec.tuple(PacketCodecs.VAR_INT, ActionC2S::action, ActionC2S::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: a domain is active (durationTicks > 0) or ended (durationTicks == 0). */
    public record DomainS2C(double x, double y, double z, int radius, int durationTicks) implements CustomPayload {
        public static final Id<DomainS2C> ID = new Id<>(PixyWerewolf.id("domain"));
        public static final PacketCodec<RegistryByteBuf, DomainS2C> CODEC = PacketCodec.tuple(
                PacketCodecs.DOUBLE, DomainS2C::x,
                PacketCodecs.DOUBLE, DomainS2C::y,
                PacketCodecs.DOUBLE, DomainS2C::z,
                PacketCodecs.VAR_INT, DomainS2C::radius,
                PacketCodecs.VAR_INT, DomainS2C::durationTicks,
                DomainS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    /** Server -> client: short camera shake. */
    public record ShakeS2C(int ticks, float intensity) implements CustomPayload {
        public static final Id<ShakeS2C> ID = new Id<>(PixyWerewolf.id("shake"));
        public static final PacketCodec<RegistryByteBuf, ShakeS2C> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_INT, ShakeS2C::ticks,
                PacketCodecs.FLOAT, ShakeS2C::intensity,
                ShakeS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public static void registerCommon() {
        PayloadTypeRegistry.playC2S().register(ActionC2S.ID, ActionC2S.CODEC);
        PayloadTypeRegistry.playS2C().register(DomainS2C.ID, DomainS2C.CODEC);
        PayloadTypeRegistry.playS2C().register(ShakeS2C.ID, ShakeS2C.CODEC);

        // Server-authoritative: the client only *requests*; every rule is checked in AbilityManager.
        ServerPlayNetworking.registerGlobalReceiver(ActionC2S.ID, (payload, context) -> {
            var player = context.player();
            switch (payload.action()) {
                case 0 -> AbilityManager.activateDomain(player, false);
                case 1 -> AbilityManager.toggleTransform(player, false);
                default -> { }
            }
        });
    }
}
