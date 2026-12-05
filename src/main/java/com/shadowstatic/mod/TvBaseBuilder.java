package com.shadowstatic.mod;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

public class TvBaseBuilder {
    public static final int WIDTH = 175;
    public static final int HEIGHT = 60;
    public static final int DEPTH = 175;

    private static class BuildJob {
        ServerLevel level;
        int originX, originY, originZ;
        int currentY = 0, cursorX = 0, cursorZ = 0;
        boolean finished = false;
        boolean smokeEnabled = true;

        BuildJob(ServerLevel level, int ox, int oy, int oz) {
            this.level = level;
            this.originX = ox;
            this.originY = oy;
            this.originZ = oz;
        }
    }

    private static final List<BuildJob> JOBS = new CopyOnWriteArrayList<>();
    private static final Map<UUID, Long> ACTIVE_LECTERNS = new HashMap<>();

    public static void teleportToTvBase(ServerPlayer player) {
        ServerLevel voidLevel = player.serverLevel().getServer().getLevel(ShadowStaticMod.TV_VOID_DIM);
        if (voidLevel == null) {
            player.displayClientMessage(Component.literal("§c[ОШИБКА] Сектор tv_void недоступен."), true);
            return;
        }
        int ox = 10000, oy = 20, oz = 10000;
        BlockPos markerPos = new BlockPos(ox + WIDTH / 2, oy + HEIGHT - 2, oz + DEPTH / 2);
        boolean alreadyBuilt = voidLevel.getBlockState(markerPos).is(Blocks.BEACON);
        boolean alreadyQueued = JOBS.stream().anyMatch(j -> j.level == voidLevel && j.originX == ox && j.originZ == oz);
        if (!alreadyBuilt && !alreadyQueued) {
            JOBS.add(new BuildJob(voidLevel, ox, oy, oz));
        }
        prepareEntryPad(voidLevel, ox, oy, oz);
        player.teleportTo(voidLevel, ox + WIDTH / 2.0 + 0.5, oy + 1.0, oz + 12.5, 0.0f, 0.0f);
        player.displayClientMessage(Component.literal("§5[БАЗА ТВ-МЕНОВ] §fСектор 175x60x175 активен. Поднимайтесь по ступеням к Вратам."), false);
    }

