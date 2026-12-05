package com.shadowstatic.mod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class TvGuardianEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> PULSE_TICKS =
            SynchedEntityData.defineId(TvGuardianEntity.class, EntityDataSerializers.INT);

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int screenPulseCooldown = 0;

    public TvGuardianEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 80;
        this.addTag("DimensionalSealed");
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 140.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 12.0)
                .add(Attributes.ARMOR, 8.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(PULSE_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.1, false));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.75));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 24.0f));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            if (!this.getTags().contains("DimensionalSealed")) {
                this.addTag("DimensionalSealed");
            }
            if (screenPulseCooldown != 0) screenPulseCooldown--;
            int pTicks = this.entityData.get(PULSE_TICKS);
            if (pTicks != 0) this.entityData.set(PULSE_TICKS, pTicks - 1);

            LivingEntity target = this.getTarget();
            if (target != null && target.isAlive() && screenPulseCooldown == 0 && this.closerThan(target, 12.0)) {
                screenPulseCooldown = 140;
                this.entityData.set(PULSE_TICKS, 25);
                this.playSound(SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1.4f);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
                target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 80, 0));
                ((ServerLevel) this.level()).sendParticles(ParticleTypes.WITCH, this.getX(), this.getY() + 2.3, this.getZ(), 24, 0.6, 0.4, 0.6, 0.08);
            }
        }
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_ctrl", 4, state -> {
            if (this.entityData.get(PULSE_TICKS) != 0) {
                return state.setAndContinue(RawAnimation.begin().thenPlay("animation.tv_guardian.shoot"));
            }
            if (state.isMoving()) {
                return state.setAndContinue(RawAnimation.begin().thenLoop("animation.tv_guardian.walk"));
            }
            return state.setAndContinue(RawAnimation.begin().thenLoop("animation.tv_guardian.idle"));
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
