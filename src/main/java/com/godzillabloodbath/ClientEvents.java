package com.godzillabloodbath;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

public final class ClientEvents {
    private ClientEvents() {}

    @Mod.EventBusSubscriber(modid = GodzillaBloodbathMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(GodzillaBloodbathMod.GODZILLA.get(), GodzillaRenderer::new);
        }
    }

    /** Screen shake when Godzilla walks, stomps, roars or fires its beam near you. */
    @Mod.EventBusSubscriber(modid = GodzillaBloodbathMod.MODID, value = Dist.CLIENT)
    public static final class ForgeBus {
        @SubscribeEvent
        public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer pl = mc.player;
            if (pl == null || mc.level == null) return;
            double best = 0;
            AABB box = pl.getBoundingBox().inflate(400);
            for (GodzillaEntity g : mc.level.getEntitiesOfClass(GodzillaEntity.class, box)) {
                double d = Math.hypot(pl.getX() - g.getX(), pl.getZ() - g.getZ());
                double f = Math.max(0, 1 - d / 350.0);
                int age = g.tickCount - g.animStart;
                double s = 0;
                switch (g.getAnimState()) {
                    case GodzillaEntity.S_WALK: s = 0.5 * f * Math.max(0, 1 - (g.tickCount % 24) / 8.0); break;
                    case GodzillaEntity.S_STOMP: s = age >= 15 && age < 30 ? 0.9 * f * (1 - (age - 15) / 15.0) : 0.05 * f; break;
                    case GodzillaEntity.S_ROAR: s = Math.max(0, 0.85 - d / 700.0) * (age < 70 ? 1 : 0); break;
                    case GodzillaEntity.S_BREATH: s = g.getBeamPhase() == 2 ? 0.35 * f + 0.1 : 0.12 * f; break;
                    default: break;
                }
                best = Math.max(best, s);
            }
            if (best <= 0.01) return;
            float amp = (float) (best * 3.5);
            event.setPitch(event.getPitch() + (float) (Math.random() - 0.5) * 2 * amp);
            event.setYaw(event.getYaw() + (float) (Math.random() - 0.5) * 2 * amp);
            event.setRoll(event.getRoll() + (float) (Math.random() - 0.5) * amp);
        }
    }
}
