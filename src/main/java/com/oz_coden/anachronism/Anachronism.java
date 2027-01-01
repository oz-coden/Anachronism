package com.oz_coden.anachronism;

import net.minecraftforge.fml.common.Mod;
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

        CopperEquipment.register(FMLJavaModLoadingContext.get().getModEventBus());
        catalog.bind(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
