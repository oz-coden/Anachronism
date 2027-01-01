package com.oz_coden.anachronism.future;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.dispenser.DispenseItemBehavior;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.WeatheringCopper.WeatherState;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.VanillaGameEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

public final class CopperActions {
    private static final int ELECTRIC_SPARK = 3002;
    private static final int WAX_ON = 3003;
    private static final int WAX_OFF = 3004;
    private static final int SCRAPE = 3005;
    private static boolean registered;

    private CopperActions() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, false, CopperActions::onRightClickBlock);
        bus.addListener(EventPriority.LOWEST, false, CopperActions::onGameEvent);
        registered = true;
    }

    private enum Action {
        WAX(SoundEvents.HONEYCOMB_WAX_ON, WAX_ON),
        UNWAX(SoundEvents.AXE_WAX_OFF, WAX_OFF),
        DEOXIDIZE(SoundEvents.AXE_SCRAPE, SCRAPE);

        private final SoundEvent sound;
        private final int particles;

        Action(SoundEvent sound, int particles) {
            this.sound = sound;
            this.particles = particles;
        }
    }

    private static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || event.getUseItem() == Event.Result.DENY
                || event.getUseBlock() == Event.Result.DENY) {
            return;
        }

        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        ItemStack stack = event.getItemStack();
        Direction face = event.getHitVec().getDirection();
        if (player.isSpectator() || !player.isAlive() || stack.isEmpty()
                || player.getCooldowns().isOnCooldown(stack.getItem())
                || !level.hasChunkAt(pos)) {
            return;
        }

        BlockState source = level.getBlockState(pos);
        Finish finish = CopperSet.finish(source.getBlock());
        String base = CopperSet.base(source.getBlock());
        if (finish == null || base == null) {
            return;
        }

        Action action;
        Finish next;
        if (stack.is(Items.HONEYCOMB) && !finish.waxed()) {
            action = Action.WAX;
            next = new Finish(finish.age(), true);
        } else if (finish.waxed() && stack.canPerformAction(ToolActions.AXE_WAX_OFF)) {
            action = Action.UNWAX;
            next = new Finish(finish.age(), false);
        } else if (!finish.waxed() && finish.age() != WeatherState.UNAFFECTED
                && stack.canPerformAction(ToolActions.AXE_SCRAPE)) {
            action = Action.DEOXIDIZE;
            next = new Finish(previous(finish.age()), false);
        } else {
            return;
        }

        if (!mayChange(level, player, pos, face, stack)) {
            return;
        }
        if ("copper_door".equals(base)) {
            if (!source.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                return;
            }
            DoubleBlockHalf half = source.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF);
            BlockPos other = half == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
            if (!mayChange(level, player, other, face, stack)) {
                return;
            }
            BlockState counterpart = level.getBlockState(other);
            if (!counterpart.is(source.getBlock())
                    || !counterpart.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                    || counterpart.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == half) {
                return;
            }
        }

        Block targetBlock = CopperSet.get(base, next);
        if (targetBlock == null || targetBlock == source.getBlock()) {
            return;
        }
        BlockState target = targetBlock.withPropertiesOf(source);

        if (level.isClientSide) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (!(level instanceof ServerLevel server)) {
            return;
        }

        event.setCancellationResult(InteractionResult.FAIL);
        event.setCanceled(true);
        if (!replace(server, pos, source, target, base)) {
            return;
        }

        if (player instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(serverPlayer, pos, stack);
        }
        if (action == Action.WAX) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        } else {
            stack.hurtAndBreak(1, player, entity -> entity.broadcastBreakEvent(event.getHand()));
        }

        server.playSound(null, pos, action.sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        server.levelEvent(action.particles, pos, 0);
        server.gameEvent(GameEvent.BLOCK_CHANGE, pos,
                GameEvent.Context.of(player, server.getBlockState(pos)));
        event.setCancellationResult(InteractionResult.CONSUME);
    }

    private static boolean mayChange(Level level, Player player, BlockPos pos,
                                     Direction face, ItemStack stack) {
        return !level.isOutsideBuildHeight(pos)
                && level.hasChunkAt(pos)
                && level.getWorldBorder().isWithinBounds(pos)
                && level.mayInteract(player, pos)
                && player.mayUseItemAt(pos.relative(face), face, stack);
    }

    private static WeatherState previous(WeatherState age) {
        return switch (age) {
            case UNAFFECTED, EXPOSED -> WeatherState.UNAFFECTED;
            case WEATHERED -> WeatherState.EXPOSED;
            case OXIDIZED -> WeatherState.WEATHERED;
        };
    }

    private static boolean replace(ServerLevel level, BlockPos pos, BlockState source,
                                   BlockState target, String base) {
        if (!level.hasChunkAt(pos) || !level.getBlockState(pos).equals(source)
                || source.getBlock() == target.getBlock()) {
            return false;
        }
        return switch (base) {
            case "copper_door" -> CopperDoors.replace(level, pos, target);
            case "copper_chest" -> CopperChests.replace(level, pos, target);
            default -> level.setBlock(pos, target, Block.UPDATE_ALL);
        };
    }

    private static void onGameEvent(VanillaGameEvent event) {
        if (event.isCanceled() || event.getVanillaEvent() != GameEvent.LIGHTNING_STRIKE
                || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getContext().sourceEntity() instanceof LightningBolt bolt)) {
            return;
        }

        Vec3 location = event.getEventPosition();
        BlockPos strike = BlockPos.containing(location.x, location.y - 1.0E-6D, location.z);
        if (!level.hasChunkAt(strike)) {
            return;
        }
        BlockState struck = level.getBlockState(strike);
        BlockPos origin = strike;
        if (struck.is(Blocks.LIGHTNING_ROD)) {
            origin = strike.relative(struck.getValue(LightningRodBlock.FACING).getOpposite());
        }
        if (!level.hasChunkAt(origin) || level.isOutsideBuildHeight(origin)) {
            return;
        }

        BlockState source = level.getBlockState(origin);
        Finish finish = CopperSet.finish(source.getBlock());
        String base = CopperSet.base(source.getBlock());
        if (finish == null) {
            if (!vanillaCopper(source.getBlock())) {
                return;
            }
        } else if (finish.waxed() || base == null
                || (finish.age() != WeatherState.UNAFFECTED
                && !clean(level, origin, source, base, WeatherState.UNAFFECTED))) {
            return;
        }

        // Keep the supplementary walk independent of vanilla's random stream.
        RandomSource random = RandomSource.create(bolt.getUUID().getLeastSignificantBits());
        int walks = 3 + random.nextInt(3);
        for (int i = 0; i < walks; i++) {
            BlockPos cursor = origin;
            int steps = 1 + random.nextInt(8);
            for (int j = 0; j < steps; j++) {
                BlockPos next = cleanNearby(level, cursor, random);
                if (next == null) {
                    break;
                }
                cursor = next;
            }
        }
    }

    private static boolean vanillaCopper(Block block) {
        if (!(block instanceof WeatheringCopper)) {
            return false;
        }
        Block first = WeatheringCopper.getFirst(block);
        return first == Blocks.COPPER_BLOCK || first == Blocks.CUT_COPPER
                || first == Blocks.CUT_COPPER_STAIRS || first == Blocks.CUT_COPPER_SLAB;
    }

    private static BlockPos cleanNearby(ServerLevel level, BlockPos center, RandomSource random) {
        for (int attempt = 0; attempt < 10; attempt++) {
            BlockPos pos = center.offset(random.nextInt(3) - 1,
                    random.nextInt(3) - 1, random.nextInt(3) - 1);
            if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) {
                continue;
            }
            BlockState source = level.getBlockState(pos);
            Finish finish = CopperSet.finish(source.getBlock());
            if (finish == null && vanillaCopper(source.getBlock())) {
                // LightningBolt owns all vanilla copper state changes and sparks.
                return pos;
            }
            String base = CopperSet.base(source.getBlock());
            if (finish == null || finish.waxed() || base == null) {
                continue;
            }
            if (finish.age() != WeatherState.UNAFFECTED
                    && !clean(level, pos, source, base, previous(finish.age()))) {
                continue;
            }
            level.levelEvent(ELECTRIC_SPARK, pos, -1);
            return pos;
        }
        return null;
    }

    private static boolean clean(ServerLevel level, BlockPos pos, BlockState source,
                                 String base, WeatherState age) {
        Block target = CopperSet.get(base, new Finish(age, false));
        return target != null && replace(level, pos, source, target.withPropertiesOf(source), base);
    }
}
