package com.oz_coden.anachronism.wind;

import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Only the distance below the launch point counts on the first landing. */
@Mod.EventBusSubscriber(modid = "anachronism")
public final class WindLanding {
    private record Launch(double y, long tick, ResourceKey<Level> dimension, boolean airborne) {}
    private static final WeakHashMap<ServerPlayer, Launch> launches = new WeakHashMap<>();

    static void begin(ServerPlayer player) {
        launches.put(player, new Launch(player.getY(), player.level().getGameTime(), player.level().dimension(), !player.onGround()));
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        Launch launch = launches.remove(player);
        if (launch != null && launch.dimension().equals(player.level().dimension())) {
            float below = (float)Math.max(0, launch.y() - player.getY());
            event.setDistance(Math.min(event.getDistance(), below));
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) return;
        Launch launch = launches.get(player);
        if (launch == null) return;
        long elapsed = player.level().getGameTime() - launch.tick();
        if (!player.onGround() && !launch.airborne())
            launches.put(player, new Launch(launch.y(), launch.tick(), launch.dimension(), true));
        if (elapsed > 600 || ((launch.airborne() || elapsed > 10) && player.onGround()) || !player.isAlive()
                || player.isInWater() || player.isPassenger() || player.getAbilities().flying
                || player.isFallFlying() || player.onClimbable()) launches.remove(player);
    }

    @SubscribeEvent
    public static void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) launches.remove(player);
    }
}
