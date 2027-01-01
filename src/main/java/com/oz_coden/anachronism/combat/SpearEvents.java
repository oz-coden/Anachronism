package com.oz_coden.anachronism.combat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ItemAttributeModifierEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

public final class SpearEvents {
    // Provisional balance. Movement is measured in blocks per server tick.
    private static final int CHARGE_WARMUP = 10;
    private static final int TARGET_COOLDOWN = 16;
    private static final int THRUST_COOLDOWN = 12;
    private static final int LUNGE_COOLDOWN = 30;
    private static final int STATE_TIMEOUT = 60;
    private static final double MAX_REACH = 5.5D;
    private static final double MAX_SAMPLE_DISTANCE = 2.0D;
    private static final double MAX_CLOSING_SPEED = 1.5D;
    private static final double MIN_CHARGE_FORWARD = 0.18D;
    private static final double THRUST_THRESHOLD = 0.20D;
    private static final double THRUST_MULTIPLIER = 5.0D;
    private static final double THRUST_CAP = 4.0D;
    private static final double CHARGE_THRESHOLD = 0.22D;
    private static final double CHARGE_MULTIPLIER = 12.0D;
    private static final double CHARGE_CAP = 12.0D;
    private static final double EPSILON = 1.0E-7D;

    private static final Map<UUID, State> STATES = new HashMap<>();
    private static long clock;
    private static boolean registered;

    private SpearEvents() {
    }

    public static synchronized void register() {
        if (!registered) {
            MinecraftForge.EVENT_BUS.register(SpearEvents.class);
            registered = true;
        }
    }

    private static final class State {
        private final Map<UUID, Long> targetUntil = new HashMap<>();
        private long lastActive;
        private long lastSample = -2L;
        private long lastAttempt = -1L;
        private long nextThrust;
        private long nextLunge;
        private int sourceId = -1;
        private Vec3 previousPosition;
        private Vec3 movement = Vec3.ZERO;
        private boolean resolving;

        private void clearMotion() {
            lastSample = -2L;
            sourceId = -1;
            previousPosition = null;
            movement = Vec3.ZERO;
        }

        private void sample(ServerPlayer player) {
            Entity source = player.getRootVehicle();
            Vec3 position = source.position();
            movement = Vec3.ZERO;
            if (lastSample == clock - 1L && sourceId == source.getId() && previousPosition != null) {
                movement = validMovement(position.subtract(previousPosition));
            }
            sourceId = source.getId();
            previousPosition = position;
            lastSample = clock;
            lastActive = clock;
            targetUntil.values().removeIf(until -> until <= clock);
        }

        private Vec3 currentMovement(ServerPlayer player) {
            if (sourceId != player.getRootVehicle().getId() || lastSample < clock - 1L) {
                return Vec3.ZERO;
            }
            return movement;
        }
    }

    @SubscribeEvent
    public static void onAttributes(ItemAttributeModifierEvent event) {
        if (event.getSlotType() == EquipmentSlot.MAINHAND
                && event.getItemStack().getItem() instanceof SpearItem spear) {
            spear.addAttributes(event);
        }
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        clock++;
        STATES.values().removeIf(state -> clock - state.lastActive > STATE_TIMEOUT);
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            ItemStack stack = player.getMainHandItem();
            if (!(stack.getItem() instanceof SpearItem) || !canAct(player)) {
                State existing = STATES.get(player.getUUID());
                if (existing != null) {
                    existing.clearMotion();
                }
                continue;
            }

            State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
            state.sample(player);
            if (player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND
                    && player.getUseItem() == stack && player.getTicksUsingItem() >= CHARGE_WARMUP
                    && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                charge(player, stack, state);
            }
        }
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            STATES.remove(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearMotion(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearMotion(player);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        STATES.clear();
        clock = 0L;
    }

    private static void clearMotion(ServerPlayer player) {
        State state = STATES.get(player.getUUID());
        if (state != null) {
            state.clearMotion();
        }
    }

    private static boolean canAct(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.isSleeping() && !player.isDeadOrDying();
    }

    static void thrust(ServerPlayer player, ItemStack stack, Entity requestedTarget) {
        if (!canAct(player) || player.isUsingItem() || stack != player.getMainHandItem()
                || !(stack.getItem() instanceof SpearItem) || stack.isEmpty()
                || player.getCooldowns().isOnCooldown(stack.getItem())
                || !(requestedTarget instanceof LivingEntity target)
                || target.level() != player.level()) {
            return;
        }
        State state = STATES.computeIfAbsent(player.getUUID(), ignored -> new State());
        state.lastActive = clock;
        if (state.resolving || state.lastAttempt == clock || clock < state.nextThrust
                || player.getAttackStrengthScale(0.0F) < 0.99F) {
            return;
        }
        state.lastAttempt = clock;
        // The packet's entity ID is only a request. Resolve the actual first hit again.
        if (firstHit(player) != target || !canHit(player, target, state)) {
            return;
        }
        double speed = closingSpeed(player, target, state);
        double bonus = SpearMath.bonus(speed, THRUST_THRESHOLD, THRUST_MULTIPLIER, THRUST_CAP);
        state.nextThrust = clock + THRUST_COOLDOWN;
        player.resetAttackStrengthTicker();
        strike(player, stack, target, state, bonus, false);
    }

    private static void charge(ServerPlayer player, ItemStack stack, State state) {
        if (state.resolving || clock < state.nextThrust) {
            return;
        }
        Vec3 direction = horizontalDirection(player);
        if (direction.lengthSqr() < EPSILON
                || state.currentMovement(player).dot(direction) < MIN_CHARGE_FORWARD) {
            return;
        }
        LivingEntity target = firstHit(player);
        if (target == null || !canHit(player, target, state)) {
            return;
        }
        double speed = closingSpeed(player, target, state);
        double bonus = SpearMath.bonus(speed, CHARGE_THRESHOLD, CHARGE_MULTIPLIER, CHARGE_CAP);
        // Holding the spear still, or following a faster retreating target, does no damage.
        if (!(bonus > 0.0D)) {
            return;
        }
        if (MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.AttackEntityEvent(player, target))
                || player.getMainHandItem() != stack || !canHit(player, target, state)) return;
        strike(player, stack, target, state, bonus, true);
    }

