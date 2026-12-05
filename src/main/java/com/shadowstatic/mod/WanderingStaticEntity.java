package com.shadowstatic.mod;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;
import java.util.UUID;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;


public class WanderingStaticEntity extends Monster implements GeoEntity {
    private static final EntityDataAccessor<Integer> STAGE =
            SynchedEntityData.defineId(WanderingStaticEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Optional<UUID>> VICTIM_UUID =
            SynchedEntityData.defineId(WanderingStaticEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private int voidPresenceTicks = 0;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private int teleportAnimTicks = 0;

    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.wandering_static.idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("animation.wandering_static.walk");
    private static final RawAnimation ANIM_SLOW_WALK = RawAnimation.begin().thenLoop("animation.wandering_static.slow_walk");
    private static final RawAnimation ANIM_HEAD = RawAnimation.begin().thenLoop("animation.wandering_static.head_movement");
    private static final RawAnimation ANIM_LOOK = RawAnimation.begin().thenLoop("animation.wandering_static.look_at_player");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().thenPlay("animation.wandering_static.attack");
    private static final RawAnimation ANIM_TELEPORT = RawAnimation.begin().thenPlay("animation.wandering_static.teleport");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.wandering_static.death");


    public WanderingStaticEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 25;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 45.0)
                .add(Attributes.MOVEMENT_SPEED, 0.29)
                .add(Attributes.ATTACK_DAMAGE, 6.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(STAGE, 0);
        this.entityData.define(VICTIM_UUID, Optional.empty());
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, false));
        this.goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 32.0f));
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int getDeformStage() { return this.entityData.get(STAGE); }
    public void setDeformStage(int stage) { this.entityData.set(STAGE, Math.max(0, Math.min(3, stage))); }
    public Optional<UUID> getVictimUuid() { return this.entityData.get(VICTIM_UUID); }
    public void setVictimUuid(UUID uuid) { this.entityData.set(VICTIM_UUID, Optional.ofNullable(uuid)); }

    @Override
    public void tick() {
        super.tick();
        if (teleportAnimTicks > 0) teleportAnimTicks--;
        if (!this.level().isClientSide) {
            if (this.level() instanceof ServerLevel sl) {
                StaticAiBrain.onStaticTick(this, sl);
            }
            if (this.getTarget() instanceof Player tp) {
                boolean provoked = this.getLastHurtByMob() == tp;
                if (StaticAiBrain.isTruceActive(tp.getUUID()) || (!provoked && !StaticAiBrain.isAct2Unlocked(tp.getUUID()))) {
                    this.setTarget(null);
                    this.getNavigation().stop();
                }
            }
            voidPresenceTicks++;
            int newStage = voidPresenceTicks > 5400 ? 3 : (voidPresenceTicks > 3000 ? 2 : (voidPresenceTicks > 1200 ? 1 : 0));
            if (newStage != getDeformStage()) {
                setDeformStage(newStage);
                this.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.28 + newStage * 0.045);
                this.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(5.0 + newStage * 3.0);
            }

            Player nearest = this.level().getNearestPlayer(this, 40.0);
            if (nearest != null) {
                if (getVictimUuid().isEmpty()) {
                    setVictimUuid(nearest.getUUID());
                }
                Vec3 look = nearest.getViewVector(1.0f).normalize();
                Vec3 toMe = this.position().subtract(nearest.position()).normalize();
                boolean playerLooking = look.dot(toMe) > 0.92;

                if (getDeformStage() == 0 && playerLooking) {
                    this.setTarget(null);
                    this.getNavigation().stop();
                } else if (getDeformStage() >= 1 && playerLooking && this.tickCount % 35 == 0 && this.distanceTo(nearest) > 5.0) {
                    double side = this.random.nextBoolean() ? 3.5 : -3.5;
                    Vec3 perp = new Vec3(-look.z, 0, look.x).scale(side);
                    double nx = this.getX() + perp.x;
                    double nz = this.getZ() + perp.z;
                    if (this.level().noCollision(this.getBoundingBox().move(perp.x, 0, perp.z))) {
                        this.teleportTo(nx, this.getY(), nz);
                        if (!this.level().isClientSide()) this.level().broadcastEntityEvent(this, (byte) 46);
                        ((ServerLevel) this.level()).sendParticles(ParticleTypes.PORTAL, nx, this.getY() + 1.0, nz, 12, 0.3, 0.8, 0.3, 0.05);
                        this.playSound(SoundEvents.ENDERMAN_TELEPORT, 0.7f, 0.4f);
                    }
                }
            }
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("VoidTicks", voidPresenceTicks);
        tag.putInt("Stage", getDeformStage());
        getVictimUuid().ifPresent(u -> tag.putUUID("VictimUUID", u));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        voidPresenceTicks = tag.getInt("VoidTicks");
        setDeformStage(tag.getInt("Stage"));
        setVictimUuid(tag.hasUUID("VictimUUID") ? tag.getUUID("VictimUUID") : null);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 46) {
            this.teleportAnimTicks = 12;
        }
        super.handleEntityEvent(id);
    }

    public int getScreenFrame() {
        int stage = getDeformStage();
        int t = this.tickCount + Math.abs(this.getId() * 7);
        boolean closeToPlayer = this.level().getNearestPlayer(this, 8.0) != null;
        if ((stage >= 2 || closeToPlayer) && (t % 23 == 0 || t % 29 == 0)) {
            return 6;
        }
        int cycle = (t / 3) % 7;
        return cycle == 6 ? 7 : cycle;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main_controller", 3, state -> {
            if (this.isDeadOrDying()) return state.setAndContinue(ANIM_DEATH);
            if (this.teleportAnimTicks > 0) return state.setAndContinue(ANIM_TELEPORT);
            if (this.swinging) return state.setAndContinue(ANIM_ATTACK);
            if (state.isMoving()) return state.setAndContinue(this.isAggressive() ? ANIM_WALK : ANIM_SLOW_WALK);
            return state.setAndContinue(ANIM_IDLE);
        }));

        controllers.add(new AnimationController<>(this, "head_controller", 4, state -> {
            if (this.isDeadOrDying()) return PlayState.STOP;
            if (this.getTarget() != null) return state.setAndContinue(ANIM_LOOK);
            return state.setAndContinue(ANIM_HEAD);
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.geoCache;
    }
}
