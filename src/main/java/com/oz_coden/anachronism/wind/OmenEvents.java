package com.oz_coden.anachronism.wind;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.IEventBus;

public final class OmenEvents {
    private static final Map<Raider, PendingDeath> PENDING = new IdentityHashMap<>();
    private static boolean registered;

    private OmenEvents() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        IEventBus bus = MinecraftForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, OmenEvents::onDamage);
        bus.addListener(EventPriority.HIGHEST, true, OmenEvents::onDeath);
        bus.addListener(EventPriority.LOWEST, OmenEvents::onDrops);
        bus.addListener(OmenEvents::onServerTick);
        bus.addListener(OmenEvents::onServerStopped);
        registered = true;
    }

    private static boolean outsideRaid(ServerLevel level, Raider raider) {
        return raider.getCurrentRaid() == null
                && level.getRaidAt(raider.blockPosition()) == null;
    }

    private static boolean hasCaptainBanner(Raider raider) {
        ItemStack head = raider.getItemBySlot(EquipmentSlot.HEAD);
        return !head.isEmpty() && ItemStack.matches(head, Raid.getLeaderBannerInstance());
    }

    private static ServerPlayer responsible(DamageSource source) {
        var entity = source.getEntity();
        if (entity instanceof net.minecraft.world.entity.animal.Wolf wolf) {
            entity = wolf.isTame() ? wolf.getOwner() : null;
        }
        return entity instanceof ServerPlayer player ? player : null;
    }

    private static void onDamage(LivingDamageEvent event) {
        if (!(event.getEntity() instanceof Raider raider)
                || !(raider.level() instanceof ServerLevel level)
                || !raider.isAlive()) {
            return;
        }

        // A previous apparently fatal hit may have been survived or cancelled.
        PendingDeath previous = PENDING.remove(raider);
        if (previous != null && previous.death == null) {
            restoreLeader(raider);
        }

        float damage = event.getAmount();
        if (!(damage > 0.0F) || !(damage >= raider.getHealth())) {
            return;
        }
        DamageSource source = event.getSource();
        ServerPlayer killer = responsible(source);
        if (killer == null
                || killer.level() != level
                || !raider.isPatrolLeader()
                || !outsideRaid(level, raider)
                || !hasCaptainBanner(raider)) {
            return;
        }

        // Raider.die performs its omen handling before the normal death hooks.
        // Suppress only this captain's leader branch, not effect application in
        // general. In particular, vanilla cannot remove the killer's old omen.
        PENDING.put(raider, new PendingDeath(level, source, killer));
        raider.setPatrolLeader(false);
    }

    private static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Raider raider)
                || !(raider.level() instanceof ServerLevel level)) {
            return;
        }
        PendingDeath pending = PENDING.get(raider);
        if (pending == null) {
            return;
        }
        if (pending.death != null) {
            PENDING.remove(raider);
            return;
        }

        // Raider.die has already passed its vanilla omen branch.
        restoreLeader(raider);
        if (pending.level != level || pending.source != event.getSource()
                || responsible(event.getSource()) != pending.killer) {
            PENDING.remove(raider);
            return;
        }
        pending.death = event;
    }

    private static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Raider raider)
                || !(raider.level() instanceof ServerLevel level)) {
            return;
        }
        PendingDeath pending = PENDING.get(raider);
        if (pending == null || pending.handled
                || pending.death == null || pending.death.isCanceled()
                || pending.level != level
                || pending.source != event.getSource()
                || responsible(event.getSource()) != pending.killer) {
            return;
        }

        pending.handled = true;
        if (!outsideRaid(level, raider)
                || !level.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            return;
        }

        int amplifier = level.getRandom().nextInt(OminousBottleItem.MAX_AMPLIFIER + 1);
        ItemStack bottle = OminousBottleItem.createBottle(amplifier);
        ItemEntity drop = new ItemEntity(level, raider.getX(), raider.getY(),
                raider.getZ(), bottle);
        drop.setDefaultPickUpDelay();
        event.getDrops().add(drop);
    }

    private static void restoreLeader(Raider raider) {
        if (!raider.isRemoved() && !raider.isPatrolLeader()) {
            raider.setPatrolLeader(true);
        }
    }

    private static void clearPending() {
        for (Map.Entry<Raider, PendingDeath> entry : PENDING.entrySet()) {
            if (entry.getValue().death == null) {
                restoreLeader(entry.getKey());
            }
        }
        PENDING.clear();
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !PENDING.isEmpty()) {
            clearPending();
        }
    }

    private static void onServerStopped(ServerStoppedEvent event) {
        clearPending();
    }

    private static final class PendingDeath {
        private final ServerLevel level;
        private final DamageSource source;
        private final ServerPlayer killer;
        private LivingDeathEvent death;
        private boolean handled;

        private PendingDeath(ServerLevel level, DamageSource source, ServerPlayer killer) {
            this.level = level;
            this.source = source;
            this.killer = killer;
        }
    }
}
