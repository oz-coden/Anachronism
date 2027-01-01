package com.oz_coden.anachronism.golem;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingUseTotemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = "anachronism", bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CopperGolem extends AbstractGolem {
    private static final int FINAL_STAGE = 3;
    private static final int WEATHERING_INTERVAL = 24000;
    private static final int SORT_PRIORITY = 2;

    private static final String STAGE_TAG = "CopperStage";
    private static final String WAXED_TAG = "CopperWaxed";

    private static final EntityDataAccessor<Integer> DATA_STAGE =
            SynchedEntityData.defineId(CopperGolem.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_WAXED =
            SynchedEntityData.defineId(CopperGolem.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_ENABLED =
            SynchedEntityData.defineId(CopperGolem.class, EntityDataSerializers.BOOLEAN);

    private SortGoal sortGoal;

    public CopperGolem(EntityType<? extends CopperGolem> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        setCanPickUpLoot(false);
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.4D);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_STAGE, 0);
        entityData.define(DATA_WAXED, false);
        entityData.define(DATA_ENABLED, true);
    }

    @Override
    public boolean canChangeDimensions() {
        return GolemKit.enabled() && super.canChangeDimensions();
    }

    public int stage() {
        return entityData.get(DATA_STAGE);
    }

    public boolean waxed() {
        return entityData.get(DATA_WAXED);
    }

    private void setStage(int value) {
        entityData.set(DATA_STAGE, Mth.clamp(value, 0, FINAL_STAGE));
    }

    private void setWaxed(boolean value) {
        entityData.set(DATA_WAXED, value);
    }

    private boolean inactive() {
        return stage() == FINAL_STAGE || !entityData.get(DATA_ENABLED);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // Mob already serializes the complete main-hand stack in HandItems.
        super.addAdditionalSaveData(tag);
        tag.putInt(STAGE_TAG, stage());
        tag.putBoolean(WAXED_TAG, waxed());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setStage(tag.getInt(STAGE_TAG));
        setWaxed(tag.getBoolean(WAXED_TAG));

        // Loaded equipment settings must not turn cargo into ordinary loot.
        setPersistenceRequired();
        setCanPickUpLoot(false);
        setDropChance(EquipmentSlot.MAINHAND, 0.0F);
    }

    @Override
    public void tick() {
        if (!level().isClientSide) {
            boolean enabled = GolemKit.enabled();
            entityData.set(DATA_ENABLED, enabled);

            if (isAlive() && enabled && !waxed() && stage() < FINAL_STAGE
                    && random.nextInt(WEATHERING_INTERVAL) == 0) {
                setStage(stage() + 1);
            }

            boolean active = isAlive() && !inactive() && !isNoAi();
            updateSorting(active);
            if (isAlive() && inactive()) {
                stopMovement();
            }
        }

        super.tick();

        if (!level().isClientSide && isAlive() && inactive()) {
            stopMovement();
        }
    }

    private void updateSorting(boolean active) {
        if (active) {
            if (sortGoal == null) {
                sortGoal = new SortGoal(this);
                goalSelector.addGoal(SORT_PRIORITY, sortGoal);
            }
        } else if (sortGoal != null) {
            goalSelector.removeGoal(sortGoal);
            sortGoal = null;
            getNavigation().stop();
        }
    }

    private void stopMovement() {
        getNavigation().stop();
        setJumping(false);
        setSpeed(0.0F);
        setXxa(0.0F);
        setYya(0.0F);
        setZza(0.0F);
        Vec3 motion = getDeltaMovement();
        // Keep downward motion so a statue cannot float above removed blocks.
        setDeltaMovement(0.0D, Math.min(0.0D, motion.y), 0.0D);
    }

    @Override
    protected boolean isImmobile() {
        return super.isImmobile() || inactive();
    }

    @Override
    public boolean isPushable() {
        return !inactive() && super.isPushable();
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        boolean enabled = level().isClientSide
                ? entityData.get(DATA_ENABLED) : GolemKit.enabled();
        if (!enabled || !isAlive()) {
            return InteractionResult.PASS;
        }

        ItemStack tool = player.getItemInHand(hand);
        if (tool.is(Items.HONEYCOMB) && !waxed()) {
            if (!level().isClientSide) {
                setWaxed(true);
                if (!player.getAbilities().instabuild) {
                    tool.shrink(1);
                }
                playSound(SoundEvents.HONEYCOMB_WAX_ON, 1.0F, 1.0F);
                level().levelEvent(null, 3003, blockPosition(), 0);
                gameEvent(GameEvent.ENTITY_INTERACT, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        if (tool.getItem() instanceof AxeItem && (waxed() || stage() > 0)) {
            if (!level().isClientSide) {
                if (waxed()) {
                    setWaxed(false);
                    playSound(SoundEvents.AXE_WAX_OFF, 1.0F, 1.0F);
                    level().levelEvent(null, 3004, blockPosition(), 0);
                } else {
                    setStage(stage() - 1);
                    playSound(SoundEvents.AXE_SCRAPE, 1.0F, 1.0F);
                    level().levelEvent(null, 3005, blockPosition(), 0);
                }
                if (!player.getAbilities().instabuild) {
                    tool.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(hand));
                }
                gameEvent(GameEvent.ENTITY_INTERACT, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }

        return super.mobInteract(player, hand);
    }

    @Override
    public void thunderHit(ServerLevel level, LightningBolt lightning) {
        // Copper conducts the strike without receiving ordinary lightning damage.
        if (isAlive() && GolemKit.enabled() && !waxed() && stage() > 0) {
            setStage(0);
            level.levelEvent(null, 3005, blockPosition(), 0);
        }
    }

    @Override
    protected void dropAllDeathLoot(DamageSource source) {
        // Detach first: vanilla equipment loot must never roll, damage or
        // independently drop the transported stack, even with Looting.
        ItemStack cargo = getMainHandItem();
        if (!cargo.isEmpty()) {
            setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        }
        super.dropAllDeathLoot(source);
        if (!level().isClientSide && !cargo.isEmpty()) {
            spawnAtLocation(cargo);
        }
    }

    @SubscribeEvent
    public static void preventCargoTotemUse(LivingUseTotemEvent event) {
        // A transported totem is inventory, not survival equipment.
        if (event.getEntity() instanceof CopperGolem
                && event.getHandHolding() == InteractionHand.MAIN_HAND) {
            event.setCanceled(true);
        }
    }
}
