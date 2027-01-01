package com.oz_coden.anachronism.cushion;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = CushionKit.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class CushionEvents {
    private CushionEvents() {
    }

    private static void release(Entity entity) {
        if (entity.level() instanceof ServerLevel
                && entity.getVehicle() instanceof CushionSeat seat) {
            seat.close();
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        release(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onTravel(EntityTravelToDimensionEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof CushionSeat) {
            event.setCanceled(true);
            return;
        }
        release(entity);
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ChunkPos chunk = event.getChunk().getPos();
        int x = chunk.getMinBlockX();
        int z = chunk.getMinBlockZ();
        AABB bounds = new AABB(x, level.getMinBuildHeight(), z,
                x + 16, level.getMaxBuildHeight(), z + 16);
        for (CushionSeat seat : level.getEntitiesOfClass(CushionSeat.class, bounds)) {
            if (seat.chunkPosition().equals(chunk)) {
                seat.close();
            }
        }
    }
}
