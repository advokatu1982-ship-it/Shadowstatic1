package com.shadowstatic.mod;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.util.List;

public class VoidSpawnerHandler {
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        if (!(event.player instanceof ServerPlayer sp)) return;
        if (!sp.level().dimension().equals(ShadowStaticMod.TV_VOID_DIM)) return;

        ServerLevel level = sp.serverLevel();
        if (sp.tickCount % 300 != 0) return;

        AABB area = sp.getBoundingBox().inflate(48.0);
        List<WanderingStaticEntity> statics = level.getEntitiesOfClass(WanderingStaticEntity.class, area);
        if (statics.isEmpty()) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = 16.0 + level.random.nextDouble() * 10.0;
            WanderingStaticEntity mob = ModEntities.WANDERING_STATIC.get().create(level);
            if (mob != null) {
                mob.moveTo(sp.getX() + Math.cos(angle) * dist, 6.0, sp.getZ() + Math.sin(angle) * dist, level.random.nextFloat() * 360.0f, 0);
                mob.setVictimUuid(sp.getUUID());
                level.addFreshEntity(mob);
            }
        }

        List<TvGuardianEntity> guardians = level.getEntitiesOfClass(TvGuardianEntity.class, area);
        if (guardians.isEmpty() && level.random.nextFloat() < 0.45f) {
            double angle = level.random.nextDouble() * Math.PI * 2;
            double dist = 22.0 + level.random.nextDouble() * 12.0;
            TvGuardianEntity guard = ModEntities.TV_GUARDIAN.get().create(level);
            if (guard != null) {
                guard.moveTo(sp.getX() + Math.cos(angle) * dist, 6.0, sp.getZ() + Math.sin(angle) * dist, level.random.nextFloat() * 360.0f, 0);
                level.addFreshEntity(guard);
            }
        }
    }
}
