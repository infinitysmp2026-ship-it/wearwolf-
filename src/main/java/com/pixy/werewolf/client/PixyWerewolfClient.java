package com.pixy.werewolf.client;

import com.pixy.werewolf.PixyWerewolf;
import com.pixy.werewolf.client.render.BeastModel;
import com.pixy.werewolf.client.render.BeastRenderer;
import com.pixy.werewolf.client.render.WerewolfBodyRenderer;
import com.pixy.werewolf.client.render.WerewolfModel;
import com.pixy.werewolf.entity.ModEntities;
import com.pixy.werewolf.network.ModNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

public class PixyWerewolfClient implements ClientModInitializer {
    private static KeyBinding summonKey;
    private static KeyBinding transformKey;

    @Override
    public void onInitializeClient() {
        // --- keybinds (configurable in Options > Controls > PIXY WEREWOLF) ---
        KeyBinding.Category category = KeyBinding.Category.create(PixyWerewolf.id("main"));
        summonKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.pixywerewolf.summon", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, category));
        transformKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.pixywerewolf.transform", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (summonKey.wasPressed()) {
                if (client.player != null) ClientPlayNetworking.send(new ModNetworking.ActionC2S(0));
            }
            while (transformKey.wasPressed()) {
                if (client.player != null) ClientPlayNetworking.send(new ModNetworking.ActionC2S(1));
            }
            DomainClient.tick(client);
            ShakeClient.tick(client);
        });

        // --- entity models + renderers ---
        EntityModelLayerRegistry.registerModelLayer(BeastModel.LAYER, BeastModel::getTexturedModelData);
        EntityModelLayerRegistry.registerModelLayer(WerewolfModel.LAYER, WerewolfModel::getTexturedModelData);
        EntityRendererRegistry.register(ModEntities.BEAST, (EntityRendererFactory.Context ctx) -> new BeastRenderer(ctx));
        EntityRendererRegistry.register(ModEntities.BODY, (EntityRendererFactory.Context ctx) -> new WerewolfBodyRenderer(ctx));

        // --- server -> client effects ---
        ClientPlayNetworking.registerGlobalReceiver(ModNetworking.DomainS2C.ID, (payload, context) -> DomainClient.apply(payload));
        ClientPlayNetworking.registerGlobalReceiver(ModNetworking.ShakeS2C.ID,
                (payload, context) -> ShakeClient.start(payload.ticks(), payload.intensity()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { DomainClient.clear(); ShakeClient.clear(); });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> DomainClient.renderOverlay(drawContext));
    }
}
