package com.oz_coden.anachronism;
import com.oz_coden.anachronism.locator.LocatorKit;
import com.oz_coden.anachronism.nature.NatureKit;
import com.oz_coden.anachronism.banner.BannerKit;
import com.oz_coden.anachronism.golem.GolemKit;
import com.oz_coden.anachronism.cushion.CushionKit;
import com.oz_coden.anachronism.bundle.BundleKit;
import com.oz_coden.anachronism.combat.CombatKit;
import com.oz_coden.anachronism.wind.WindKit;
import com.oz_coden.anachronism.world.RoomKit;
import com.oz_coden.anachronism.future.*;

import net.minecraftforge.fml.common.Mod;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(Anachronism.MOD_ID)
public final class Anachronism {
    public static final String MOD_ID = "anachronism";

    public Anachronism() {
        BrickCatalog catalog = new BrickCatalog();

        SnowBricks.register(catalog);
        PackedIceBricks.register(catalog);
        PolishedCalcite.register(catalog);
        PolishedTuff.register(catalog);
        TuffBricks.register(catalog);

        ExtraMasonry.register(catalog);
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        ModAudio.register(bus);
        catalog.bind(bus);
        CopperEquipment.register(bus);
        CopperSet.register(bus);
        CopperActions.register();
        CrafterKit.register(bus);
        ShelfKit.register(bus);
        StrawBeds.register(bus);
        BundleKit.register(bus);
        CombatKit.register(bus);
        WindKit.register(bus);
        RoomKit.register(bus);
        CushionKit.register(bus);
        GolemKit.register(bus);
        BannerKit.register(bus);
        NatureKit.register(bus);
        LocatorKit.register(bus);
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
        tabs.register("main", () -> CreativeModeTab.builder()
                .title(Component.literal("Anachronism"))
                .icon(() -> CopperEquipment.COPPER_PICKAXE.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    catalog.display(output);
                    CopperEquipment.display(output);
                    CopperSet.display(output);
                    CrafterKit.display(output);
                    ShelfKit.display(output);
                    StrawBeds.display(output);
                    BundleKit.display(output);
                    CombatKit.display(output);
                    WindKit.display(output);
                    CushionKit.display(output);
                    GolemKit.display(output);
                    BannerKit.display(output);
                    NatureKit.display(output);
                }).build());
        tabs.register(bus);
    }
}