    private static LivingEntity firstHit(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        double reach = player.getAttributeValue(ForgeMod.ENTITY_REACH.get());
        if (!Double.isFinite(reach) || reach <= 0.0D) {
            return null;
        }
        reach = Math.min(reach, MAX_REACH);
        Vec3 origin = player.getEyePosition();
        Vec3 direction = player.getLookAngle();
        if (!finite(origin) || !finite(direction) || direction.lengthSqr() < EPSILON) {
            return null;
        }
        Vec3 end = origin.add(direction.normalize().scale(reach));
        BlockHitResult wall = level.clip(new ClipContext(origin, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player));
        double nearest = reach * reach + EPSILON;
        if (wall.getType() != HitResult.Type.MISS) {
            nearest = Math.min(nearest, origin.distanceToSqr(wall.getLocation()));
        }
        Entity winner = null;
        Entity vehicle = player.getRootVehicle();
        AABB search = new AABB(origin, end).inflate(0.25D);
        for (Entity candidate : level.getEntities(player, search, entity ->
                entity.isAlive() && !entity.isSpectator() && entity.isPickable()
                        && entity.getRootVehicle() != vehicle)) {
            AABB box = candidate.getBoundingBox();
            double distance;
            if (box.contains(origin)) {
                distance = 0.0D;
            } else {
                Optional<Vec3> intersection = box.clip(origin, end);
                if (intersection.isEmpty()) {
                    continue;
                }
                distance = origin.distanceToSqr(intersection.get());
            }
            if (distance < nearest) {
                nearest = distance;
                winner = candidate;
            }
        }
        // Non-living obstacles and protected entities must not be pierced.
        return winner instanceof LivingEntity living ? living : null;
    }

    private static boolean canHit(ServerPlayer player, LivingEntity target, State state) {
        if (target == player || !target.isAlive() || target.isRemoved() || target.isSpectator()
                || !target.isAttackable() || target.level() != player.level()
                || target.getRootVehicle() == player.getRootVehicle()
                || state.targetUntil.getOrDefault(target.getUUID(), 0L) > clock) {
            return false;
        }
        // Protect a rider's mount as well as the rider, and never hit a shared vehicle.
        return target.getRootVehicle().getSelfAndPassengers()
                .noneMatch(entity -> protectedEntity(player, entity));
    }

    private static boolean protectedEntity(ServerPlayer player, Entity entity) {
        if (entity == player || player.isAlliedTo(entity) || entity.isAlliedTo(player)) {
            return true;
        }
        if (entity instanceof Player other) {
            return !player.serverLevel().getServer().isPvpAllowed() || !player.canHarmPlayer(other);
        }
        if (entity instanceof OwnableEntity owned) {
            UUID ownerId = owned.getOwnerUUID();
            if (player.getUUID().equals(ownerId)) {
                return true;
            }
            LivingEntity owner = owned.getOwner();
            if (owner != null && (player.isAlliedTo(owner) || owner.isAlliedTo(player))) {
                return true;
            }
            if (owner instanceof Player other) {
                return !player.serverLevel().getServer().isPvpAllowed() || !player.canHarmPlayer(other);
            }
            // An unresolved owner must not provide a way around disabled PvP.
            return ownerId != null && owner == null && !player.serverLevel().getServer().isPvpAllowed();
        }
        return false;
    }

