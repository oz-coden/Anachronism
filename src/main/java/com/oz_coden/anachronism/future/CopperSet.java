package com.oz_coden.anachronism.future;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class CopperSet {
    private static final String MOD_ID = "anachronism";
    private static final String TORCH = "copper_torch";
    private static final String WALL_TORCH = "copper_wall_torch";

    private static final List<String> BASES = List.of(
        "copper_grate",
        "chiseled_copper",
        "copper_door",
        "copper_trapdoor",
        "copper_chain",
        "copper_bars",
        "copper_lantern",
        "copper_bulb",
        "copper_chest"
    );

    private static final DeferredRegister<Block> BLOCKS =
        DeferredRegister.create(ForgeRegistries.BLOCKS, MOD_ID);
    private static final DeferredRegister<Item> ITEMS =
        DeferredRegister.create(ForgeRegistries.ITEMS, MOD_ID);

    private static final Map<Key, RegistryObject<Block>> VARIANTS = new LinkedHashMap<>();
    private static final Map<Block, Key> REVERSE =
        Collections.synchronizedMap(new IdentityHashMap<>());
    private static final List<RegistryObject<Item>> DISPLAY_ITEMS = new ArrayList<>();

    private static final RegistryObject<Block> STANDING_TORCH;
    private static final RegistryObject<Block> WALL_MOUNTED_TORCH;

    private static boolean registered;

    static {
        for (String base : BASES) {
            for (int wax = 0; wax < 2; wax++) {
                for (WeatheringCopper.WeatherState age : WeatheringCopper.WeatherState.values()) {
                    queueVariant(base, new Finish(age, wax != 0));
                }
            }
        }

        STANDING_TORCH = BLOCKS.register(TORCH,
            () -> remember(new Key(TORCH, null), CopperDecor.torch(false)));
        WALL_MOUNTED_TORCH = BLOCKS.register(WALL_TORCH,
            () -> remember(new Key(WALL_TORCH, null), CopperDecor.torch(true)));

        DISPLAY_ITEMS.add(ITEMS.register(TORCH, () -> new StandingAndWallBlockItem(
            STANDING_TORCH.get(),
            WALL_MOUNTED_TORCH.get(),
            new Item.Properties(),
            Direction.DOWN
        )));
    }

    private CopperSet() {
    }

    private record Key(String base, Finish finish) {
    }

    private static void queueVariant(String base, Finish finish) {
        Key key = new Key(base, finish);
        String id = finish.id(base);
        RegistryObject<Block> block = BLOCKS.register(id,
            () -> remember(key, createBlock(base, finish)));
        VARIANTS.put(key, block);

        RegistryObject<Item> item = ITEMS.register(id, () -> {
            Block value = block.get();
            Item.Properties properties = new Item.Properties();
            if ("copper_door".equals(base)) {
                return new DoubleHighBlockItem(value, properties);
            }
            return new BlockItem(value, properties);
        });
        DISPLAY_ITEMS.add(item);
    }

    private static Block createBlock(String base, Finish finish) {
        return switch (base) {
            case "copper_grate", "chiseled_copper", "copper_chain",
                 "copper_bars", "copper_lantern" -> CopperDecor.create(base, finish);
            case "copper_door", "copper_trapdoor" -> CopperDoors.create(base, finish);
            case "copper_bulb" -> Bulbs.create(base, finish);
            case "copper_chest" -> CopperChests.create(base, finish);
            default -> throw new IllegalArgumentException("Unknown copper base: " + base);
        };
    }

    private static Block remember(Key key, Block block) {
        Objects.requireNonNull(block, "Copper factory returned null for " + key);
        synchronized (REVERSE) {
            Key existing = REVERSE.get(block);
            if (existing != null) {
                throw new IllegalStateException(
                    "Copper factory reused a block instance for " + existing + " and " + key
                );
            }
            REVERSE.put(block, key);
        }
        return block;
    }

    public static Block get(String base, Finish f) {
        Objects.requireNonNull(base, "base");
        if (TORCH.equals(base)) {
            return STANDING_TORCH.get();
        }
        if (WALL_TORCH.equals(base)) {
            return WALL_MOUNTED_TORCH.get();
        }

        Key key = new Key(base, Objects.requireNonNull(f, "finish"));
        RegistryObject<Block> block = VARIANTS.get(key);
        if (block == null) {
            throw new IllegalArgumentException("Unknown copper variant: " + key);
        }
        return block.get();
    }

    public static Finish finish(Block b) {
        Key key = REVERSE.get(b);
        return key == null ? null : key.finish();
    }

    public static String base(Block b) {
        Key key = REVERSE.get(b);
        return key == null ? null : key.base();
    }

    public static synchronized void register(IEventBus bus) {
        Objects.requireNonNull(bus, "bus");
        if (registered) {
            return;
        }
        BLOCKS.register(bus);
        ITEMS.register(bus);
        CopperChests.bind(bus);
        registered = true;
    }

    public static void display(CreativeModeTab.Output out) {
        Objects.requireNonNull(out, "out");
        for (RegistryObject<Item> item : DISPLAY_ITEMS) {
            out.accept(item.get());
        }
    }
}
