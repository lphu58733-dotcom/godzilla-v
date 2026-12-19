package com.godzillabloodbath;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Natural spawn: one Godzilla every N days, near a random player, never more than one alive. */
@Mod.EventBusSubscriber(modid = GodzillaBloodbathMod.MODID)
public final class GodzillaSpawner {
    private GodzillaSpawner() {}

    public static final class Data extends SavedData {
        long lastDay = -1;

        static Data load(CompoundTag tag) {
            Data d = new Data();
            d.lastDay = tag.getLong("LastDay");
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.putLong("LastDay", lastDay);
            return tag;
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        if (level.dimension() != Level.OVERWORLD) return;
        if (level.getGameTime() % 200L != 0L) return;
        if (!Config.AUTO_SPAWN.get()) return;

        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator()) players.add(p);
        if (players.isEmpty()) return;

        Data data = level.getDataStorage().computeIfAbsent(Data::load, Data::new, "godzilla_bloodbath_spawn");
        long day = level.getDayTime() / 24000L;
        if (data.lastDay < 0) { data.lastDay = day; data.setDirty(); return; }
        if (day - data.lastDay < Config.SPAWN_EVERY_DAYS.get()) return;

        // only one at a time, in any dimension
        for (ServerLevel l : level.getServer().getAllLevels()) {
            if (!l.getEntities(EntityTypeTest.forClass(GodzillaEntity.class), e -> true).isEmpty()) return;
        }

        ServerPlayer target = players.get(level.random.nextInt(players.size()));
        double a = level.random.nextDouble() * Math.PI * 2.0;
        double d = Config.SPAWN_DISTANCE.get();
        double x = target.getX() + Math.cos(a) * d;
        double z = target.getZ() + Math.sin(a) * d;
        double y = GodzillaEntity.groundY(level, x, z);
        if (Double.isNaN(y)) return;                       // chunk not loaded yet - try again in 10 s

        GodzillaEntity g = GodzillaBloodbathMod.GODZILLA.get().create(level);
        if (g == null) return;
        g.moveTo(x, y, z, (float) (Math.toDegrees(Math.atan2(-(target.getX() - x), target.getZ() - z))), 0.0F);
        g.setPersistenceRequired();
        level.addFreshEntity(g);
        data.lastDay = day;
        data.setDirty();
    }
}
