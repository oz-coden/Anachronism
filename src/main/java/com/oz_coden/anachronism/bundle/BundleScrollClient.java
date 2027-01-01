package com.oz_coden.anachronism.bundle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
        modid = "anachronism",
        value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BundleScrollClient {
    private static final int MAX_QUEUED = 16;
    private static Pending pending;
    private static int queued;
    private static int delay;

    private record Pending(AbstractContainerScreen<?> screen, LocalPlayer player,
                           AbstractContainerMenu menu, Slot slot, int state,
                           ItemStack before, ItemStack expected, long deadline) {
    }

    private BundleScrollClient() {
    }

    private static void clear() {
        pending = null;
        queued = 0;
        delay = 0;
    }

    private static boolean valid(Pending p) {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen == p.screen && mc.player == p.player && mc.getConnection() != null
                && p.screen.getMenu() == p.menu && p.player.containerMenu == p.menu
                && p.screen.getSlotUnderMouse() == p.slot
                && p.slot.index >= 0 && p.slot.index < p.menu.slots.size()
                && p.menu.getSlot(p.slot.index) == p.slot
                && System.nanoTime() - p.deadline < 0
                && BundleNetwork.canScroll(p.player, p.menu, p.slot.index);
    }

    static boolean showHint(ItemStack bag, net.minecraft.world.entity.player.Player viewer) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || viewer != mc.player || mc.getConnection() == null
                || !(mc.screen instanceof AbstractContainerScreen<?> screen)
                || screen instanceof CreativeModeInventoryScreen) {
            return false;
        }
        Slot slot = screen.getSlotUnderMouse();
        AbstractContainerMenu menu = screen.getMenu();
        return slot != null && slot.getItem() == bag && slot.index >= 0
                && slot.index < menu.slots.size() && menu.getSlot(slot.index) == slot
                && BundleNetwork.canScroll(mc.player, menu, slot.index);
    }

    private static void send(AbstractContainerScreen<?> screen, LocalPlayer player,
                             Slot slot, int delta) {
        AbstractContainerMenu menu = screen.getMenu();
        ItemStack before = slot.getItem().copy();
        ItemStack expected = before.copy();
        if (!BundleStore.cycle(expected, delta)) {
            clear();
            return;
        }
        pending = new Pending(screen, player, menu, slot, menu.getStateId(), before,
                expected, System.nanoTime() + 3_000_000_000L);
        delay = 0;
        BundleNetwork.send(menu.containerId, menu.getStateId(), slot.index, delta);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Pending p = pending;
        if (event.phase != TickEvent.Phase.END || p == null) {
            return;
        }
        if (!valid(p)) {
            clear();
            return;
        }
        ItemStack current = p.slot.getItem();
        if (ItemStack.matches(current, p.before) && p.menu.getStateId() == p.state) {
            return;
        }
        if (p.menu.getStateId() == p.state || !ItemStack.matches(current, p.expected)
                || queued == 0) {
            clear();
            return;
        }
        if (++delay >= 3) {
            int delta = Integer.signum(queued);
            queued -= delta;
            send(p.screen, p.player, p.slot, delta);
        }
    }

    @SubscribeEvent
    public static void onPress(ScreenEvent.MouseButtonPressed.Pre event) {
        Pending p = pending;
        if (p == null) {
            return;
        }
        if (!valid(p)) {
            clear();
            return;
        }
        double x = event.getMouseX() - p.screen.getGuiLeft() - p.slot.x;
        double y = event.getMouseY() - p.screen.getGuiTop() - p.slot.y;
        if (event.getScreen() == p.screen && event.getButton() == 1
                && x >= -1 && x < 17 && y >= -1 && y < 17) {
            event.setCanceled(true);
        } else {
            clear();
        }
    }

    @SubscribeEvent
    public static void onClose(ScreenEvent.Closing event) {
        if (pending != null && pending.screen == event.getScreen()) {
            clear();
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clear();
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
        Pending p = pending;
        if (p != null && valid(p) && p.slot == hovered
                && (ItemStack.matches(hovered.getItem(), p.before)
                    || ItemStack.matches(hovered.getItem(), p.expected))) {
            queued = Math.max(-MAX_QUEUED, Math.min(MAX_QUEUED, queued + delta));
            return;
        }
        clear();
        send(screen, player, hovered, delta);
    }
}
