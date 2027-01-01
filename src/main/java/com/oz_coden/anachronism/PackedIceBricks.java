package com.oz_coden.anachronism;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

public class PackedIceBricks {
    public static void register(BrickCatalog c) {
        RegistryObject<Block> full = c.add(
            "packed_ice_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.PACKED_ICE))
        );

        c.add(
            "packed_ice_brick_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.PACKED_ICE))
        );

        c.add(
            "packed_ice_brick_stairs",
            () -> new StairBlock(
                () -> full.get().defaultBlockState(),
                BlockBehaviour.Properties.copy(Blocks.PACKED_ICE)
            )
        );

        c.add(
            "packed_ice_brick_wall",
            () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.PACKED_ICE))
        );
    }
}
