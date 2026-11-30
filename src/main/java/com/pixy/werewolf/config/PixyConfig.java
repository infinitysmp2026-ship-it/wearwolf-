package com.pixy.werewolf.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.pixy.werewolf.PixyWerewolf;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** JSON config stored in config/pixywerewolf.json. All values are validated/clamped on load. */
public final class PixyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("pixywerewolf.json");

    /** The live config instance. Never null. */
    public static PixyConfig INSTANCE = new PixyConfig();

    // ---- Summoning Domain ----
    public int domainRadius = 50;
    public int domainDurationSeconds = 30;
    public int beastCount = 2;
    public int beastLifetimeSeconds = 60;
    public int summonCooldownSeconds = 90;
    public double beastMaxHealth = 60.0;
    public double beastAttackDamage = 8.0;
    public double beastMoveSpeed = 0.36;

    // ---- Transformation ----
    public int transformDurationSeconds = 120;
    public int transformCooldownSeconds = 30;
    public int transformAnimationTicks = 30;
    public double transformSpeedBonus = 0.30;
    public double transformJumpBonus = 0.30;
    public double transformAttackBonus = 0.50;
    public int transformResistanceAmplifier = 1;     // Resistance level (0 = I, 1 = II). -1 disables.

    // ---- Super punch ----
    public double punchDamageMultiplier = 3.0;
    public double punchKnockback = 2.5;
    public double punchUpwardBoost = 0.45;
    public double punchCooldownSeconds = 1.0;
    public double shockwaveRadius = 3.0;
    public boolean punchHitsHostileMobs = true;

    // ---- General ----
    public boolean powersEnabledInMultiplayer = true;

    public static void load() {
        PixyConfig loaded = null;
        if (Files.exists(PATH)) {
            try (Reader r = Files.newBufferedReader(PATH)) {
                loaded = GSON.fromJson(r, PixyConfig.class);
            } catch (Exception e) {
                PixyWerewolf.LOGGER.error("Could not read config, using defaults", e);
            }
        }
        if (loaded == null) loaded = new PixyConfig();
        loaded.validate();
        INSTANCE = loaded;
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer w = Files.newBufferedWriter(PATH)) {
                GSON.toJson(INSTANCE, w);
            }
        } catch (IOException e) {
            PixyWerewolf.LOGGER.error("Could not write config", e);
        }
    }

    private void validate() {
        domainRadius = clamp(domainRadius, 5, 128);
        domainDurationSeconds = clamp(domainDurationSeconds, 1, 600);
        beastCount = clamp(beastCount, 1, 6);
        beastLifetimeSeconds = clamp(beastLifetimeSeconds, 1, 1200);
        summonCooldownSeconds = clamp(summonCooldownSeconds, 0, 3600);
        beastMaxHealth = clamp(beastMaxHealth, 1, 1000);
        beastAttackDamage = clamp(beastAttackDamage, 0, 100);
        beastMoveSpeed = clamp(beastMoveSpeed, 0.1, 0.8);
        transformDurationSeconds = clamp(transformDurationSeconds, 1, 3600);
        transformCooldownSeconds = clamp(transformCooldownSeconds, 0, 3600);
        transformAnimationTicks = clamp(transformAnimationTicks, 0, 100);
        transformSpeedBonus = clamp(transformSpeedBonus, 0, 2);
        transformJumpBonus = clamp(transformJumpBonus, 0, 2);
        transformAttackBonus = clamp(transformAttackBonus, 0, 10);
        transformResistanceAmplifier = clamp(transformResistanceAmplifier, -1, 4);
        punchDamageMultiplier = clamp(punchDamageMultiplier, 1, 50);
        punchKnockback = clamp(punchKnockback, 0, 10);
        punchUpwardBoost = clamp(punchUpwardBoost, 0, 2);
        punchCooldownSeconds = clamp(punchCooldownSeconds, 0, 60);
        shockwaveRadius = clamp(shockwaveRadius, 0.5, 10);
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
    private static double clamp(double v, double lo, double hi) {
        if (Double.isNaN(v)) return lo;
        return Math.max(lo, Math.min(hi, v));
    }
}
