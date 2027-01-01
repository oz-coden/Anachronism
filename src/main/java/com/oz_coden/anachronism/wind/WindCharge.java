package com.oz_coden.anachronism.wind;

import com.oz_coden.anachronism.ModAudio;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;

public final class WindCharge extends Projectile {
    private static final EntityDataAccessor<Boolean> FROM_BREEZE =
            SynchedEntityData.defineId(WindCharge.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_LIFETIME = 80;
    private static final int OWNER_GRACE = 5;
    private static final double PLAYER_SPEED = 1.65D;
    private static final double BREEZE_SPEED = 1.20D;
    private static final double MAX_SPEED = 2.0D;
    private static final double PLAYER_RADIUS = 3.5D;
    private static final double BREEZE_RADIUS = 3.0D;
    private static final double EPSILON = 1.0E-7D;
    private static final int CHUNK_MARGIN = 2;

    private int flightTicks;
    private boolean detonated;

    public WindCharge(EntityType<? extends WindCharge> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(FROM_BREEZE, false);
    }

    public boolean isFromBreeze() {
        return entityData.get(FROM_BREEZE);
    }

    public static boolean fire(ServerLevel level, LivingEntity owner, Vec3 direction, boolean fromBreeze) {
        if (level == null || owner == null || direction == null
                || owner.level() != level || !owner.isAlive() || owner.isRemoved()
                || owner.isSpectator() || !finite(direction)) {
            return false;
        }
        if (fromBreeze ? !(owner instanceof Breeze) : !(owner instanceof ServerPlayer)) {
            return false;
        }

        double lengthSquared = direction.lengthSqr();
        if (!Double.isFinite(lengthSquared) || lengthSquared < EPSILON) {
            return false;
        }

        Vec3 origin = owner.getEyePosition();
        Vec3 velocity = direction.scale((fromBreeze ? BREEZE_SPEED : PLAYER_SPEED)
                / Math.sqrt(lengthSquared));
        Vec3 end = origin.add(velocity);
        if (!validPosition(level, origin) || !validPosition(level, end)
                || !loadedSegment(level, origin, end)) {
            return false;
        }

        WindCharge charge = WindKit.WIND_CHARGE_ENTITY.get().create(level);
        if (charge == null) {
            return false;
        }
        charge.setOwner(owner);
        charge.entityData.set(FROM_BREEZE, fromBreeze);
        charge.moveTo(origin.x, origin.y, origin.z, owner.getYRot(), owner.getXRot());
        charge.setDeltaMovement(velocity);
        charge.setNoGravity(true);
        return level.addFreshEntity(charge);
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static boolean validPosition(ServerLevel level, Vec3 position) {
        if (!finite(position) || Math.abs(position.x) >= 30000000.0D
                || Math.abs(position.z) >= 30000000.0D
                || position.y < level.getMinBuildHeight()
                || position.y >= level.getMaxBuildHeight()) {
            return false;
        }
        return level.getWorldBorder().isWithinBounds(BlockPos.containing(position));
    }

    // getChunkNow never requests generation or adds a chunk ticket. The margin also
    // covers the projectile box and neighboring blocks consulted by vanilla shapes.
    private static boolean loadedSegment(ServerLevel level, Vec3 start, Vec3 end) {
        int minX = (Mth.floor(Math.min(start.x, end.x)) - CHUNK_MARGIN) >> 4;
        int maxX = (Mth.floor(Math.max(start.x, end.x)) + CHUNK_MARGIN) >> 4;
        int minZ = (Mth.floor(Math.min(start.z, end.z)) - CHUNK_MARGIN) >> 4;
        int maxZ = (Mth.floor(Math.max(start.z, end.z)) + CHUNK_MARGIN) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public boolean isOnPortalCooldown() {
        // Exclude this projectile from the end gateway's own entity scan.
        return true;
    }

    private float flightDrag() {
        return isInWater() ? 0.8F : 0.99F;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected void checkInsideBlocks() {
        // Skip block contact behavior; the server performs a swept ray instead.
    }

    @Override
    public void tick() {
        if (level().isClientSide) {
            // Prediction is visual only. Spawn, collision and removal are authoritative.
            Vec3 motion = getDeltaMovement();
            if (finite(motion) && motion.lengthSqr() <= MAX_SPEED * MAX_SPEED) {
                updateInWaterStateAndDoFluidPushing();
                float drag = flightDrag();
                setPos(position().add(motion));
                setDeltaMovement(motion.scale(drag));
                level().addParticle(isFromBreeze() ? ParticleTypes.CLOUD : ParticleTypes.POOF,
                        getX(), getY(), getZ(), -motion.x * 0.035D,
                        -motion.y * 0.035D, -motion.z * 0.035D);
            }
            return;
        }

        if (!(level() instanceof ServerLevel server) || detonated || flightTicks >= MAX_LIFETIME) {
            discard();
            return;
        }

        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        double speedSquared = motion.lengthSqr();
        if (!finite(motion) || speedSquared < EPSILON || speedSquared > MAX_SPEED * MAX_SPEED) {
            discard();
            return;
        }
        Vec3 end = start.add(motion);
        if (!validPosition(server, start) || !validPosition(server, end)
                || !loadedSegment(server, start, end)) {
            discard();
            return;
        }

        Entity owner = getOwner();
        if (!(owner instanceof LivingEntity living) || !living.isAlive()
                || living.level() != server || living.isSpectator()
                || (isFromBreeze() ? !(living instanceof Breeze) : !(living instanceof ServerPlayer))) {
            discard();
            return;
        }

        flightTicks++;
        // Projectile.tick retains ownership and base fluid bookkeeping without
        // ThrowableProjectile's portal and gateway transfer branches.
        super.tick();
        if (isRemoved() || detonated) {
            return;
        }
        if (level() != server || !position().equals(start) || !getDeltaMovement().equals(motion)) {
            return;
        }

        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS
                && !ForgeEventFactory.onProjectileImpact(this, hit)) {
            onHit(hit);
        }
        if (isRemoved() || detonated || level() != server
                || !position().equals(start) || !getDeltaMovement().equals(motion)) {
            return;
        }

        updateRotation();
        if (isInWater()) {
            for (int i = 0; i < 4; i++) {
                server.addParticle(ParticleTypes.BUBBLE, end.x - motion.x * 0.25D,
                        end.y - motion.y * 0.25D, end.z - motion.z * 0.25D,
                        motion.x, motion.y, motion.z);
            }
        }
        setDeltaMovement(motion.scale(flightDrag()));
        setPos(end);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (level().isClientSide || target instanceof WindCharge || !target.isAlive()
                || target.isSpectator()) {
            return false;
        }
        Entity owner = getOwner();
        if (owner == null) {
            return false;
        }
        if (flightTicks <= OWNER_GRACE && target.isPassengerOfSameVehicle(owner)) {
            return false;
        }
        if (isFromBreeze() && target instanceof Breeze) {
            return false;
        }
        if (owner instanceof ServerPlayer shooter && target instanceof Player player
                && player != shooter && !shooter.canHarmPlayer(player)) {
            return false;
        }
        return super.canHitEntity(target);
    }

    @Override
    protected void onHit(HitResult hit) {
        if (!(level() instanceof ServerLevel server) || detonated || isRemoved()
                || hit.getType() == HitResult.Type.MISS) {
            return;
        }
        detonated = true;
        Entity rawOwner = getOwner();
        if (!(rawOwner instanceof LivingEntity owner) || !owner.isAlive()) {
            discard();
            return;
        }

        Vec3 center = hit.getLocation();
        Entity direct = null;
        if (hit instanceof BlockHitResult blockHit) {
            if (blockHit.isInside()) {
                discard();
                return;
            }
            // Place the pressure source on the accessible side of the hit face.
            center = center.add(Vec3.atLowerCornerOf(blockHit.getDirection().getNormal()).scale(0.025D));
        } else if (hit instanceof EntityHitResult entityHit) {
            direct = entityHit.getEntity();
            var box = direct.getBoundingBox().inflate(0.3);
            Vec3 start = position();
            center = box.contains(start) ? start : box.clip(start, start.add(getDeltaMovement())).orElse(center);
            center = center.subtract(getDeltaMovement().normalize().scale(0.025D));
        }

        if (validPosition(server, center) && loadedSegment(server, position(), center)) {
            burst(server, owner, center, direct);
        }
        discard();
    }

    private void burst(ServerLevel server, LivingEntity owner, Vec3 center, Entity direct) {
        boolean breeze = isFromBreeze();
        double radius = breeze ? BREEZE_RADIUS : PLAYER_RADIUS;
        AABB area = new AABB(center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius);

        for (LivingEntity target : server.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity.isAlive() && !entity.isSpectator())) {
            boolean self = target == owner;
            if (breeze && (self || target instanceof Breeze)) {
                continue;
            }
            if (!self && owner instanceof ServerPlayer shooter && target instanceof Player player
                    && !shooter.canHarmPlayer(player)) {
                continue;
            }
            if (target instanceof Player player && player.getAbilities().flying) {
                continue;
            }

            AABB box = target.getBoundingBox();
            Vec3 nearest = new Vec3(Mth.clamp(center.x, box.minX, box.maxX),
                    Mth.clamp(center.y, box.minY, box.maxY),
                    Mth.clamp(center.z, box.minZ, box.maxZ));
            double distance = center.distanceTo(nearest);
            if (distance >= radius) {
                continue;
            }

            Vec3 torso = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.5D,
                    target.getZ());
            if (!visible(server, center, torso)) {
                continue;
            }

            double falloff = 1.0D - distance / radius;
            if (!self && target == direct) {
                target.hurt(server.damageSources().thrown(this, owner), breeze ? 2.0F : 1.0F);
                if (!target.isAlive()) {
                    continue;
                }
            }
            if (self) {
                boostOwner(target, center, torso, falloff);
            } else {
                pushTarget(target, center, torso, falloff, breeze);
            }
        }

        server.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z,
                breeze ? 18 : 26, 0.35D, 0.25D, 0.35D, 0.12D);
        server.playSound(null, center.x, center.y, center.z, ModAudio.get(breeze ? "entity.breeze.wind_burst" : "entity.wind_charge.wind_burst"),
                breeze ? SoundSource.HOSTILE : SoundSource.PLAYERS,
                0.8F, breeze ? 1.15F : 1.45F);
    }

