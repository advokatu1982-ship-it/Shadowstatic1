package com.shadowstatic.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.util.*;

public class VoidTeleporterHandler {
    private static class PendingTeleport {
        final UUID ownerId;
        final ServerLevel sourceLevel;
        final Vec3 center;
        final double radius;
        final boolean toVoid;
        int ticksLeft = 120;

        PendingTeleport(UUID ownerId, ServerLevel sourceLevel, Vec3 center, double radius, boolean toVoid) {
            this.ownerId = ownerId;
            this.sourceLevel = sourceLevel;
            this.center = center;
            this.radius = radius;
            this.toVoid = toVoid;
        }
    }

    private static final List<PendingTeleport> ACTIVE = new ArrayList<>();
    private static final String[] GLITCH_SYMBOLS = {
            "§5[▓▒░ ДЫМОВАЯ ФАЗА ░▒▓]",
            "§d[◈ СДВИГ ЧАСТОТЫ 104.5 ◈]",
            "§8[█▓▒ ПОГРУЖЕНИЕ В ТЕНЬ ▒▓█]",
            "§5[⚡ СИНХРОНИЗАЦИЯ КООРДИНАТ ⚡]"
    };

    public static void startTeleportSequence(ServerPlayer player, double radius, boolean toVoid) {
        ACTIVE.removeIf(p -> p.ownerId.equals(player.getUUID()));
        ACTIVE.add(new PendingTeleport(player.getUUID(), player.serverLevel(), player.position(), radius, toVoid));
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Iterator<PendingTeleport> it = ACTIVE.iterator();
        while (it.hasNext()) {
            PendingTeleport tp = it.next();
            tp.ticksLeft--;

            int count = (int) (tp.radius * 35);
            for (int i = 0; i < count; i++) {
                double angle = tp.sourceLevel.random.nextDouble() * Math.PI * 2;
                double dist = Math.sqrt(tp.sourceLevel.random.nextDouble()) * tp.radius;
                double px = tp.center.x + Math.cos(angle) * dist;
                double pz = tp.center.z + Math.sin(angle) * dist;
                double py = tp.center.y + tp.sourceLevel.random.nextDouble() * 3.0;
                tp.sourceLevel.sendParticles(ParticleTypes.LARGE_SMOKE, px, py, pz, 1, 0.05, 0.04, 0.05, 0.01);
                if (i % 4 == 0) {
                    tp.sourceLevel.sendParticles(ParticleTypes.SQUID_INK, px, py, pz, 1, 0.08, 0.05, 0.08, 0.02);
                }
            }

            AABB box = new AABB(tp.center.x - tp.radius, tp.center.y - 2, tp.center.z - tp.radius,
                    tp.center.x + tp.radius, tp.center.y + 4, tp.center.z + tp.radius);
            List<Entity> inside = tp.sourceLevel.getEntities((Entity) null, box,
                    e -> e.position().distanceToSqr(tp.center) <= tp.radius * tp.radius);

            for (Entity e : inside) {
                if (e instanceof ServerPlayer sp) {
                    sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 30, 0, false, false));
                    if (tp.ticksLeft % 10 == 0) {
                        String sym = GLITCH_SYMBOLS[(tp.ticksLeft / 10) % GLITCH_SYMBOLS.length];
                        sp.displayClientMessage(Component.literal(sym + " §f" + (tp.ticksLeft / 20 + 1) + "с"), true);
                    }
                }
            }

            if (tp.ticksLeft <= 0) {
                executeMassTransfer(tp, inside);
                it.remove();
            }
        }
    }

    private void executeMassTransfer(PendingTeleport tp, List<Entity> entities) {
        ServerLevel targetLevel = tp.sourceLevel.getServer().getLevel(
                tp.toVoid ? ShadowStaticMod.TV_VOID_DIM : Level.OVERWORLD);
        if (targetLevel == null) return;

        for (Entity entity : entities) {
            if (!entity.isAlive()) continue;
            if (!tp.toVoid && entity.getTags().contains("DimensionalSealed")) {
                tp.sourceLevel.sendParticles(ParticleTypes.FLASH, entity.getX(), entity.getY() + 1.5, entity.getZ(), 2, 0.2, 0.2, 0.2, 0);
                tp.sourceLevel.playSound(null, entity.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.2f, 0.4f);
                continue;
            }

            double relX = entity.getX() - tp.center.x;
            double relZ = entity.getZ() - tp.center.z;

            double destX = tp.toVoid ? (tp.center.x / 8.0) + relX : (tp.center.x * 8.0) + relX;
            double destZ = tp.toVoid ? (tp.center.z / 8.0) + relZ : (tp.center.z * 8.0) + relZ;
            double destY;

            BlockPos probe = new BlockPos((int) Math.floor(destX), 6, (int) Math.floor(destZ));
            targetLevel.getChunkAt(probe);

            if (tp.toVoid) {
                destY = 6.0;
            } else {
                int topY = targetLevel.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, probe.getX(), probe.getZ());
                destY = Math.max(topY + 1, 64);
            }

            if (entity instanceof ServerPlayer sp) {
                sp.teleportTo(targetLevel, destX, destY, destZ, sp.getYRot(), sp.getXRot());
                sp.playNotifySound(SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 0.6f);
            } else {
                Entity moved = entity.changeDimension(targetLevel);
                if (moved != null) {
                    moved.teleportTo(destX, destY, destZ);
                }
            }
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;
        if (!event.player.level().dimension().equals(ShadowStaticMod.TV_VOID_DIM)) return;

        if (event.player.tickCount % 4 == 0 && event.player.getDeltaMovement().horizontalDistanceSqr() > 0.002) {
            ServerLevel sl = (ServerLevel) event.player.level();
            int count = event.player.isSprinting() ? 5 : 2;
            sl.sendParticles(ParticleTypes.PORTAL, event.player.getX(), event.player.getY() + 0.05, event.player.getZ(),
                    count, 0.15, 0.01, 0.15, 0.01);
        }
    }
}
