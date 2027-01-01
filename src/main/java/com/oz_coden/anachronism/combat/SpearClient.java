package com.oz_coden.anachronism.combat;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", value = Dist.CLIENT)
public final class SpearClient {
    @SubscribeEvent
    public static void miss(PlayerInteractEvent.LeftClickEmpty event) {
        if (event.getEntity().getMainHandItem().getItem() instanceof SpearItem) {
            SpearEvents.requestJab(event.getEntity().getInventory().selected);
        }
    }

    @SubscribeEvent
    public static void move(MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (!player.isPassenger() && player.getUseItem().getItem() instanceof SpearItem) {
            // LocalPlayer applies a 0.2 item-use multiplier immediately after this hook.
            var input = event.getInput();
            input.forwardImpulse *= 5;
            input.leftImpulse *= 5;
        }
    }
}
