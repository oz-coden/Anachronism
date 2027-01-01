package com.oz_coden.anachronism;

import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;

final class ExtraMasonry {
    static void register(BrickCatalog catalog) {
        shapes(catalog, "calcite", Blocks.CALCITE);
        shapes(catalog, "tuff", Blocks.TUFF);
        catalog.add("chiseled_tuff", () -> new Block(Properties.copy(Blocks.TUFF)));
        catalog.add("chiseled_tuff_bricks", () -> new Block(Properties.copy(Blocks.TUFF)));
        catalog.add("chiseled_packed_ice", () -> new Block(Properties.copy(Blocks.PACKED_ICE)));
    }

    private static void shapes(BrickCatalog catalog, String name, Block base) {
        catalog.add(name + "_slab", () -> new SlabBlock(Properties.copy(base)));
        catalog.add(name + "_stairs", () -> new StairBlock(base::defaultBlockState, Properties.copy(base)));
        catalog.add(name + "_wall", () -> new WallBlock(Properties.copy(base)));
    }
}
