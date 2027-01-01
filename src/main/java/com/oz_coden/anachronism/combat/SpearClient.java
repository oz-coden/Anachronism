package com.oz_coden.anachronism.combat;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", value = Dist.CLIENT)
public final class SpearClient {
    private record Pending(Player player, ItemStack stack, int slot) {}
    private static Pending pending;
    private static Pending ready;

    @SubscribeEvent
    public static void miss(PlayerInteractEvent.LeftClickEmpty event) {
        var player = event.getEntity();
        var stack = player.getMainHandItem();
        if (stack.getItem() instanceof SpearItem) {
            pending = new Pending(player, stack, player.getInventory().selected);
        }
    }

    // Keybinds can change the slot after vanilla has synced it for this tick.
    // Let the next vanilla tick send both the slot and the new view direction first.
    @SubscribeEvent
    public static void syncJab(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            ready = pending;
            pending = null;
            return;
        }
        Pending jab = ready;
        ready = null;
        var mc = Minecraft.getInstance();
        if (jab != null && mc.player == jab.player() && mc.screen == null && !mc.isPaused()
                && mc.player.getInventory().selected == jab.slot()
                && mc.player.getMainHandItem() == jab.stack()) {
            SpearEvents.requestJab(jab.slot());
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
