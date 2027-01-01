package com.oz_coden.anachronism.combat;

import com.oz_coden.anachronism.ModAudio;

import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.CriticalHitEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

public final class MaceEvents {
    private static final double SHOCK_RADIUS = 3.5D;
    private static final Map<ServerPlayer, PendingHit> PENDING = new IdentityHashMap<>();
    private static boolean registered;

    private MaceEvents() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, true, MaceEvents::onAttackEntity);
        bus.addListener(EventPriority.LOWEST, MaceEvents::onCriticalHit);
        bus.addListener(EventPriority.HIGHEST, true, MaceEvents::onLivingAttack);
        bus.addListener(EventPriority.LOWEST, true, MaceEvents::onLivingHurt);
        bus.addListener(EventPriority.LOWEST, true, MaceEvents::onLivingDamage);
        bus.addListener(MaceEvents::onServerTick);
        bus.addListener(MaceEvents::onServerStopped);
        registered = true;
    }

    private static void onAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !player.serverLevel().getServer().isSameThread()) {
            return;
        }
        PENDING.remove(player);
        if (event.isCanceled() || !player.isAlive() || player.isSpectator()
                || !(event.getTarget() instanceof LivingEntity target)
                || target == player || !target.isAlive()
                || target.level() != player.level()) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!stack.is(CombatKit.MACE.get())) {
            return;
        }
        PENDING.put(player, new PendingHit(event, target, stack, player.serverLevel()));
    }

    private static int density(ItemStack stack) {
        return stack.getEnchantmentLevel(Enchantments.SMITE) > 0
                || stack.getEnchantmentLevel(Enchantments.BANE_OF_ARTHROPODS) > 0
                ? 0 : Mth.clamp(stack.getEnchantmentLevel(CombatEnchants.DENSITY.get()), 0, 5);
    }

    private static double smashDistance(ServerPlayer player) {
        double distance = player.fallDistance;
        return Double.isFinite(distance) && distance > 1.5D && !player.onGround()
                && !player.isFallFlying() && !player.getAbilities().flying
                && !player.isPassenger() ? distance : 0.0D;
    }

    private static void onCriticalHit(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || !player.serverLevel().getServer().isSameThread()
                || event.getResult() == Event.Result.DENY
                || (!event.isVanillaCritical() && event.getResult() != Event.Result.ALLOW)) {
            return;
        }
        PendingHit hit = PENDING.get(player);
        if (hit == null || hit.target != event.getTarget() || hit.attack != null
                || hit.critical != null || !hit.isCurrent(player) || !positive(hit.baseDamage)) {
            return;
        }
        double distance = smashDistance(player);
        float modifier = event.getDamageModifier();
        if (distance == 0.0D || !positive(modifier)) {
            return;
        }
        // Player.attack multiplies only the charged attribute damage, not enchantment damage.
        double bonus = MaceMath.bonus(distance, density(hit.stack));
        float adjusted = (float) (modifier + bonus / hit.baseDamage);
        if (!positive(adjusted) || adjusted <= modifier
                || !positive(hit.baseDamage * adjusted)) {
            return;
        }
        hit.critical = event;
        hit.distance = distance;
        event.setDamageModifier(adjusted);
    }

    private static void onLivingAttack(LivingAttackEvent event) {
        DamageSource source = event.getSource();
        ServerPlayer player = directAttacker(source);
        if (player == null) {
            return;
        }
        PendingHit hit = PENDING.get(player);
        if (hit == null || hit.target != event.getEntity() || hit.attack != null) {
            return;
        }
        if (!hit.isCurrent(player) || event.isCanceled() || !positive(event.getAmount())) {
            PENDING.remove(player);
            return;
        }
        // Bind this attack to one particular damage-source instance.
        hit.attack = event;
        hit.source = source;
    }

    private static void onLivingHurt(LivingHurtEvent event) {
        DamageSource source = event.getSource();
        ServerPlayer player = directAttacker(source);
        if (player == null) {
            return;
        }
        PendingHit hit = PENDING.get(player);
        if (hit == null || hit.target != event.getEntity() || hit.source != source
                || hit.attack == null || hit.hurt != null) {
            return;
        }
        float amount = event.getAmount();
        if (!hit.isCurrent(player) || hit.attack.isCanceled()
                || event.isCanceled() || !positive(amount)) {
            PENDING.remove(player);
            return;
        }
        // Mark consumed before doing anything that could invoke another event.
        hit.hurt = event;

        ItemStack stack = hit.stack;
        boolean vanillaDamageEnchant = stack.getEnchantmentLevel(Enchantments.SMITE) > 0
                || stack.getEnchantmentLevel(Enchantments.BANE_OF_ARTHROPODS) > 0;
        int density = density(stack);
        int breach = vanillaDamageEnchant || density > 0 ? 0 : Mth.clamp(
                stack.getEnchantmentLevel(CombatEnchants.BREACH.get()), 0, 4);

        // Never add a second bonus after modifying the critical multiplier.
        // Non-critical attacks retain the existing late path without forcing a critical.
        boolean early = hit.critical != null;
        double distance = early ? hit.distance : smashDistance(player);
        if (early && hit.critical.getResult() == Event.Result.DENY) {
            distance = 0.0D;
        }
        double bonus = early ? 0.0D : MaceMath.bonus(distance, density);
        if (!Double.isFinite(bonus) || bonus < 0.0D) {
            PENDING.remove(player);
            return;
        }
        double total = (double) amount + bonus;
        if (!Double.isFinite(total) || total > Float.MAX_VALUE) {
            PENDING.remove(player);
            return;
        }

        float adjusted = (float) total;
        if (breach > 0 && !source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            adjusted = compensateArmor(hit, adjusted, breach);
        }
        if (!positive(adjusted)) {
            PENDING.remove(player);
            return;
        }
        hit.smash = distance > 1.5D && (early || bonus > 0.0D);
        hit.distance = distance;
        hit.wind = hit.smash ? Mth.clamp(
                stack.getEnchantmentLevel(CombatEnchants.WIND_BURST.get()), 0, 3) : 0;
        hit.absorption = hit.target.getAbsorptionAmount();
        hit.impact = hit.target.position();
        event.setAmount(adjusted);
    }

    /*
     * Preserve the original durability input for players. Apply their armor
     * output ratio later, only to damage surviving the remaining reductions.
     * Keep the existing inverse calculation for non-player targets.
     */
    private static float compensateArmor(PendingHit hit, float amount, int level) {
        LivingEntity target = hit.target;
        float armor = target.getArmorValue();
        AttributeInstance toughnessAttribute = target.getAttribute(Attributes.ARMOR_TOUGHNESS);
        float toughness = toughnessAttribute == null ? 0.0F : (float) toughnessAttribute.getValue();
        if (!Float.isFinite(armor) || !Float.isFinite(toughness)
                || armor <= 0.0F || toughness < 0.0F) {
            return amount;
        }
        float normal = CombatRules.getDamageAfterAbsorb(amount, armor, toughness);
        if (!Float.isFinite(normal) || normal < 0.0F || normal >= amount) {
            return amount;
        }
        double desired = normal + ((double) amount - normal) * (0.15D * level);
        if (target instanceof Player) {
            if (normal > 0.0F) {
                hit.armorInput = amount;
                hit.armorOutput = normal;
                hit.breachRatio = desired / normal;
            }
            return amount;
        }
        // Vanilla armor blocks at most 80%, so five times the requested
        // output is an upper bound for the inverse calculation.
        double low = amount;
        double high = Math.min((double) Float.MAX_VALUE, desired * 5.0D);
        if (high <= low || CombatRules.getDamageAfterAbsorb(
                (float) high, armor, toughness) < desired - Math.ulp((float) desired)) {
            return amount;
        }
        for (int i = 0; i < 28; i++) {
            double middle = low + (high - low) * 0.5D;
            float result = CombatRules.getDamageAfterAbsorb((float) middle, armor, toughness);
            if (!Float.isFinite(result)) {
                return amount;
            }
            if (result < desired) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return Math.max(amount, (float) high);
    }

    private static void onLivingDamage(LivingDamageEvent event) {
        DamageSource source = event.getSource();
        ServerPlayer player = directAttacker(source);
        if (player == null) {
            return;
        }
        PendingHit hit = PENDING.get(player);
        if (hit == null || hit.source != source || hit.target != event.getEntity()
                || hit.hurt == null || hit.damage != null) {
            return;
        }
        if (!hit.isCurrent(player) || hit.attack == null || hit.attack.isCanceled()
                || hit.hurt.isCanceled() || !positive(hit.hurt.getAmount())
                || event.isCanceled() || !(positive(event.getAmount())
                || (event.getAmount() == 0 && hit.target.getAbsorptionAmount() < hit.absorption))) {
            PENDING.remove(player);
            return;
        }
        // Do not launch here: another subscriber can still cancel this event.
        hit.damage = event;
        float remaining = event.getAmount();
        if (hit.breachRatio > 1.0D && positive(remaining)
                && hit.hurt.getAmount() == hit.armorInput) {
            // Do not amplify unrelated excess damage or restore absorbed damage.
            double extra = Math.min(remaining, hit.armorOutput) * (hit.breachRatio - 1.0D);
            float adjusted = (float) (remaining + extra);
            if (positive(adjusted) && adjusted > remaining) {
                event.setAmount(adjusted);
            }
        }
    }

    /*
     * Player.attack calls Item.hurtEnemy after the target's hurt call succeeds.
     * Recheck the actual event objects, including cancellations made by later
     * listeners at the same priority, before committing any secondary effects.
     */
    static boolean finishHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!(attacker instanceof ServerPlayer player)
                || !player.serverLevel().getServer().isSameThread()) {
            return false;
        }
        PendingHit hit = PENDING.get(player);
        if (hit == null || hit.stack != stack || hit.target != target) {
            return false;
        }
        PENDING.remove(player);
        if (!hit.isCurrent(player) || hit.attack == null || hit.hurt == null
                || hit.damage == null || hit.attack.isCanceled() || hit.hurt.isCanceled()
                || hit.damage.isCanceled() || !positive(hit.attack.getAmount())
                || !positive(hit.hurt.getAmount()) || !(positive(hit.damage.getAmount())
                || (hit.damage.getAmount() == 0 && target.getAbsorptionAmount() < hit.absorption))
                || directAttacker(hit.source) != player) {
            return false;
        }
        if (hit.smash) {
            ModAudio.play(target, !target.onGround() ? "item.mace.smash_air"
                    : hit.distance > 5 ? "item.mace.smash_ground_heavy" : "item.mace.smash_ground");
            player.resetFallDistance();
            if (hit.wind > 0) {
                launch(player, hit.wind);
            }
            knockBackNearby(player, hit);
        }
        return true;
    }

    private static void launch(ServerPlayer player, int level) {
        double upward = switch (level) {
            case 1 -> 1.15D;
            case 2 -> 1.65D;
            case 3 -> 2.10D;
            default -> 0.0D;
        };
        if (upward <= 0.0D) {
            return;
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, Math.max(motion.y, upward), motion.z);
        player.hasImpulse = true;
        player.hurtMarked = true;
    }

    private static void knockBackNearby(ServerPlayer player, PendingHit hit) {
        Vec3 center = hit.impact;
        if (center == null || !Double.isFinite(center.x) || !Double.isFinite(center.y)
                || !Double.isFinite(center.z)) {
            return;
        }
        double scale = hit.distance > 5.0D ? 1.4D : 0.7D;
        net.minecraft.world.phys.AABB bounds = new net.minecraft.world.phys.AABB(
                center.x - SHOCK_RADIUS, center.y - SHOCK_RADIUS, center.z - SHOCK_RADIUS,
                center.x + SHOCK_RADIUS, center.y + SHOCK_RADIUS, center.z + SHOCK_RADIUS);
        for (LivingEntity other : hit.level.getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (other == player || other == hit.target || !other.isAlive()
                    || other.isSpectator() || other.isInvulnerable() || !other.isPushable()
                    || player.isAlliedTo(other) || other.isAlliedTo(player)
                    || player.isPassengerOfSameVehicle(other)) {
                continue;
            }
            if (other instanceof Player victim
                    && (victim.getAbilities().invulnerable || !player.canHarmPlayer(victim))) {
                continue;
            }
            if (other instanceof OwnableEntity owned
                    && player.getUUID().equals(owned.getOwnerUUID())) {
                continue;
            }
            double distance = other.position().distanceTo(center);
            if (!Double.isFinite(distance) || distance >= SHOCK_RADIUS) {
                continue;
            }
            double dx = center.x - other.getX();
            double dz = center.z - other.getZ();
            if (dx * dx + dz * dz < 1.0E-8D) {
                dx = player.getX() - other.getX();
                dz = player.getZ() - other.getZ();
                if (dx * dx + dz * dz < 1.0E-8D) {
                    continue;
                }
            }
            // LivingEntity.knockback applies knockback resistance and Forge's
            // cancellable knockback hook; do not apply resistance twice.
            Vec3 before = other.getDeltaMovement();
            other.knockback((SHOCK_RADIUS - distance) * scale, dx, dz);
            if (!other.getDeltaMovement().equals(before)) {
                other.hurtMarked = true;
            }
        }
    }

    private static ServerPlayer directAttacker(DamageSource source) {
        if (source == null || !source.is(DamageTypes.PLAYER_ATTACK)
                || source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || !(source.getEntity() instanceof ServerPlayer player)
                || source.getDirectEntity() != player
                || !player.serverLevel().getServer().isSameThread()) {
            return null;
        }
        return player;
    }

    private static boolean positive(float amount) {
        return Float.isFinite(amount) && amount > 0.0F;
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            PENDING.clear();
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        PENDING.clear();
    }

    private static final class PendingHit {
        final AttackEntityEvent intent;
        final LivingEntity target;
        final ItemStack stack;
        final ServerLevel level;
        final long gameTime;
        final float baseDamage;
        CriticalHitEvent critical;
        LivingAttackEvent attack;
        LivingHurtEvent hurt;
        float armorInput;
        float armorOutput;
        double breachRatio;
        float absorption;
        LivingDamageEvent damage;
        DamageSource source;
        Vec3 impact;
        double distance;
        int wind;
        boolean smash;

        PendingHit(AttackEntityEvent intent, LivingEntity target, ItemStack stack, ServerLevel level) {
            this.intent = intent;
            this.target = target;
            this.stack = stack;
            this.level = level;
            this.gameTime = level.getGameTime();
            // Capture charge before Player.attack resets its attack strength ticker.
            Player player = intent.getEntity();
            float charge = player.getAttackStrengthScale(0.5F);
            this.baseDamage = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE)
                    * (0.2F + charge * charge * 0.8F);
        }

        boolean isCurrent(ServerPlayer player) {
            return !intent.isCanceled() && intent.getEntity() == player
                    && intent.getTarget() == target && player.isAlive() && !player.isSpectator()
                    && player.level() == level && target.level() == level
                    && level.getGameTime() == gameTime && player.getMainHandItem() == stack
                    && !stack.isEmpty() && stack.is(CombatKit.MACE.get());
        }
    }
}