    private boolean visible(ServerLevel server, Vec3 source, Vec3 destination) {
        if (!validPosition(server, destination)
                || source.distanceToSqr(destination) > 256.0D
                || !loadedSegment(server, source, destination)) {
            return false;
        }
        if (source.distanceToSqr(destination) < EPSILON) {
            return true;
        }
        BlockHitResult obstacle = server.clip(new ClipContext(source, destination,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return obstacle.getType() == HitResult.Type.MISS;
    }

    private static void boostOwner(LivingEntity owner, Vec3 center, Vec3 torso, double falloff) {
        Vec3 old = owner.getDeltaMovement();
        if (!finite(old)) {
            return;
        }
        Vec3 offset = torso.subtract(center);
        double horizontal = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        double x = old.x;
        double z = old.z;
        if (horizontal > 0.05D) {
            double strength = 0.75D * falloff * Math.min(1.0D, horizontal);
            x += offset.x / horizontal * strength;
            z += offset.z / horizontal * strength;
        }
        double speed = Math.sqrt(x * x + z * z);
        if (speed > 1.25D) {
            x *= 1.25D / speed;
            z *= 1.25D / speed;
        }

        double y = old.y;
        // Only a burst below the player's center can provide upward lift.
        // A low ceiling cannot be exploited to stack vertical impulses.
        if (offset.y > 0.0D) {
            double lift = 1.05D * falloff * Math.min(1.0D, offset.y / 0.65D);
            if (y < 1.05D) {
                y = Math.min(1.05D, Math.max(0.0D, y) + lift);
            }
        }
        if (y > old.y && y > 0 && owner instanceof net.minecraft.server.level.ServerPlayer player)
            WindLanding.begin(player);
        owner.setDeltaMovement(x, y, z);
        owner.hurtMarked = true;
    }

    private static void pushTarget(LivingEntity target, Vec3 center, Vec3 torso,
                                   double falloff, boolean breeze) {
        double resistance = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE),
                0.0D, 1.0D);
        double strength = falloff * (1.0D - resistance) * (breeze ? 0.85D : 1.10D);
        if (strength < EPSILON) {
            return;
        }
        Vec3 offset = torso.subtract(center);
        Vec3 direction = offset.lengthSqr() < EPSILON
                ? new Vec3(0.0D, 1.0D, 0.0D) : offset.normalize();
        double vertical = Mth.clamp(direction.y * 0.55D + 0.30D, -0.25D, 0.85D);
        target.push(direction.x * strength, vertical * strength, direction.z * strength);
        target.hurtMarked = true;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("FromBreeze", isFromBreeze());
        tag.putInt("FlightTicks", flightTicks);
        tag.putBoolean("Detonated", detonated);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(FROM_BREEZE, tag.getBoolean("FromBreeze"));
        flightTicks = Mth.clamp(tag.getInt("FlightTicks"), 0, MAX_LIFETIME);
        detonated = tag.getBoolean("Detonated");
        setNoGravity(true);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
