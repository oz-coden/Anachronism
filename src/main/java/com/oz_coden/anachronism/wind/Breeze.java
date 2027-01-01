package com.oz_coden.anachronism.wind;

import com.oz_coden.anachronism.ModAudio;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class Breeze extends Monster {
    private static final double FOLLOW_RANGE = 32.0D;
    private static final double FIRE_RANGE = 24.0D;
    private static final double MIN_FIRE_DISTANCE = 3.0D;
    private static final int CHARGE_TICKS = 18;
    private static final int SHOT_COOLDOWN = 42;
    private static final int HOP_COOLDOWN = 32;

    public Breeze(EntityType<? extends Breeze> type, Level level) {
        super(type, level);
        this.xpReward = 10;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 30.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.29D)
                .add(Attributes.FOLLOW_RANGE, FOLLOW_RANGE)
                .add(Attributes.ATTACK_DAMAGE, 2.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.1D);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new WindCombatGoal());
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.85D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean checkSpawnObstruction(LevelReader level) {
        return super.checkSpawnObstruction(level)
                && level.noCollision(this, this.getBoundingBox());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return ModAudio.get(onGround() ? "entity.breeze.idle" : "entity.breeze.idle_air");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return ModAudio.get("entity.breeze.hurt");
    }

    @Override
    protected SoundEvent getDeathSound() {
        return ModAudio.get("entity.breeze.death");
    }

    private boolean hopping;

    @Override
    public void tick() {
        super.tick();
        if (hopping && onGround() && getDeltaMovement().y <= 0) {
            hopping = false;
            ModAudio.play(this, "entity.breeze.land");
        }
    }

    private void windParticles(ServerLevel level, double height, int count, double spread) {
        level.sendParticles(ParticleTypes.CLOUD,
                this.getX(), this.getY() + height, this.getZ(),
                count, spread, 0.08D, spread, 0.025D);
    }

    private final class WindCombatGoal extends Goal {
        private LivingEntity chargeTarget;
        private int chargeTicks;
        private int shotDelay;
        private int hopDelay;
        private int pathDelay;
        private int strafeDelay;
        private int unseenTicks;
        private boolean clockwise;

        private WindCombatGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = Breeze.this.getTarget();
            return target != null
                    && target.isAlive()
                    && target.level() == Breeze.this.level()
                    && Breeze.this.canAttack(target)
                    && Breeze.this.distanceToSqr(target) <= FOLLOW_RANGE * FOLLOW_RANGE;
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            Breeze.this.getNavigation().stop();
            this.chargeTarget = null;
            this.chargeTicks = 0;
            this.shotDelay = Math.max(this.shotDelay, 16 + Breeze.this.random.nextInt(10));
            this.hopDelay = Math.max(this.hopDelay, 8 + Breeze.this.random.nextInt(12));
            this.pathDelay = 0;
            this.strafeDelay = 20;
            this.unseenTicks = 0;
            this.clockwise = Breeze.this.random.nextBoolean();
        }

        @Override
        public void stop() {
            Breeze.this.getNavigation().stop();
            Breeze.this.setXxa(0.0F);
            Breeze.this.setZza(0.0F);
            this.cancelCharge();
            this.unseenTicks = 0;
        }

        private void cancelCharge() {
            if (this.chargeTicks > 0) {
                this.shotDelay = Math.max(this.shotDelay, 16);
            }
            this.chargeTicks = 0;
            this.chargeTarget = null;
        }

        @Override
        public void tick() {
            if (!(Breeze.this.level() instanceof ServerLevel level)) {
                return;
            }
            LivingEntity target = Breeze.this.getTarget();
            if (target == null || !target.isAlive() || target.level() != level) {
                this.cancelCharge();
                return;
            }

            if (this.shotDelay > 0) {
                --this.shotDelay;
            }
            if (this.hopDelay > 0) {
                --this.hopDelay;
            }
            if (this.pathDelay > 0) {
                --this.pathDelay;
            }
            if (--this.strafeDelay <= 0) {
                this.clockwise = !this.clockwise;
                if (Breeze.this.onGround() && this.chargeTicks == 0) ModAudio.play(Breeze.this, "entity.breeze.slide");
                this.strafeDelay = 22 + Breeze.this.random.nextInt(25);
            }

            Breeze.this.getLookControl().setLookAt(target, 35.0F, 30.0F);
            double distanceSqr = Breeze.this.distanceToSqr(target);
            boolean visible = Breeze.this.getSensing().hasLineOfSight(target);
            this.unseenTicks = visible ? 0 : Math.min(100, this.unseenTicks + 1);
            boolean canShoot = visible
                    && distanceSqr >= MIN_FIRE_DISTANCE * MIN_FIRE_DISTANCE
                    && distanceSqr <= FIRE_RANGE * FIRE_RANGE
                    && !Breeze.this.isInWaterOrBubble()
                    && !Breeze.this.isInLava()
                    && !Breeze.this.isInWall();

            if (this.chargeTicks > 0) {
                if (!canShoot || target != this.chargeTarget) {
                    this.cancelCharge();
                } else {
                    this.tickCharge(level, target);
                    return;
                }
            }

            if (canShoot && this.shotDelay == 0 && Breeze.this.onGround()) {
                this.beginCharge(level, target);
                return;
            }

            if (!visible || distanceSqr > FIRE_RANGE * FIRE_RANGE) {
                Breeze.this.setXxa(0.0F);
                if (this.unseenTicks > 60) {
                    Breeze.this.getNavigation().stop();
                    Breeze.this.setTarget(null);
                    return;
                }
                if (this.pathDelay == 0) {
                    this.pathDelay = 20 + Breeze.this.random.nextInt(10);
                    Breeze.this.getNavigation().moveTo(target, 1.1D);
                }
                return;
            }

            Breeze.this.getNavigation().stop();
            if (!Breeze.this.onGround() || Breeze.this.isInWaterOrBubble()
                    || Breeze.this.isInLava()) {
                Breeze.this.setXxa(0.0F);
                return;
            }

            if (this.hopDelay == 0 && (this.shotDelay > 12 || distanceSqr < 25.0D)) {
                this.hopDelay = 12;
                if (this.tryHop(level, target, distanceSqr)) {
                    this.hopDelay = HOP_COOLDOWN + Breeze.this.random.nextInt(19);
                    return;
                }
            }

            float forward = distanceSqr < 36.0D ? -0.65F
                    : distanceSqr > 225.0D ? 0.7F : 0.0F;
            float sideways = this.clockwise ? 0.75F : -0.75F;
            if (Breeze.this.horizontalCollision && this.strafeDelay > 8) {
                this.clockwise = !this.clockwise;
                this.strafeDelay = 8;
                sideways = -sideways;
            }
            Breeze.this.getMoveControl().strafe(forward, sideways);
        }

        private void beginCharge(ServerLevel level, LivingEntity target) {
            this.chargeTarget = target;
            this.chargeTicks = CHARGE_TICKS;
            Breeze.this.getNavigation().stop();
            Breeze.this.setXxa(0.0F);
            Breeze.this.setZza(0.0F);
            Breeze.this.playSound(ModAudio.get("entity.breeze.inhale"), 0.8F, 1F);
            Breeze.this.windParticles(level, Breeze.this.getBbHeight() * 0.65D, 8, 0.35D);
        }

        private void tickCharge(ServerLevel level, LivingEntity target) {
            Breeze.this.getNavigation().stop();
            Breeze.this.setXxa(0.0F);
            Breeze.this.setZza(0.0F);
            --this.chargeTicks;
            if (chargeTicks == CHARGE_TICKS / 2) ModAudio.play(Breeze.this, "entity.breeze.charge");
            if (this.chargeTicks > 0) {
                if (this.chargeTicks % 3 == 0) {
                    double spread = 0.12D + 0.3D * this.chargeTicks / CHARGE_TICKS;
                    Breeze.this.windParticles(level, Breeze.this.getBbHeight() * 0.7D, 4, spread);
                }
                return;
            }

            this.chargeTarget = null;
            this.shotDelay = SHOT_COOLDOWN + Breeze.this.random.nextInt(15);
            Vec3 aim = new Vec3(target.getX(), target.getY(0.4D), target.getZ());
            Vec3 direction = aim.subtract(Breeze.this.getEyePosition());
            double lengthSqr = direction.lengthSqr();
            if (!Double.isFinite(lengthSqr) || lengthSqr < 1.0E-6D) {
                return;
            }
            if (WindCharge.fire(level, Breeze.this, direction.normalize(), true)) {
                Breeze.this.playSound(ModAudio.get("entity.breeze.shoot"), 1F, 1F);
                Breeze.this.windParticles(level, Breeze.this.getEyeHeight(), 9, 0.24D);
            }
        }

        private boolean tryHop(ServerLevel level, LivingEntity target, double distanceSqr) {
            double dx = target.getX() - Breeze.this.getX();
            double dz = target.getZ() - Breeze.this.getZ();
            double horizontalSqr = dx * dx + dz * dz;
            if (!Double.isFinite(horizontalSqr) || horizontalSqr < 1.0E-5D) {
                return false;
            }
            double inverseLength = 1.0D / Math.sqrt(horizontalSqr);
            dx *= inverseLength;
            dz *= inverseLength;
            double forward = distanceSqr < 49.0D ? -0.85D
                    : distanceSqr > 196.0D ? 0.7D : -0.15D;
            double side = this.clockwise ? 1.0D : -1.0D;

            for (int attempt = 0; attempt < 2; ++attempt) {
                Vec3 horizontal = new Vec3(dx * forward - dz * side, 0.0D,
                        dz * forward + dx * side).normalize().scale(0.48D);
                if (this.hasHopSpace(level, horizontal)) {
                    Breeze.this.getNavigation().stop();
                    Breeze.this.setXxa(0.0F);
                    Breeze.this.setZza(0.0F);
                    Breeze.this.setDeltaMovement(horizontal.x, 0.48D, horizontal.z);
                    Breeze.this.hasImpulse = true;
                    hopping = true;
                    Breeze.this.playSound(ModAudio.get("entity.breeze.jump"), 0.75F, 1F);
                    Breeze.this.windParticles(level, 0.12D, 7, 0.32D);
                    if (attempt != 0) {
                        this.clockwise = !this.clockwise;
                    }
                    return true;
                }
                side = -side;
            }
            return false;
        }

        private boolean hasHopSpace(ServerLevel level, Vec3 horizontal) {
            AABB start = Breeze.this.getBoundingBox();
            AABB area = start.expandTowards(horizontal.scale(9.0D))
                    .inflate(0.15D, 0.0D, 0.15D)
                    .expandTowards(0.0D, 2.0D, 0.0D)
                    .expandTowards(0.0D, -0.5D, 0.0D);
            if (area.minY < level.getMinBuildHeight() || area.maxY >= level.getMaxBuildHeight()
                    || !level.getWorldBorder().isWithinBounds(area)
                    || !level.hasChunksAt(BlockPos.containing(area.minX, area.minY, area.minZ),
                            BlockPos.containing(area.maxX, area.maxY, area.maxZ))) {
                return false;
            }

            double vx = horizontal.x;
            double vz = horizontal.z;
            double vy = 0.48D;
            double height = 0.0D;
            AABB box = start;
            for (int step = 0; step < 14; ++step) {
                double nextHeight = Math.max(0.0D, height + vy);
                double rise = nextHeight - height;
                AABB swept = box.expandTowards(vx, rise, vz);
                if (!level.noCollision(Breeze.this, swept) || level.containsAnyLiquid(swept)) {
                    return false;
                }
                box = box.move(vx, rise, vz);
                if (nextHeight == 0.0D && vy < 0.0D) {
                    AABB feet = new AABB(box.minX + 0.05D, box.minY - 0.35D,
                            box.minZ + 0.05D, box.maxX - 0.05D, box.minY,
                            box.maxZ - 0.05D);
                    BlockPos below = BlockPos.containing(
                            Mth.lerp(0.5D, box.minX, box.maxX), box.minY - 0.1D,
                            Mth.lerp(0.5D, box.minZ, box.maxZ));
                    return !level.containsAnyLiquid(feet)
                            && level.getBlockState(below).isCollisionShapeFullBlock(level, below);
                }
                height = nextHeight;
                vy = (vy - 0.08D) * 0.98D;
                double drag = step == 0 ? 0.546D : 0.91D;
                vx *= drag;
                vz *= drag;
            }
            return false;
        }
    }
}
