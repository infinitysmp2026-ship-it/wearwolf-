package com.pixy.werewolf.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import com.pixy.werewolf.Compat;
import com.pixy.werewolf.ability.AbilityManager;
import com.pixy.werewolf.config.PixyConfig;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.function.Predicate;

/**
 * /pixywerewolf summon | transform | untransform | reload
 * Permission: the same requirement as vanilla /gamemode (operators / game masters, command blocks, console).
 * This copies vanilla's own requirement predicate, so it keeps working across the 1.21.11 permission rework.
 */
public final class PixyCommand {
    private PixyCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            Predicate<ServerCommandSource> perm = requirement(dispatcher);
            dispatcher.register(CommandManager.literal("pixywerewolf").requires(perm)
                    .then(CommandManager.literal("summon").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        return AbilityManager.activateDomain(p, true) ? 1 : 0;
                    }))
                    .then(CommandManager.literal("transform").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        return AbilityManager.startTransform(p, true) ? 1 : 0;
                    }))
                    .then(CommandManager.literal("untransform").executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        return AbilityManager.endTransform(Compat.serverWorld(p).getServer(), p.getUuid(), true) ? 1 : 0;
                    }))
                    .then(CommandManager.literal("reload").executes(ctx -> {
                        PixyConfig.load();
                        ctx.getSource().sendFeedback(() -> Text.literal("PIXY WEREWOLF config reloaded."), true);
                        return 1;
                    })));
        });
    }

    private static Predicate<ServerCommandSource> requirement(CommandDispatcher<ServerCommandSource> dispatcher) {
        CommandNode<ServerCommandSource> gm = dispatcher.getRoot().getChild("gamemode");
        if (gm != null) return gm.getRequirement();
        return source -> source.getEntity() == null; // fallback: console / command blocks only
    }
}
