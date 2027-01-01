package com.oz_coden.anachronism;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

public class PolishedCalcite {
    public static void register(BrickCatalog c) {
        RegistryObject<Block> polishedCalcite = c.add(
            "polished_calcite",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.CALCITE))
        );

        c.add(
            "polished_calcite_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.CALCITE))
        );

        c.add(
            "polished_calcite_stairs",
            () -> new StairBlock(
                () -> polishedCalcite.get().defaultBlockState(),
                BlockBehaviour.Properties.copy(Blocks.CALCITE)
            )
        );

        c.add(
            "polished_calcite_wall",
            () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.CALCITE))
        );
    }
}
