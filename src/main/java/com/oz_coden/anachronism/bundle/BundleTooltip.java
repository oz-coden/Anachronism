package com.oz_coden.anachronism.bundle;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class BundleTooltip {
    private static final int CAPACITY = 64;
    private static final int MAX_VISIBLE_ENTRIES = 5;
    private static final String KEY_PREFIX = "tooltip.anachronism.bundle.";

    private BundleTooltip() {
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack bag = event.getItemStack();
        if (!BundleKit.isBundle(bag)) {
            return;
        }

        List<Component> tooltip = event.getToolTip();
        int weight = BundleStore.weight(bag);
        List<ItemStack> contents = BundleStore.contents(bag);

        tooltip.add(Component.translatableWithFallback(
                KEY_PREFIX + "capacity", "Capacity: %s / %s", weight, CAPACITY)
                .withStyle(weight >= CAPACITY ? ChatFormatting.GOLD : ChatFormatting.GRAY));

        if (contents.isEmpty()) {
            tooltip.add(Component.translatableWithFallback(
                    KEY_PREFIX + "empty", "Empty")
                    .withStyle(ChatFormatting.DARK_GRAY));
            return;
        }

        int size = contents.size();
        int selected = BundleStore.selected(bag);
        if (selected < 0 || selected >= size) {
            selected = 0;
        }

        tooltip.add(Component.translatableWithFallback(
                KEY_PREFIX + "selection", "Selected: %s / %s", selected + 1, size)
                .withStyle(ChatFormatting.YELLOW));

        int start = Math.max(0, Math.min(selected - MAX_VISIBLE_ENTRIES / 2,
                size - MAX_VISIBLE_ENTRIES));
        int end = Math.min(size, start + MAX_VISIBLE_ENTRIES);

        if (start > 0) {
            addOmitted(tooltip, start);
        }

        for (int index = start; index < end; index++) {
            ItemStack entry = contents.get(index);
            boolean active = index == selected;
            Component name = entry.getHoverName().copy()
                    .withStyle(active ? ChatFormatting.AQUA : ChatFormatting.GRAY);

            if (active) {
                tooltip.add(Component.translatableWithFallback(
                        KEY_PREFIX + "selected_entry", "\u25b6 %s \u00d7%s", name, entry.getCount())
                        .withStyle(ChatFormatting.AQUA));
            } else {
                tooltip.add(Component.translatableWithFallback(
                        KEY_PREFIX + "entry", "  %s \u00d7%s", name, entry.getCount())
                        .withStyle(ChatFormatting.GRAY));
            }
        }

        if (end < size) {
            addOmitted(tooltip, size - end);
        }

        if (size > 1 && BundleScrollClient.showHint(bag, event.getEntity())) {
            tooltip.add(Component.translatableWithFallback(
                    KEY_PREFIX + "scroll_hint",
                    "Hover and scroll with an empty cursor to select")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }

    private static void addOmitted(List<Component> tooltip, int count) {
        tooltip.add(Component.translatableWithFallback(
                KEY_PREFIX + "omitted", "  ... (%s more)", count)
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
