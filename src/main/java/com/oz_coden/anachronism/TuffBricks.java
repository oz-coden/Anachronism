package com.oz_coden.anachronism;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.registries.RegistryObject;

public class TuffBricks {
    public static void register(BrickCatalog c) {
        RegistryObject<Block> bricks = c.add(
            "tuff_bricks",
            () -> new Block(BlockBehaviour.Properties.copy(Blocks.TUFF).sound(ModAudio.type("block.tuff_bricks", net.minecraft.world.level.block.SoundType.TUFF)))
        );

        c.add(
            "tuff_brick_slab",
            () -> new SlabBlock(BlockBehaviour.Properties.copy(Blocks.TUFF).sound(ModAudio.type("block.tuff_bricks", net.minecraft.world.level.block.SoundType.TUFF)))
        );

        c.add(
            "tuff_brick_stairs",
            () -> new StairBlock(
                () -> bricks.get().defaultBlockState(),
                BlockBehaviour.Properties.copy(Blocks.TUFF).sound(ModAudio.type("block.tuff_bricks", net.minecraft.world.level.block.SoundType.TUFF))
            )
        );

        c.add(
            "tuff_brick_wall",
            () -> new WallBlock(BlockBehaviour.Properties.copy(Blocks.TUFF).sound(ModAudio.type("block.tuff_bricks", net.minecraft.world.level.block.SoundType.TUFF)))
        );
    }
}
