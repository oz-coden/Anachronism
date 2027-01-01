package com.oz_coden.anachronism.banner;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class BannerKit {
    private static final String MOD_ID = "anachronism";
    private static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    private static final TagKey<BannerPattern> FIELD_MASONED = TagKey.create(
            Registries.BANNER_PATTERN,
            new ResourceLocation(MOD_ID, "pattern_item/field_masoned"));

    private static final TagKey<BannerPattern> BORDURE_INDENTED = TagKey.create(
            Registries.BANNER_PATTERN,
            new ResourceLocation(MOD_ID, "pattern_item/bordure_indented"));

    public static final RegistryObject<BannerPatternItem> FIELD_MASONED_BANNER_PATTERN =
            ITEMS.register("field_masoned_banner_pattern", () ->
                    new BannerPatternItem(FIELD_MASONED, new Item.Properties().stacksTo(1)));

    public static final RegistryObject<BannerPatternItem> BORDURE_INDENTED_BANNER_PATTERN =
            ITEMS.register("bordure_indented_banner_pattern", () ->
                    new BannerPatternItem(BORDURE_INDENTED, new Item.Properties().stacksTo(1)));

    private BannerKit() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }

    public static void display(CreativeModeTab.Output output) {
        output.accept(FIELD_MASONED_BANNER_PATTERN.get());
        output.accept(BORDURE_INDENTED_BANNER_PATTERN.get());
    }
}
