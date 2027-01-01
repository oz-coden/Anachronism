package com.oz_coden.anachronism;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

public final class ModAudio {
    private static final Map<String, SoundEvent> EVENTS = new LinkedHashMap<>();
    static {
        // BlockSetType and SoundType need stable references before the sound registry binds.
        for (String id : new String[] {
                "entity.wind_charge.throw",
                "entity.wind_charge.wind_burst",
                "item.mace.smash_air",
                "item.mace.smash_ground",
                "item.mace.smash_ground_heavy",
                "item.spear.attack",
                "item.spear.hit",
                "item.spear.lunge",
                "item.spear.use",
                "item.spear.wood.attack",
                "item.spear.wood.hit",
                "item.spear.wood.use",
                "entity.breeze.charge",
                "entity.breeze.death",
                "entity.breeze.deflect",
                "entity.breeze.hurt",
                "entity.breeze.idle",
                "entity.breeze.idle_air",
                "entity.breeze.inhale",
                "entity.breeze.jump",
                "entity.breeze.land",
                "entity.breeze.shoot",
                "entity.breeze.slide",
                "entity.breeze.whirl",
                "entity.breeze.wind_burst",
                "block.crafter.craft",
                "block.crafter.fail",
                "block.shelf.activate",
                "block.shelf.deactivate",
                "block.shelf.multi_swap",
                "block.shelf.place_item",
                "block.shelf.single_swap",
                "item.bundle.drop_contents",
                "item.bundle.insert",
                "item.bundle.insert_fail",
                "item.bundle.remove_one",
                "item.ominous_bottle.dispose",
                "block.copper_bulb.break",
                "block.copper_bulb.place",
                "block.copper_bulb.step",
                "block.copper_bulb.toggle",
                "block.copper_chest.copper_chest_close",
                "block.copper_chest.copper_chest_open",
                "block.copper_chest.copper_chest_oxidized_close",
                "block.copper_chest.copper_chest_oxidized_open",
                "block.copper_chest.copper_chest_weathered_close",
                "block.copper_chest.copper_chest_weathered_open",
                "block.copper_door.toggle",
                "block.copper_grate.break",
                "block.copper_grate.step",
                "block.copper_trapdoor.toggle",
                "item.armor.equip_copper",
                "block.heavy_core.break",
                "block.heavy_core.step",
                "block.leaf_litter.break",
                "block.leaf_litter.place",
                "block.leaf_litter.step",
                "block.straw_bed.break",
                "block.straw_bed.break_leave",
                "block.straw_bed.hit",
                "block.straw_bed.place",
                "block.straw_bed.step",
                "block.tuff_bricks.place",
                "block.tuff_bricks.step",
                "entity.cushion.break",
                "entity.cushion.get_up",
                "entity.cushion.place",
                "entity.cushion.sit",
        }) {
            EVENTS.put(id, SoundEvent.createVariableRangeEvent(new ResourceLocation(Anachronism.MOD_ID, id)));
        }
    }

    private ModAudio() {}

    public static void register(IEventBus bus) {
        var sounds = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Anachronism.MOD_ID);
        EVENTS.forEach((id, sound) -> sounds.register(id, () -> sound));
        sounds.register(bus);
    }

    public static SoundEvent get(String id) {
        return Objects.requireNonNull(EVENTS.get(id), id);
    }

    public static void play(Entity entity, String id) {
        if (!entity.level().isClientSide && !entity.isSilent()) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    get(id), entity.getSoundSource(), 0.8F, 1F);
        }
    }

    public static void block(Level level, BlockPos pos, String id) {
        if (!level.isClientSide) level.playSound(null, pos, get(id), SoundSource.BLOCKS, 0.8F, 1F);
    }

    public static SoundType type(String id, SoundType base) {
        return new SoundType(base.getVolume(), base.getPitch(),
                EVENTS.getOrDefault(id + ".break", base.getBreakSound()),
                EVENTS.getOrDefault(id + ".step", base.getStepSound()),
                EVENTS.getOrDefault(id + ".place", base.getPlaceSound()),
                EVENTS.getOrDefault(id + ".hit", base.getHitSound()), base.getFallSound());
    }
}