    private static void prepareEntryPad(ServerLevel level, int ox, int oy, int oz) {
        for (int dx = -5; dx != 6; dx++) {
            for (int dz = -5; dz != 6; dz++) {
                level.setBlock(new BlockPos(ox + WIDTH / 2 + dx, oy, oz + 12 + dz), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                for (int dy = 1; dy != 6; dy++) {
                    level.setBlock(new BlockPos(ox + WIDTH / 2 + dx, oy + dy, oz + 12 + dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    public static void openLecternConsole(ServerPlayer sp, BlockPos pos) {
        ACTIVE_LECTERNS.put(sp.getUUID(), sp.serverLevel().getServer().getTickCount() + 600L);
        sp.displayClientMessage(Component.literal("§5§l[КАФЕДРА ВРАТ ТВ-МЕНОВ] §r§7Терминал активен 30 сек. Введите протокол в чат:"), false);
        sp.displayClientMessage(Component.literal("  §dBASE_SMOKE §7— переключить дымовую завесу цитадели"), false);
        sp.displayClientMessage(Component.literal("  §dSCREEN_PULSE §7— импульс Мега-экрана (сканер сущностей)"), false);
        sp.displayClientMessage(Component.literal("  §5§lTRANSFER_WORLD §r§7— перенести всю Базу 175x60x175 в реальный мир"), false);
    }


    public static boolean hasActiveLectern(ServerPlayer sp) {
        if (sp == null) return false;
        UUID uuid = sp.getUUID();
        Long until = ACTIVE_LECTERNS.get(uuid);
        if (until == null) return false;
        int nowTick = sp.serverLevel().getServer().getTickCount();
        if (nowTick > until) {
            ACTIVE_LECTERNS.remove(uuid);
            return false;
        }
        return true;
    }

    @SubscribeEvent
    public void onChatCommand(ServerChatEvent event) {
        ServerPlayer sp = event.getPlayer();
        Long until = ACTIVE_LECTERNS.get(sp.getUUID());
        int nowTick = sp.serverLevel().getServer().getTickCount();
        if (until == null || nowTick > until) {
            ACTIVE_LECTERNS.remove(sp.getUUID());
            return;
        }
        String msg = event.getRawText().trim().toUpperCase(Locale.ROOT);
        if (!msg.equals("BASE_SMOKE") && !msg.equals("SCREEN_PULSE") && !msg.equals("TRANSFER_WORLD")) return;
        event.setCanceled(true);
        ACTIVE_LECTERNS.remove(sp.getUUID());
        if (msg.equals("BASE_SMOKE")) {
            for (BuildJob job : JOBS) {
                if (isInside(sp, job)) {
                    job.smokeEnabled = !job.smokeEnabled;
                    sp.displayClientMessage(Component.literal("§d[ПРОТОКОЛ] §fДымовая завеса: " + (job.smokeEnabled ? "§aВКЛ" : "§cВЫКЛ")), false);
                }
            }
        } else if (msg.equals("SCREEN_PULSE")) {
            sp.playNotifySound(SoundEvents.WARDEN_SONIC_BOOM, SoundSource.BLOCKS, 1.0f, 1.2f);
            sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0, false, false));
            AABB box = sp.getBoundingBox().inflate(120.0);
            for (LivingEntity le : sp.level().getEntitiesOfClass(LivingEntity.class, box)) {
                if (le != sp) le.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300, 0, false, false));
            }
            sp.displayClientMessage(Component.literal("§d[МЕГА-ЭКРАН] §fИмпульс сканирования выполнен. Цели подсвечены."), false);
        } else if (msg.equals("TRANSFER_WORLD")) {
            ServerLevel overworld = sp.serverLevel().getServer().getLevel(Level.OVERWORLD);
            if (overworld == null) return;
            int targetX = ((int) Math.round(sp.getX() * 8.0)) - WIDTH / 2;
            int targetY = 70;
            int targetZ = ((int) Math.round(sp.getZ() * 8.0)) - DEPTH / 2;
            BlockPos marker = new BlockPos(targetX + WIDTH / 2, targetY + HEIGHT - 2, targetZ + DEPTH / 2);
            boolean exists = overworld.getBlockState(marker).is(Blocks.BEACON) || JOBS.stream().anyMatch(j -> j.level == overworld && j.originX == targetX && j.originZ == targetZ);
            if (!exists) {
                JOBS.add(new BuildJob(overworld, targetX, targetY, targetZ));
            }
            prepareEntryPad(overworld, targetX, targetY, targetZ);
            sp.teleportTo(overworld, targetX + WIDTH / 2.0 + 0.5, targetY + 1.0, targetZ + 12.5, 0.0f, 0.0f);
            sp.playNotifySound(SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0f, 0.8f);
            sp.displayClientMessage(Component.literal("§5§l[ПРОТОКОЛ TRANSFER_WORLD] §r§fЦитадель ТВ-менов материализуется в реальном мире!"), false);
        }
    }

    private static boolean isInside(ServerPlayer sp, BuildJob j) {
        return sp.getX() >= j.originX && sp.getX() < j.originX + WIDTH
                && sp.getZ() >= j.originZ && sp.getZ() < j.originZ + DEPTH
                && sp.getY() >= j.originY && sp.getY() < j.originY + HEIGHT;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        for (BuildJob job : JOBS) {
            if (!job.finished) {
                buildBatch(job, 4000);
                if (job.currentY >= HEIGHT) {
                    placeStairsGatesAndSecretChest(job);
                    job.finished = true;
                }
            } else if (job.smokeEnabled && job.level.getGameTime() % 5 == 0) {
                for (ServerPlayer sp : job.level.players()) {
                    if (isInside(sp, job)) {
                        for (int i = 0; i < 35; i++) {
                            double px = sp.getX() + (job.level.random.nextDouble() - 0.5) * 44.0;
                            double pz = sp.getZ() + (job.level.random.nextDouble() - 0.5) * 44.0;
                            job.level.sendParticles(ParticleTypes.LARGE_SMOKE, px, job.originY + 1.2, pz, 1, 0.2, 0.05, 0.2, 0.01);
                        }
                    }
                }
            }
        }
    }

    private void buildBatch(BuildJob job, int budget) {
        int placed = 0;
        int scanned = 0;
        while (job.currentY < HEIGHT && placed < budget && scanned < 25000) {
            scanned++;
            int yOff = job.currentY;
            int y = job.originY + yOff;
            boolean isFloor = (yOff == 0);
            boolean isRoof = (yOff == HEIGHT - 1);
            int x = job.cursorX;
            int z = job.cursorZ;
            boolean isWallX = (x == 0 || x == WIDTH - 1);
            boolean isWallZ = (z == 0 || z == DEPTH - 1);
            BlockPos pos = new BlockPos(job.originX + x, y, job.originZ + z);

            if (isFloor || isRoof || isWallX || isWallZ) {
                boolean inScreenX = (x >= 12 && x <= WIDTH - 13);
                boolean inScreenY = (yOff >= 6 && yOff <= HEIGHT - 6);
                if (z == DEPTH - 1 && inScreenX && inScreenY) {
                    job.level.setBlock(pos, ModBlocks.MEGA_SCREEN_BLOCK.get().defaultBlockState(), 2);
                } else if ((x + yOff + z) % 14 == 0) {
                    job.level.setBlock(pos, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
                } else if ((x % 20 == 0 || z % 20 == 0) && yOff % 10 == 0) {
                    job.level.setBlock(pos, Blocks.PURPLE_STAINED_GLASS.defaultBlockState(), 2);
                } else {
                    job.level.setBlock(pos, Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
                }
                placed++;
            } else {
                boolean isPillarX = (x == 35 || x == WIDTH - 36);
                boolean isPillarZ = (z % 28 == 0 && z > 0 && z < DEPTH - 25);
                if (isPillarX && isPillarZ) {
                    if (yOff % 6 == 3) {
                        job.level.setBlock(pos, ModBlocks.FLICKERING_TV.get().defaultBlockState(), 2);
                    } else {
                        job.level.setBlock(pos, Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), 2);
                    }
                    placed++;
                } else if (!job.level.getBlockState(pos).isAir()) {
                    job.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    placed++;
                }
            }

            job.cursorZ++;
            if (job.cursorZ >= DEPTH) {
                job.cursorZ = 0;
                job.cursorX++;
                if (job.cursorX >= WIDTH) {
                    job.cursorX = 0;
                    job.currentY++;
                }
            }
        }
    }

    private void placeStairsGatesAndSecretChest(BuildJob job) {
        int midX = job.originX + WIDTH / 2;
        int curZ = job.originZ + 30;
        int curY = job.originY + 1;
        for (int flight = 0; flight < 3; flight++) {
            for (int step = 0; step < 8; step++) {
                for (int dx = -6; dx <= 6; dx++) {
                    for (int fillY = job.originY + 1; fillY <= curY; fillY++) {
                        job.level.setBlock(new BlockPos(midX + dx, fillY, curZ), Blocks.POLISHED_DEEPSLATE.defaultBlockState(), 2);
                    }
                    if (dx == -6 || dx == 6) {
                        job.level.setBlock(new BlockPos(midX + dx, curY + 1, curZ), Blocks.PURPLE_STAINED_GLASS_PANE.defaultBlockState(), 2);
                    }
                }
                curY++;
                curZ++;
            }
            for (int pz = 0; pz < 10; pz++) {
                for (int dx = -8; dx <= 8; dx++) {
                    for (int fillY = job.originY + 1; fillY < curY; fillY++) {
                        job.level.setBlock(new BlockPos(midX + dx, fillY, curZ + pz), Blocks.BLACK_CONCRETE.defaultBlockState(), 2);
                    }
                }
            }
            for (int ay = 0; ay < 6; ay++) {
                job.level.setBlock(new BlockPos(midX - 5, curY + ay, curZ + 5), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
                job.level.setBlock(new BlockPos(midX + 5, curY + ay, curZ + 5), Blocks.CRYING_OBSIDIAN.defaultBlockState(), 2);
            }
            for (int ax = -5; ax <= 5; ax++) {
                job.level.setBlock(new BlockPos(midX + ax, curY + 6, curZ + 5), ModBlocks.FLICKERING_TV.get().defaultBlockState(), 2);
            }
            job.level.setBlock(new BlockPos(midX, curY, curZ + 3), ModBlocks.COMMAND_LECTERN.get().defaultBlockState(), 2);
            curZ += 10;
        }
        for (int pz = 0; pz < 18; pz++) {
            for (int dx = -12; dx <= 12; dx++) {
                for (int fillY = job.originY + 1; fillY < curY; fillY++) {
                    job.level.setBlock(new BlockPos(midX + dx, fillY, curZ + pz), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), 2);
                }
            }
        }
        BlockPos chestPos = new BlockPos(midX, curY, curZ + 12);
        job.level.setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 2);
        BlockEntity be = job.level.getBlockEntity(chestPos);
        if (be instanceof ChestBlockEntity chest) {
            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
            book.getOrCreateTag().putString("title", "ПРОТОКОЛ: СТАТИЧЕСКИЙ ПОРОГ");
            book.getOrCreateTag().putString("author", "Архив ТВ-Менов");
            ListTag pages = new ListTag();
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(
                    "ЗАПИСЬ #049\n\nЕсли ты поднялся к Главному Экрану — значит, Статика уже запомнила твоё лицо.\n\nМы запечатали Стражей в Пустоте не от страха, а чтобы выиграть время."))));
            pages.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(
                    "ПРОТОКОЛ TRANSFER_WORLD\n\nКафедры Врат способны вырвать всю цитадель из Тени в реальность.\n\nНо помни: вместе с Базой в мир может просочиться и сам Сигнал...\n\n[ПРОДОЛЖЕНИЕ ЗАВТРА]"))));
            book.getOrCreateTag().put("pages", pages);
            chest.setItem(13, book);
            chest.setItem(11, new ItemStack(ModItems.LORE_CHIP.get(), 4));
            chest.setItem(15, new ItemStack(ModItems.TV_ACCESS_KEY.get(), 1));
        }
        BlockPos markerPos = new BlockPos(job.originX + WIDTH / 2, job.originY + HEIGHT - 2, job.originZ + DEPTH / 2);
        job.level.setBlock(markerPos, Blocks.BEACON.defaultBlockState(), 2);
    }
}
