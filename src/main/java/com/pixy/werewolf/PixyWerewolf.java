package com.pixy.werewolf;

import com.pixy.werewolf.ability.AbilityManager;
import com.pixy.werewolf.command.PixyCommand;
import com.pixy.werewolf.config.PixyConfig;
import com.pixy.werewolf.entity.ModEntities;
import com.pixy.werewolf.network.ModNetworking;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PixyWerewolf implements ModInitializer {
    public static final String MOD_ID = "pixywerewolf";
    public static final Logger LOGGER = LoggerFactory.getLogger("PixyWerewolf");

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        PixyConfig.load();
        ModEntities.register();
        ModNetworking.registerCommon();
        AbilityManager.register();
        PixyCommand.register();
        LOGGER.info("PIXY WEREWOLF loaded");
    }
}