    private static double closingSpeed(ServerPlayer player, LivingEntity target, State state) {
        Entity targetSource = target.getRootVehicle();
        Vec3 offset = target.position().subtract(player.position());
        Vec3 horizontal = new Vec3(offset.x, 0.0D, offset.z);
        if (!finite(horizontal) || horizontal.lengthSqr() < EPSILON) {
            return 0.0D;
        }
        Vec3 targetMotion = validMovement(targetSource.position().subtract(
                targetSource.xo, targetSource.yo, targetSource.zo));
        Vec3 relative = state.currentMovement(player).subtract(targetMotion);
        double speed = relative.dot(horizontal.normalize());
        return Double.isFinite(speed) ? Mth.clamp(speed, 0.0D, MAX_CLOSING_SPEED) : 0.0D;
    }

    private static Vec3 validMovement(Vec3 movement) {
        if (!finite(movement) || movement.lengthSqr() > MAX_SAMPLE_DISTANCE * MAX_SAMPLE_DISTANCE) {
            return Vec3.ZERO;
        }
        return new Vec3(movement.x, 0.0D, movement.z);
    }

    private static Vec3 horizontalDirection(ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        if (!finite(look)) {
            return Vec3.ZERO;
        }
        return new Vec3(look.x, 0.0D, look.z).normalize();
    }

    private static boolean finite(Vec3 vector) {
        return Double.isFinite(vector.x) && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static void strike(ServerPlayer player, ItemStack stack, LivingEntity target,
                               State state, double bonus, boolean charging) {
        if (state.resolving || !Double.isFinite(bonus) || bonus < 0.0D) {
            return;
        }
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        float enchantment = EnchantmentHelper.getDamageBonus(stack, target.getMobType());
        double damage = (charging ? base * 0.75D : base) + enchantment + bonus;
        if (!Double.isFinite(damage) || damage <= 0.0D || damage > Float.MAX_VALUE) {
            return;
        }

        // Reserve before hurt(): damage callbacks may re-enter combat code.
        state.resolving = true;
        state.targetUntil.put(target.getUUID(), clock + TARGET_COOLDOWN);
        try {
            if (!target.hurt(player.damageSources().playerAttack(player), (float) damage)) {
                return;
            }
            player.setLastHurtMob(target);
            boolean lunge = !charging && tryLunge(player, stack, state);
            if (!stack.isEmpty() && player.getMainHandItem() == stack) {
                stack.hurtAndBreak(lunge ? 2 : 1, player,
                        owner -> owner.broadcastBreakEvent(InteractionHand.MAIN_HAND));
            }
            if (charging) {
                player.resetAttackStrengthTicker();
            }
            player.causeFoodExhaustion(charging ? 0.2F : 0.1F);
            EnchantmentHelper.doPostHurtEffects(target, player);
            EnchantmentHelper.doPostDamageEffects(player, target);
        } finally {
            state.resolving = false;
        }
    }

    private static boolean tryLunge(ServerPlayer player, ItemStack stack, State state) {
        if (clock < state.nextLunge || !canAct(player) || player.isPassenger()
                || !player.onGround() || player.getAbilities().flying
                || player.getMainHandItem() != stack || stack.isEmpty()) {
            return false;
        }
        int level = Mth.clamp(stack.getEnchantmentLevel(CombatEnchants.LUNGE.get()), 0, 3);
        if (level == 0) {
            return false;
        }
        FoodData food = player.getFoodData();
        boolean creative = player.getAbilities().instabuild;
        if (!creative && (food.getFoodLevel() <= 6 || !stack.isDamageableItem()
                || stack.getMaxDamage() - stack.getDamageValue() < 2)) {
            return false;
        }
        Vec3 direction = horizontalDirection(player);
        Vec3 velocity = player.getDeltaMovement();
        if (direction.lengthSqr() < EPSILON || !finite(velocity)) {
            return false;
        }
        // Cap the resulting forward component instead of stacking impulses indefinitely.
        double impulse = Math.min(0.35D + 0.15D * level, 1.15D - velocity.dot(direction));
        if (impulse <= EPSILON) {
            return false;
        }
        state.nextLunge = clock + LUNGE_COOLDOWN;
        if (!creative) {
            food.setFoodLevel(food.getFoodLevel() - 1);
            food.setSaturation(Math.min(food.getSaturationLevel(), (float) food.getFoodLevel()));
        }
        player.push(direction.x * impulse, 0.08D, direction.z * impulse);
        player.hurtMarked = true;
        return true;
    }
}
