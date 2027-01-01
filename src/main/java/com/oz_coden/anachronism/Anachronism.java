package com.oz_coden.anachronism;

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
        catalog.bind(bus);
        CopperEquipment.register(bus);
        var tabs = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MOD_ID);
        tabs.register("main", () -> CreativeModeTab.builder()
                .title(Component.literal("Anachronism"))
                .icon(() -> CopperEquipment.COPPER_PICKAXE.get().getDefaultInstance())
                .displayItems((parameters, output) -> {
                    catalog.display(output);
                    CopperEquipment.display(output);
                }).build());
        tabs.register(bus);
    }
}
