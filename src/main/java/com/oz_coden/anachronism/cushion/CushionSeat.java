package com.oz_coden.anachronism.cushion;

import com.oz_coden.anachronism.ModAudio;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

final class CushionSeat extends Entity {
    private static final double SURFACE_HEIGHT = 0.25D;
    private static final Direction[] SIDES = {
            Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST
    };

    private boolean closing;

    CushionSeat(EntityType<? extends CushionSeat> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        setInvisible(true);
        setInvulnerable(true);
    }

    private static List<CushionSeat> seatsAt(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(CushionSeat.class, new AABB(pos),
                seat -> !seat.isRemoved() && seat.blockPosition().equals(pos));
    }

    static void trySit(ServerLevel level, BlockPos pos, Player player) {
        if (player.level() != level || player.isPassenger() || player.isSpectator()
                || !player.isAlive() || !level.hasChunkAt(pos)
                || !(level.getBlockState(pos).getBlock() instanceof CushionBlock)) {
            return;
        }

        // A seat is reserved as soon as it enters the server's entity list.
        if (!seatsAt(level, pos).isEmpty()) {
            return;
        }

        Vec3 surface = new Vec3(pos.getX() + 0.5D, pos.getY() + SURFACE_HEIGHT,
                pos.getZ() + 0.5D);
        AABB standing = player.getDimensions(Pose.STANDING).makeBoundingBox(surface);
        if (!level.getWorldBorder().isWithinBounds(standing)
                || !level.noCollision(player, standing)) {
            return;
        }

        CushionSeat seat = CushionKit.SEAT.get().create(level);
        if (seat == null) {
            return;
        }
        seat.moveTo(surface.x, surface.y, surface.z, player.getYRot(), 0.0F);
        if (!level.addFreshEntity(seat)) {
            seat.discard();
            return;
        }

        if (seat.isRemoved() || !(level.getBlockState(pos).getBlock() instanceof CushionBlock)
                || !player.startRiding(seat)) {
            seat.close();
        } else {
            ModAudio.block(level, pos, "entity.cushion.sit");
        }
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (passenger instanceof Player) ModAudio.block(level(), blockPosition(), "entity.cushion.get_up");
    }

    static void removeAt(ServerLevel level, BlockPos pos) {
        for (CushionSeat seat : seatsAt(level, pos)) {
            seat.close();
        }
    }

    void close() {
        if (closing || isRemoved()) {
            return;
        }
        closing = true;
        ejectPassengers();
        discard();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !closing && !isRemoved() && getPassengers().isEmpty()
                && passenger instanceof Player player && player.isAlive()
                && !player.isSpectator() && player.level() == level();
    }

    @Override
    public double getPassengersRidingOffset() {
        return 0.0D;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || isRemoved()) {
            return;
        }

        BlockPos pos = blockPosition();
        Entity rider = getFirstPassenger();
        if (!server.hasChunkAt(pos)
                || !(server.getBlockState(pos).getBlock() instanceof CushionBlock)
                || getPassengers().size() != 1
                || !(rider instanceof Player player)
                || !player.isAlive() || player.isRemoved() || player.isSpectator()
                || player.level() != server || player.getVehicle() != this) {
            close();
        }
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        BlockPos anchor = blockPosition();
        if (!(level() instanceof ServerLevel server) || !server.hasChunkAt(anchor)) {
            return position();
        }

        Direction facing = passenger.getDirection();
        Vec3 result = safeLocation(server, passenger, anchor.relative(facing));
        if (result != null) {
            return result;
        }

        for (Direction side : SIDES) {
            if (side != facing) {
                result = safeLocation(server, passenger, anchor.relative(side));
                if (result != null) {
                    return result;
                }
            }
        }

        result = safeLocation(server, passenger, anchor);
        if (result != null) {
            return result;
        }

        for (Direction side : SIDES) {
            result = safeLocation(server, passenger, anchor.relative(side).above());
            if (result != null) {
                return result;
            }
        }

        result = safeLocation(server, passenger, anchor.above());
        if (result != null) return result;
        // Do not force a teleport through solid blocks or into an unloaded chunk.
        return position();
    }

    private static Vec3 safeLocation(ServerLevel level, LivingEntity passenger, BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isOutsideBuildHeight(pos)
                || level.isOutsideBuildHeight(pos.above())
                || !level.getWorldBorder().isWithinBounds(pos)) {
            return null;
        }
        if (dangerous(level.getBlockState(pos.below()))
                || dangerous(level.getBlockState(pos))
                || dangerous(level.getBlockState(pos.above()))) {
            return null;
        }

        Vec3 location = DismountHelper.findSafeDismountLocation(
                passenger.getType(), level, pos, true);
        if (location == null) {
            return null;
        }
        AABB bounds = passenger.getDimensions(Pose.STANDING).makeBoundingBox(location);
        if (!level.getWorldBorder().isWithinBounds(bounds)
                || !level.noCollision(passenger, bounds)) {
            return null;
        }
        AABB inside = bounds.deflate(1.0e-6);
        for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(inside.minX, inside.minY, inside.minZ),
                BlockPos.containing(inside.maxX, inside.maxY, inside.maxZ))) {
            if (!level.hasChunkAt(cell) || dangerous(level.getBlockState(cell))) return null;
        }
        return location;
    }

    private static boolean dangerous(BlockState state) {
        return !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
                || state.is(Blocks.WITHER_ROSE);
    }

    @Override
    protected void defineSynchedData() {
        // The vanilla entity flags carry invisibility and gravity state.
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // No persistent anchor or passenger state belongs to a temporary seat.
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // EntityType.noSave() excludes this entity from world persistence.
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
