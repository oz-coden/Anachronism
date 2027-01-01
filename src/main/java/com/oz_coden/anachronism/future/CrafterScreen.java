package com.oz_coden.anachronism.future;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class CrafterScreen extends AbstractContainerScreen<CrafterMenu> {
    private static final int OUTLINE = 0xFF29313A;
    private static final int SHADOW = 0xFF697783;
    private static final int PANEL = 0xFFB8C5CD;
    private static final int LIGHT = 0xFFE5EEF2;
    private static final int RECESS = 0xFF75838D;
    private static final int RECESS_DARK = 0xFF45535E;
    private static final int DISABLED = 0xFF3A444D;
    private static final int CROSS = 0xFFE18865;
    private static final int ACCENT = 0xFFB54E38;
    private static final int ACCENT_LIGHT = 0xFFFFAC72;
    private static final int TEXT = 0xFF28343D;

    public CrafterScreen(CrafterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 166;
        titleLabelX = 8;
        titleLabelY = 6;
        inventoryLabelX = 8;
        inventoryLabelY = 73;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        drawPanel(graphics, x, y, imageWidth, imageHeight);

        graphics.fill(x + 6, y + 70, x + imageWidth - 6, y + 71, SHADOW);
        graphics.fill(x + 6, y + 71, x + imageWidth - 6, y + 72, LIGHT);

        int active = 0;
        for (int index = 0; index < CrafterMenu.GRID_SIZE; index++) {
            Slot slot = menu.getSlot(index);
            boolean disabled = menu.disabled(index);
            boolean hovered = isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY);
            drawSlot(graphics, x + slot.x, y + slot.y, disabled);

            if (disabled || slot.hasItem()) {
                active++;
            }

            if (hovered && !slot.hasItem() && menu.getCarried().isEmpty()) {
                drawFrame(graphics, x + slot.x, y + slot.y, 16, 16,
                        disabled ? 0xFFFFC299 : 0xFFBCE8F4);
            }
        }

        drawMeter(graphics, x + 25, y + 18, active);
        drawArrow(graphics, x + 127, y + 35);

        for (int index = CrafterMenu.GRID_SIZE; index < menu.slots.size(); index++) {
            Slot slot = menu.getSlot(index);
            drawSlot(graphics, x + slot.x, y + slot.y, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && menu.getCarried().isEmpty()
                && minecraft != null && minecraft.player != null
                && minecraft.gameMode != null && !minecraft.player.isSpectator()) {
            for (int index = 0; index < CrafterMenu.GRID_SIZE; index++) {
                Slot slot = menu.getSlot(index);
                if (!slot.hasItem() && isHovering(slot.x, slot.y, 16, 16, mouseX, mouseY)) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, index);
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static void drawPanel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x + 2, y, x + width - 2, y + height, OUTLINE);
        graphics.fill(x, y + 2, x + width, y + height - 2, OUTLINE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, SHADOW);
        graphics.fill(x + 1, y + 1, x + width - 3, y + height - 3, LIGHT);
        graphics.fill(x + 3, y + 3, x + width - 3, y + height - 3, PANEL);

        drawRivet(graphics, x + width - 10, y + 6);
        drawRivet(graphics, x + width - 10, y + 74);
    }

    private static void drawRivet(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 4, y + 4, SHADOW);
        graphics.fill(x, y, x + 3, y + 3, LIGHT);
        graphics.fill(x + 1, y + 1, x + 3, y + 3, RECESS);
    }

    private static void drawSlot(GuiGraphics graphics, int x, int y, boolean disabled) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, LIGHT);
        graphics.fill(x - 1, y - 1, x + 16, y + 16, RECESS_DARK);
        graphics.fill(x, y, x + 16, y + 16, disabled ? DISABLED : RECESS);

        if (disabled) {
            for (int i = 0; i < 10; i++) {
                graphics.fill(x + 3 + i, y + 3 + i, x + 5 + i, y + 5 + i, CROSS);
                graphics.fill(x + 12 - i, y + 3 + i, x + 14 - i, y + 5 + i, CROSS);
            }
        }
    }

    private static void drawFrame(GuiGraphics graphics, int x, int y, int width, int height, int color) {
        graphics.fill(x, y, x + width, y + 1, color);
        graphics.fill(x, y + height - 1, x + width, y + height, color);
        graphics.fill(x, y + 1, x + 1, y + height - 1, color);
        graphics.fill(x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static void drawMeter(GuiGraphics graphics, int x, int y, int active) {
        graphics.fill(x - 3, y - 1, x + 13, y + 51, LIGHT);
        graphics.fill(x - 3, y - 1, x + 12, y + 50, RECESS_DARK);
        graphics.fill(x - 2, y, x + 12, y + 50, OUTLINE);

        for (int index = 0; index < CrafterMenu.GRID_SIZE; index++) {
            int barY = y + 43 - index * 5;
            boolean lit = index < active;
            graphics.fill(x, barY, x + 10, barY + 3, lit ? ACCENT : RECESS_DARK);
            graphics.fill(x, barY, x + 10, barY + 1, lit ? ACCENT_LIGHT : SHADOW);
        }
    }

    private static void drawArrow(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y + 5, x + 14, y + 11, RECESS_DARK);
        graphics.fill(x + 1, y + 6, x + 14, y + 10, LIGHT);

        for (int i = 0; i < 8; i++) {
            graphics.fill(x + 13 + i, y + i, x + 14 + i, y + 16 - i, RECESS_DARK);
            if (i < 6) {
                graphics.fill(x + 14 + i, y + 2 + i, x + 15 + i, y + 14 - i, LIGHT);
            }
        }
    }
}
