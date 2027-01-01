package com.oz_coden.anachronism.locator;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class LocatorHud {
    private static final float HALF_FOV = 60.0F;
    private static final int HALF_SLOTS = 12;
    private static final int SLOT_COUNT = HALF_SLOTS * 2 + 1;
    private static final int SLOT_SPACING = 7;
    private static final int MAX_MARKS = 32;
    private static final int CYCLE_TICKS = 20;

    private LocatorHud() {
    }

    @SubscribeEvent
    public static void onExperienceBar(RenderGuiOverlayEvent.Post event) {
        if (!VanillaGuiOverlay.EXPERIENCE_BAR.id().equals(event.getOverlay().id())) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        ClientLevel level = minecraft.level;
        if (player == null || level == null || minecraft.gameMode == null
                || minecraft.options.hideGui || !minecraft.gameMode.hasExperience()
                || player.isSpectator() || player.isPassenger() || !player.isAlive()
                || minecraft.getCameraEntity() != player) {
            return;
        }

        List<LocatorMark> marks = LocatorCache.current();
        if (marks.isEmpty()) {
            return;
        }

        float yaw = player.getViewYRot(event.getPartialTick());
        int[] slots = new int[SLOT_COUNT];
        int limit = Math.min(marks.size(), MAX_MARKS);

        // One bit per snapshot entry lets coincident bearings share a slot.
        for (int i = 0; i < limit; i++) {
            LocatorMark mark = marks.get(i);
            float relative = Mth.wrapDegrees(mark.bearing() - yaw);
            if (relative < -HALF_FOV || relative > HALF_FOV) {
                continue;
            }

            int slot = HALF_SLOTS + Math.round(relative * HALF_SLOTS / HALF_FOV);
            slots[slot] |= 1 << i;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        int center = graphics.guiWidth() / 2;
        // Use the bottom edge of the XP bar and the two pixels above the hotbar.
        // The vanilla level label and the upper four XP rows remain untouched.
        int top = graphics.guiHeight() - 25;
        long cycle = level.getGameTime() / CYCLE_TICKS;

        for (int slot = 0; slot < SLOT_COUNT; slot++) {
            int mask = slots[slot];
            if (mask == 0) {
                continue;
            }

            int count = Integer.bitCount(mask);
            int choice = (int) (cycle % count);
            while (choice-- > 0) {
                mask &= mask - 1;
            }

            LocatorMark mark = marks.get(Integer.numberOfTrailingZeros(mask));
            int x = center + (slot - HALF_SLOTS) * SLOT_SPACING;
            drawMark(graphics, x, top, mark);
        }
    }

    private static void drawMark(GuiGraphics graphics, int x, int y, LocatorMark mark) {
        int rgb = mark.color() & 0xFFFFFF;
        int color = 0xFF000000 | rgb;
        int red = (rgb >>> 16) & 255;
        int green = (rgb >>> 8) & 255;
        int blue = rgb & 255;
        int brightness = red * 299 + green * 587 + blue * 114;
        int backing = brightness < 110000 ? 0xFFE4E4E4 : 0xFF161616;

        graphics.fill(x - 3, y, x + 4, y + 3, backing);
        if (mark.elevation() > 0) {
            graphics.fill(x, y, x + 1, y + 1, color);
            graphics.fill(x - 1, y + 1, x + 2, y + 2, color);
            graphics.fill(x - 2, y + 2, x + 3, y + 3, color);
        } else if (mark.elevation() < 0) {
            graphics.fill(x - 2, y, x + 3, y + 1, color);
            graphics.fill(x - 1, y + 1, x + 2, y + 2, color);
            graphics.fill(x, y + 2, x + 1, y + 3, color);
        } else {
            graphics.fill(x - 2, y + 1, x + 3, y + 2, color);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        clearCache();
    }

    @SubscribeEvent
    public static void onRespawn(ClientPlayerNetworkEvent.Clone event) {
        clearCache();
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ClientLevel) {
            clearCache();
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            clearCache();
        }
    }

    private static void clearCache() {
        Minecraft.getInstance().execute(LocatorCache::clear);
    }
}
