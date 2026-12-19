package com.godzillabloodbath;

import net.minecraftforge.common.ForgeConfigSpec;

/** config/godzilla_bloodbath-common.toml (in the game folder, created on first launch). */
public final class Config {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue AUTO_SPAWN;
    public static final ForgeConfigSpec.IntValue SPAWN_EVERY_DAYS;
    public static final ForgeConfigSpec.IntValue SPAWN_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue ATOMIC_BREATH;
    public static final ForgeConfigSpec.BooleanValue BEAM_GRIEF;
    public static final ForgeConfigSpec.BooleanValue FOOTPRINTS;
    public static final ForgeConfigSpec.BooleanValue KILL_MOBS;
    public static final ForgeConfigSpec.DoubleValue SPEED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("godzilla");
        AUTO_SPAWN = b.comment("A Godzilla appears by itself every spawnEveryDays Minecraft days (only one at a time, overworld).")
                .define("autoSpawn", true);
        SPAWN_EVERY_DAYS = b.comment("Days between automatic spawns.")
                .defineInRange("spawnEveryDays", 3, 1, 1000);
        SPAWN_DISTANCE = b.comment("How far from a player it appears (blocks).")
                .defineInRange("spawnDistance", 70, 20, 300);
        ATOMIC_BREATH = b.comment("Atomic breath (red beam).")
                .define("atomicBreath", true);
        BEAM_GRIEF = b.comment("The beam / footsteps destroy blocks (also needs the mobGriefing game rule). Blocks that need a diamond tool or better, and bedrock, are never destroyed.")
                .define("destroyBlocks", true);
        FOOTPRINTS = b.comment("Giant footprints (flattens blocks under the feet).")
                .define("footprints", true);
        KILL_MOBS = b.comment("Kills every non-player creature it steps on / that its beam touches.")
                .define("killMobs", true);
        SPEED = b.comment("Walking speed in blocks per tick (0.30 = 6 blocks/second).")
                .defineInRange("speed", 0.30D, 0.05D, 2.0D);
        b.pop();
        SPEC = b.build();
    }

    private Config() {}
}
