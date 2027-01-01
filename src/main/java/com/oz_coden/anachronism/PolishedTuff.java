package com.oz_coden.anachronism;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

public class PolishedTuff {
    public static void register(BrickCatalog c) {
        RegistryObject<Block> polishedTuff = c.add(
                "polished_tuff",
                () -> new Block(BlockBehaviour.Properties.copy(Blocks.TUFF))
        );
        c.add(
                "polished_tuff_slab",
                () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.TUFF))
        );
        c.add(
                "polished_tuff_stairs",
                () -> new StairBlock(
                        () -> polishedTuff.get().defaultBlockState(),
                        BlockBehaviour.Properties.copy(Blocks.TUFF)
                )
        );
        c.add(
                "polished_tuff_wall",
                () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.TUFF))
        );
    }
}
