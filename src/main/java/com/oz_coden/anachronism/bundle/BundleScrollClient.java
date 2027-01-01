package com.oz_coden.anachronism.bundle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "anachronism",
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BundleScrollClient {
    private BundleScrollClient() {
    }

    @SubscribeEvent
    public static void onMouseScrolled(ScreenEvent.MouseScrolled.Pre event) {
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.screen != screen
                || minecraft.getConnection() == null) {
            return;
        }

        double scroll = event.getScrollDelta();
        if (!Double.isFinite(scroll) || scroll == 0.0D) {
            return;
        }

        AbstractContainerMenu menu = screen.getMenu();
        if (menu != player.containerMenu || !menu.getCarried().isEmpty()) {
            return;
        }

        Slot hovered = screen.getSlotUnderMouse();
        if (hovered == null || hovered.index < 0 || hovered.index >= menu.slots.size()
                || menu.getSlot(hovered.index) != hovered) {
            return;
        }

        // A cached hovered slot may belong to the previous rendered frame.
        double x = event.getMouseX() - screen.getGuiLeft() - hovered.x;
        double y = event.getMouseY() - screen.getGuiTop() - hovered.y;
        if (!(x >= -1.0D && x < 17.0D && y >= -1.0D && y < 17.0D)) {
            return;
        }

        if (!BundleNetwork.canScroll(player, menu, hovered.index)) {
            return;
        }

        event.setCanceled(true);
        int delta = scroll > 0.0D ? -1 : 1;
        BundleNetwork.send(menu.containerId, menu.getStateId(), hovered.index, delta);
    }
}
