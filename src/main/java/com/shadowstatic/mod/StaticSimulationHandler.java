package com.shadowstatic.mod;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.WanderingTrader;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StaticSimulationHandler {

    private static final int TOTAL_SIM_TICKS = 9 * 60 * 20;
    private static final int REQUIRED_ABDUCTIONS = 5;
    private static final int WANDERER_RESPAWN_COOLDOWN = 25 * 20;

    private static class SimulationSession {
        final ResourceKey<Level> returnDim;
        final double returnX;
        final double returnY;
        final double returnZ;
        final float returnYaw;
        final float returnPitch;
        final GameType previousGameMode;
        final BlockPos roomOrigin;
        final List<BlockPos> orderedLevers = new ArrayList<>();
        final String exitCode;

        int leverStep = 0;
        boolean leversSolved = false;
        int elapsedTicks = 0;

        boolean exitLocked = false;
        int dialogueTicks = 0;
        int dialogueStep = 0;

        boolean inPastStaticBody = false;
        int pastTicks = 0;
        int abductedCount = 0;
        int nextSpawnDelayTicks = 0;
        UUID staticShellUuid = null;
        UUID activeWandererUuid = null;

        SimulationSession(ResourceKey<Level> returnDim, double x, double y, double z,
                          float yaw, float pitch, GameType prevMode, BlockPos origin, String exitCode) {
            this.returnDim = returnDim;
            this.returnX = x;
            this.returnY = y;
            this.returnZ = z;
            this.returnYaw = yaw;
            this.returnPitch = pitch;
            this.previousGameMode = prevMode;
            this.roomOrigin = origin;
            this.exitCode = exitCode;
        }
    }

    private static final Map<UUID, SimulationSession> ACTIVE_SIMS = new ConcurrentHashMap<>();

    public static boolean isInSimulation(UUID playerId) {
        return ACTIVE_SIMS.containsKey(playerId);
    }

    public static void trapPlayerInSimulation(ServerPlayer player) {
        if (player == null || player.level().isClientSide) return;
        UUID id = player.getUUID();
        if (ACTIVE_SIMS.containsKey(id)) return;

        ServerLevel level = player.serverLevel();
        RandomSource rand = level.getRandom();
        int offsetIndex = (Math.abs(id.hashCode() % 48) + 16) * 32;
        BlockPos origin = new BlockPos(
                player.blockPosition().getX() + offsetIndex,
                235,
                player.blockPosition().getZ() + offsetIndex
        );

        String p1 = String.format(Locale.ROOT, "%02d", rand.nextInt(100));
        String p2 = String.format(Locale.ROOT, "%02d", rand.nextInt(100));
        String p3 = String.valueOf(rand.nextInt(10));
        String fullCode = "EXIT_" + p1 + p2 + p3;

        SimulationSession session = new SimulationSession(
                level.dimension(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot(),
                player.gameMode.getGameModeForPlayer(),
                origin,
                fullCode
        );

        buildSimulationRoom(level, origin, session, p1, p2, p3, rand);
        ACTIVE_SIMS.put(id, session);

        player.teleportTo(level, origin.getX() + 6.5D, origin.getY() + 1.0D, origin.getZ() + 6.5D, 180.0F, 0.0F);
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, TOTAL_SIM_TICKS + 2400, 0, false, false));

        level.playSound(null, origin.offset(6, 1, 6), SoundEvents.PORTAL_TRIGGER, SoundSource.HOSTILE, 1.0F, 0.5F);
        player.sendSystemMessage(Component.literal("§5[▓▒░ СИМУЛЯЦИЯ ЭКРАНА ░▒▓] §dСигнал захватил тебя! У тебя есть §f9 минут§d, чтобы выбраться, пока помехи не перепишут тебя."));
        player.sendSystemMessage(Component.literal("§7Подсказка: прочти §fИнструкцию на Кафедре§7 в центре, обыщи §f3 сундука§7 по углам и настрой §f3 переключателя§7."));
    }

    private static void buildSimulationRoom(ServerLevel level, BlockPos origin, SimulationSession session,
                                            String p1, String p2, String p3, RandomSource rand) {
        int sizeX = 13;
        int sizeY = 8;
        int sizeZ = 13;

        for (int dx = 0; dx < sizeX; dx++) {
            for (int dy = 0; dy < sizeY; dy++) {
                for (int dz = 0; dz < sizeZ; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    boolean isWall = dx == 0 || dx == sizeX - 1 || dy == 0 || dy == sizeY - 1 || dz == 0 || dz == sizeZ - 1;
                    if (isWall) {
                        if (dz == 0 && dx > 1 && dx < sizeX - 2 && dy > 0 && dy < sizeY - 1) {
                            BlockState screenBlock = ((dx + dy) % 3 == 0)
                                    ? Blocks.SEA_LANTERN.defaultBlockState()
                                    : Blocks.PURPLE_CONCRETE.defaultBlockState();
                            level.setBlock(pos, screenBlock, 3);
                        } else if (dy == sizeY - 1 && (dx + dz) % 2 == 0) {
                            level.setBlock(pos, Blocks.PURPLE_STAINED_GLASS.defaultBlockState(), 3);
                        } else if ((dx + dy + dz) % 5 == 0) {
                            level.setBlock(pos, Blocks.CRYING_OBSIDIAN.defaultBlockState(), 3);
                        } else {
                            level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 3);
                        }
                    } else {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }

        BlockPos northLever = origin.offset(6, 2, 1);
        BlockPos eastLever = origin.offset(11, 2, 6);
        BlockPos westLever = origin.offset(1, 2, 6);

        placeSwitchNode(level, northLever, origin.offset(6, 2, 0), Direction.SOUTH);
        placeSwitchNode(level, eastLever, origin.offset(12, 2, 6), Direction.WEST);
        placeSwitchNode(level, westLever, origin.offset(0, 2, 6), Direction.EAST);

        List<Map.Entry<String, BlockPos>> nodes = new ArrayList<>(List.of(
                Map.entry("СЕВЕР (у Мега-экрана)", northLever),
                Map.entry("ВОСТОК (правая стена)", eastLever),
                Map.entry("ЗАПАД (левая стена)", westLever)
        ));
        Collections.shuffle(nodes);

        session.orderedLevers.clear();
        for (Map.Entry<String, BlockPos> entry : nodes) {
            session.orderedLevers.add(entry.getValue().immutable());
        }

        BlockPos lecternPos = origin.offset(6, 1, 5);
        level.setBlock(lecternPos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH), 3);
        BlockEntity be = level.getBlockEntity(lecternPos);
        if (be instanceof LecternBlockEntity lectern) {
            ItemStack guide = createWrittenBook(
                    "ПРОТОКОЛ ВЫХОДА",
                    "СИСТЕМА_404",
                    "Симуляция закроется через 9 минут.\n\nШАГ 1: Найди 3 обрывка кода в сундуках по углам.\n\nШАГ 2: Включи переключатели строго по порядку:\n1) "
                            + nodes.get(0).getKey() + "\n2) " + nodes.get(1).getKey() + "\n3) " + nodes.get(2).getKey(),
                    "ШАГ 3: Когда полярность стабилизируется, напиши в чат собранный код формата:\n\nEXIT_XXXXX\n\n(где XXXXX — цифры из 3 записок по порядку Кадров I, II, III)."
            );
            lectern.setBook(guide);
        }

        placeCodeChest(level, origin.offset(2, 1, 2), Direction.SOUTH, "КАДР I (первые 2 цифры)", p1, rand.nextBoolean());
        placeCodeChest(level, origin.offset(10, 1, 2), Direction.SOUTH, "КАДР II (следующие 2 цифры)", p2, false);
        placeCodeChest(level, origin.offset(10, 1, 10), Direction.NORTH, "КАДР III (последняя цифра)", p3, true);
    }

    private static void placeSwitchNode(ServerLevel level, BlockPos leverPos, BlockPos wallPos, Direction facing) {
        level.setBlock(wallPos, Blocks.REDSTONE_LAMP.defaultBlockState(), 3);
        BlockState leverState = Blocks.LEVER.defaultBlockState()
                .setValue(LeverBlock.FACE, AttachFace.WALL)
                .setValue(LeverBlock.FACING, facing)
                .setValue(LeverBlock.POWERED, false);
        level.setBlock(leverPos, leverState, 3);
    }

    private static void placeCodeChest(ServerLevel level, BlockPos pos, Direction facing,
                                       String title, String digits, boolean decoyNote) {
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 3);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof ChestBlockEntity chest) {
            ItemStack note = createWrittenBook(
                    title,
                    "АРХИВ_ПУСТОТЫ",
                    "Фрагмент частоты разрыва:\n\n[ " + digits + " ]\n\nЗапомни эти цифры и объедини с остальными кадрами."
            );
            chest.setItem(13, note);
            if (decoyNote) {
                ItemStack whisper = createWrittenBook(
                        "ПОМЕХИ_ПЛЁНКИ",
                        "НЕИЗВЕСТНЫЙ",
                        "Не верь экрану... оно слышит твоё дыхание... быстрее, время уходит..."
                );
                chest.setItem(4, whisper);
            }
        }
    }
    private static ItemStack createWrittenBook(String title, String author, String... pages) {
        ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
        CompoundTag tag = book.getOrCreateTag();
        tag.putString("title", title);
        tag.putString("author", author);
        ListTag pagesTag = new ListTag();
        for (String page : pages) {
            pagesTag.add(StringTag.valueOf(Component.Serializer.toJson(Component.literal(page))));
        }
        tag.put("pages", pagesTag);
        return book;
    }

    private static void clearSimulationRoom(ServerLevel level, BlockPos origin) {
        for (int dx = 0; dx < 13; dx++) {
            for (int dy = 0; dy < 8; dy++) {
                for (int dz = 0; dz < 13; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    BlockEntity be = level.getBlockEntity(pos);
                    if (be instanceof ChestBlockEntity chest) {
                        chest.clearContent();
                    }
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        SimulationSession session = ACTIVE_SIMS.get(player.getUUID());
        if (session == null) return;

        BlockPos clicked = event.getPos().immutable();
        if (!session.orderedLevers.contains(clicked)) return;

        event.setCanceled(true);
        ServerLevel level = player.serverLevel();

        if (session.exitLocked) {
            level.playSound(null, clicked, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.7F, 0.4F);
            player.sendSystemMessage(Component.literal("§4[▓▒░ ВЫХОД ЗАБЛОКИРОВАН ░▒▓] §cСлишком поздно. Переключатели мертвы — выход больше не работает..."));
            return;
        }

        if (session.leversSolved) {
            player.sendSystemMessage(Component.literal("§5[▓▒░ СИМУЛЯЦИЯ ░▒▓] §dПолярность уже стабилизирована! Введи собранный код §fEXIT_XXXXX§d в чат!"));
            return;
        }

        BlockPos expected = session.orderedLevers.get(session.leverStep);
        if (clicked.equals(expected)) {
            BlockState st = level.getBlockState(clicked);
            if (st.hasProperty(LeverBlock.POWERED)) {
                level.setBlock(clicked, st.setValue(LeverBlock.POWERED, true), 3);
            }
            session.leverStep++;
            level.playSound(null, clicked, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.8F + session.leverStep * 0.25F);
            level.sendParticles(ParticleTypes.PORTAL, clicked.getX() + 0.5, clicked.getY() + 0.5, clicked.getZ() + 0.5, 25, 0.3, 0.3, 0.3, 0.05);

            if (session.leverStep < 3) {
                player.sendSystemMessage(Component.literal("§5[▓▒░ СИМУЛЯЦИЯ ░▒▓] §dУзел полярности принят (§f" + session.leverStep + "/3§d)."));
            } else {
                session.leversSolved = true;
                level.playSound(null, session.roomOrigin.offset(6, 2, 6), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.8F, 1.2F);
                player.sendSystemMessage(Component.literal("§5[▓▒░ СИМУЛЯЦИЯ ░▒▓] §aВсе 3 узла настроены! §dТеперь введи в чат код разрыва из 3 записок (§fEXIT_XXXXX§d)!"));
            }
        } else {
            session.leverStep = 0;
            for (BlockPos leverPos : session.orderedLevers) {
                BlockState st = level.getBlockState(leverPos);
                if (st.hasProperty(LeverBlock.POWERED)) {
                    level.setBlock(leverPos, st.setValue(LeverBlock.POWERED, false), 3);
                }
            }
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 80, 0, false, false));
            level.playSound(null, clicked, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0F, 0.5F);
            player.sendSystemMessage(Component.literal("§5[▓▒░ ОШИБКА ПОЛЯРНОСТИ ░▒▓] §cНеверный порядок! Узлы сброшены — сверься с книгой на Кафедре!"));
        }
    }
    @SubscribeEvent(priority = EventPriority.HIGH)
    public void onChatInSimulation(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (player == null || player.level().isClientSide) return;

        SimulationSession session = ACTIVE_SIMS.get(player.getUUID());
        if (session == null) return;

        String rawMsg = event.getRawText().trim();
        String upper = rawMsg.toUpperCase(Locale.ROOT);

        if (session.inPastStaticBody) {
            ServerLevel level = player.serverLevel();
            Entity targetEntity = session.activeWandererUuid != null ? level.getEntity(session.activeWandererUuid) : null;
            if (targetEntity instanceof LivingEntity wanderer && wanderer.isAlive() && player.distanceToSqr(wanderer) <= 784.0D) {
                handleWandererChatReply(level, player, wanderer, rawMsg);
            }
            return;
        }

        if (!upper.startsWith("EXIT_")) return;
        event.setCanceled(true);

        if (session.exitLocked) {
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.0F, 0.4F);
            player.sendSystemMessage(Component.literal("§4[▓▒░ ОШИБКА ТЕРМИНАЛА ░▒▓] §cКоманда EXIT_XXXXX отклонена. Протокол выхода навсегда отключён."));
            return;
        }

        if (!session.leversSolved) {
            player.sendSystemMessage(Component.literal("§5[▓▒░ СИМУЛЯЦИЯ ░▒▓] §cКод заблокирован! Сначала настрой 3 переключателя по порядку с Кафедры."));
            return;
        }

        if (upper.equals(session.exitCode)) {
            releasePlayerFromSimulation(player, session);
        } else {
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.9F, 0.5F);
            player.sendSystemMessage(Component.literal("§5[▓▒░ НЕВЕРНЫЙ КОД ░▒▓] §cЧастота не совпадает! Проверь порядок цифр Кадров I, II и III в сундуках."));
        }
    }

    private void handleWandererChatReply(ServerLevel level, ServerPlayer player, LivingEntity wanderer, String rawMsg) {
        String lower = rawMsg.toLowerCase(Locale.ROOT);
        String wName = wanderer.getCustomName() != null ? wanderer.getCustomName().getString() : "§eСтранник";
        RandomSource rand = level.getRandom();

        wanderer.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());

        String reply;
        if (containsAny(lower, "помоги", "иди сюда", "подойди", "выход", "портал", "спасу", "сюда", "друг")) {
            reply = "Правда? Ты знаешь, как выбраться отсюда?! Подожди, я сейчас подойду к тебе...";
            if (wanderer instanceof Mob mob) {
                mob.getNavigation().moveTo(player, 1.15D);
            }
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1.0F, 0.95F);
        } else if (containsAny(lower, "убью", "похищ", "экран", "дурак", "тупой", "умри", "сдохни", "страшно")) {
            reply = "Нет! От тебя идут жуткие помехи — не подходи ко мне!!";
            Vec3 away = wanderer.position().subtract(player.position()).normalize();
            if (wanderer instanceof Mob mob) {
                mob.getNavigation().moveTo(wanderer.getX() + away.x * 12.0D, wanderer.getY(), wanderer.getZ() + away.z * 12.0D, 1.35D);
            }
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1.0F, 0.85F);
        } else if (containsAny(lower, "кто ты", "что ты", "как зовут", "имя", "откуда")) {
            reply = "Я " + wName.replace("§e", "") + "... Я просто шёл по тропе, а потом небо зашумело, и я оказался здесь.";
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.0F, 0.9F);
        } else if (rawMsg.contains("?") || containsAny(lower, "где", "как", "почему", "что")) {
            reply = "Я сам ничего не понимаю! Тут всё трещит, как старый телевизор... Ты человек или тень?";
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.0F, 0.9F);
        } else if (containsAny(lower, "привет", "ку", "хай", "здаров", "эй")) {
            reply = "Привет... Слава богу, хоть кто-то живой! Только почему твой голос так странно фонит?..";
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        } else {
            String[] lines = {
                    "Что ты сказал? Твой голос как будто рвётся сквозь помехи...",
                    "Я плохо тебя слышу, здесь слишком громко гудит воздух...",
                    "Не пугай меня так... Кто ты вообще такой?"
            };
            reply = lines[rand.nextInt(lines.length)];
            level.playSound(null, wanderer.blockPosition(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 1.0F, 0.95F);
        }

        player.sendSystemMessage(Component.literal("§7<" + wName + "§7> §f" + reply));
    }

    private boolean containsAny(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) return true;
        }
        return false;
    }

    private void releasePlayerFromSimulation(ServerPlayer player, SimulationSession session) {
        ACTIVE_SIMS.remove(player.getUUID());
        ServerLevel currentLevel = player.serverLevel();
        clearSimulationRoom(currentLevel, session.roomOrigin);

        MinecraftServer server = player.getServer();
        ServerLevel targetLevel = server != null ? server.getLevel(session.returnDim) : currentLevel;
        if (targetLevel == null) targetLevel = currentLevel;

        player.removeEffect(MobEffects.NIGHT_VISION);
        player.removeEffect(MobEffects.CONFUSION);
        player.removeEffect(MobEffects.DARKNESS);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));
        player.teleportTo(targetLevel, session.returnX, session.returnY, session.returnZ, session.returnYaw, session.returnPitch);

        targetLevel.playSound(null, session.returnX, session.returnY, session.returnZ, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.8F);
        player.sendSystemMessage(Component.literal("§5[▓▒░ СИГНАЛ РАЗОРВАН ░▒▓] §aЧастота принята! Ты вырвался из симуляции экрана!"));
    }
    private void enterPastAsStaticBody(ServerPlayer player, SimulationSession session) {
        ServerLevel currentLevel = player.serverLevel();
        clearSimulationRoom(currentLevel, session.roomOrigin);

        MinecraftServer server = player.getServer();
        ServerLevel pastLevel = server != null ? server.getLevel(session.returnDim) : currentLevel;
        if (pastLevel == null) pastLevel = currentLevel;

        double pastX = session.returnX;
        double pastY = session.returnY;
        double pastZ = session.returnZ;

        session.inPastStaticBody = true;
        session.pastTicks = 0;
        session.abductedCount = 0;
        session.nextSpawnDelayTicks = 40;

        player.teleportTo(pastLevel, pastX, pastY, pastZ, session.returnYaw, session.returnPitch);
        player.setGameMode(GameType.ADVENTURE);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.DARKNESS);
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 24000, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 24000, 1, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 24000, 0, false, false));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 24000, 4, false, false));

        WanderingStaticEntity staticShell = ModEntities.WANDERING_STATIC.get().create(pastLevel);
        if (staticShell != null) {
            staticShell.moveTo(pastX, pastY, pastZ, session.returnYaw, session.returnPitch);
            staticShell.setNoAi(true);
            staticShell.setInvulnerable(true);
            staticShell.setCustomName(Component.literal("§5[▓▒░ " + player.getGameProfile().getName() + " ░▒▓]"));
            staticShell.setCustomNameVisible(true);
            pastLevel.addFreshEntity(staticShell);
            session.staticShellUuid = staticShell.getUUID();
        }

        pastLevel.playSound(null, pastX, pastY, pastZ, SoundEvents.PORTAL_TRAVEL, SoundSource.HOSTILE, 1.0F, 0.5F);
        player.sendSystemMessage(Component.literal("§5[▓▒░ ПРОШЛОЕ: ТЕЛО СТАТИКИ ░▒▓] §dТы перенесён в прошлое в облике Статики! Видишь, как другие бродят вдалеке..."));
        player.sendSystemMessage(Component.literal("§5[▓▒░ УСЛОВИЕ ВОЗВРАТА ░▒▓] §fВыследи и похить 5 Странников§d (подойди и ударь ЛКМ, нажми ПКМ или замани их через чат). Они появляются по одному вдали!"));
    }

    private void spawnSingleDistantWanderer(ServerLevel level, ServerPlayer player, SimulationSession session) {
        String[] names = {
                "Странник_Иван", "Странник_Артём", "Странник_Макс",
                "Странник_Лера", "Странник_Дэн"
        };
        RandomSource rand = level.getRandom();

        double angle = rand.nextDouble() * Math.PI * 2.0D;
        double dist = 45.0D + rand.nextDouble() * 35.0D;
        double wx = player.getX() + Math.cos(angle) * dist;
        double wz = player.getZ() + Math.sin(angle) * dist;
        double wy = player.getY();

        if (level.dimension() == Level.OVERWORLD) {
            int topY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) wx, (int) wz);
            if (topY > level.getMinBuildHeight()) {
                wy = topY;
            }
        }

        Zombie wanderer = new Zombie(level);
        wanderer.moveTo(wx, wy, wz, rand.nextFloat() * 360.0F, 0.0F);
        wanderer.setCustomName(Component.literal("§e" + names[session.abductedCount % names.length]));
        wanderer.setCustomNameVisible(true);
        wanderer.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.PLAYER_HEAD));
        wanderer.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.LEATHER_CHESTPLATE));
        wanderer.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
        wanderer.setDropChance(EquipmentSlot.HEAD, 0.0F);
        wanderer.setDropChance(EquipmentSlot.CHEST, 0.0F);
        wanderer.setDropChance(EquipmentSlot.LEGS, 0.0F);
        wanderer.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 24000, 4, false, false));
        level.addFreshEntity(wanderer);

        session.activeWandererUuid = wanderer.getUUID();
        String dirText = getCardinalDirection(wx - player.getX(), wz - player.getZ());
        int blocksAway = (int) Math.round(dist);
        player.sendSystemMessage(Component.literal("§5[▓▒░ ПЕЛЕНГ ПОМЕХ ░▒▓] §dЗамечен след Странника: примерно §f" + blocksAway + " бл.§d на §f" + dirText + "§d..."));
    }

    private String getCardinalDirection(double dx, double dz) {
        double angle = Math.toDegrees(Math.atan2(dz, dx));
        if (angle < 0) angle += 360.0D;
        if (angle >= 337.5 || angle < 22.5) return "востоке";
        if (angle < 67.5) return "юго-востоке";
        if (angle < 112.5) return "юге";
        if (angle < 157.5) return "юго-западе";
        if (angle < 202.5) return "западе";
        if (angle < 247.5) return "северо-западе";
        if (angle < 292.5) return "севере";
        return "северо-востоке";
    }
    @SubscribeEvent
    public void onPlayerAttackEntity(LivingAttackEvent event) {
        if (event.getEntity().level().isClientSide) return;
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        SimulationSession session = ACTIVE_SIMS.get(player.getUUID());
        if (session == null || !session.inPastStaticBody) return;

        LivingEntity target = event.getEntity();
        if (target.getUUID().equals(session.staticShellUuid)) {
            event.setCanceled(true);
            return;
        }

        if (isValidAbductionTarget(session, target)) {
            event.setCanceled(true);
            abductTarget(player, session, target);
        }
    }

    @SubscribeEvent
    public void onPlayerInteractEntity(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        SimulationSession session = ACTIVE_SIMS.get(player.getUUID());
        if (session == null || !session.inPastStaticBody) return;

        if (event.getTarget() instanceof LivingEntity target && isValidAbductionTarget(session, target)) {
            event.setCanceled(true);
            abductTarget(player, session, target);
        }
    }

    private boolean isValidAbductionTarget(SimulationSession session, LivingEntity target) {
        return (session.activeWandererUuid != null && session.activeWandererUuid.equals(target.getUUID()))
                || target instanceof ServerPlayer;
    }

    private void abductTarget(ServerPlayer player, SimulationSession session, LivingEntity target) {
        ServerLevel level = player.serverLevel();
        double tx = target.getX();
        double ty = target.getY();
        double tz = target.getZ();
        String victimName = target.getCustomName() != null ? target.getCustomName().getString() : target.getName().getString();

        if (session.activeWandererUuid != null && session.activeWandererUuid.equals(target.getUUID())) {
            session.activeWandererUuid = null;
        }
        session.abductedCount++;
        session.nextSpawnDelayTicks = WANDERER_RESPAWN_COOLDOWN;

        level.sendParticles(ParticleTypes.WITCH, tx, ty + 1.0, tz, 45, 0.5, 1.0, 0.5, 0.08);
        level.sendParticles(ParticleTypes.PORTAL, tx, ty + 1.0, tz, 35, 0.4, 0.9, 0.4, 0.1);
        level.playSound(null, tx, ty, tz, SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.0F, 0.45F);
        level.playSound(null, tx, ty, tz, SoundEvents.PORTAL_TRIGGER, SoundSource.HOSTILE, 0.8F, 0.7F);

        if (target instanceof ServerPlayer otherPlayer) {
            trapPlayerInSimulation(otherPlayer);
        } else {
            target.discard();
        }

        String[] screams = {
                "нет, не затягивай меня в экран!!",
                "кто здесь?! что это за помехи?!",
                "помогите, я исчезаю!!",
                "я не хочу становиться частью экрана!",
                "нет-нет-нет, только не в Пустоту!"
        };
        String scream = screams[(session.abductedCount - 1) % screams.length];
        player.sendSystemMessage(Component.literal("§7<" + victimName + "§7> §f" + scream));
        player.sendSystemMessage(Component.literal("§5[▓▒░ ПОХИЩЕНИЕ ░▒▓] §dСтранник поглощён экраном (§f" + session.abductedCount + "/" + REQUIRED_ABDUCTIONS + "§d)."));

        if (session.abductedCount >= REQUIRED_ABDUCTIONS) {
            restorePlayerBody(player, session);
        } else {
            player.sendSystemMessage(Component.literal("§7Эфир затих... следующий след появится через 25 секунд."));
        }
    }

    private void restorePlayerBody(ServerPlayer player, SimulationSession session) {
        ACTIVE_SIMS.remove(player.getUUID());
        ServerLevel level = player.serverLevel();

        if (session.staticShellUuid != null) {
            Entity shell = level.getEntity(session.staticShellUuid);
            if (shell != null) shell.discard();
        }
        if (session.activeWandererUuid != null) {
            Entity w = level.getEntity(session.activeWandererUuid);
            if (w != null) w.discard();
        }

        player.setGameMode(session.previousGameMode);
        player.removeEffect(MobEffects.INVISIBILITY);
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(MobEffects.NIGHT_VISION);
        player.removeEffect(MobEffects.CONFUSION);
        player.removeEffect(MobEffects.DARKNESS);
        player.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 4, false, false));

        level.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1.0, player.getZ(), 50, 0.5, 1.0, 0.5, 0.1);
        level.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 0.8F);
        player.sendSystemMessage(Component.literal("§5[▓▒░ ОБМЕН ЗАВЕРШЁН ░▒▓] §aТы похитил 5 Странников вместо себя! Экран вернул тебе твоё тело!"));
    }
    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        SimulationSession session = ACTIVE_SIMS.get(player.getUUID());
        if (session == null) return;

        ServerLevel level = player.serverLevel();

        if (session.inPastStaticBody) {
            session.pastTicks++;
            if (session.staticShellUuid != null) {
                Entity shell = level.getEntity(session.staticShellUuid);
                if (shell != null && shell.isAlive()) {
                    shell.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                    shell.setYHeadRot(player.getYHeadRot());
                }
            }

            Entity activeTarget = session.activeWandererUuid != null ? level.getEntity(session.activeWandererUuid) : null;
            if (activeTarget == null || !activeTarget.isAlive()) {
                session.activeWandererUuid = null;
                if (session.nextSpawnDelayTicks > 0) {
                    session.nextSpawnDelayTicks--;
                } else {
                    spawnSingleDistantWanderer(level, player, session);
                }
            }

            if (session.pastTicks % 20 == 0) {
                String hint = activeTarget != null
                        ? "§7след активен (~" + Math.round(player.distanceTo(activeTarget)) + " бл.)"
                        : "§7поиск сигнала (" + (session.nextSpawnDelayTicks / 20) + "с)";
                player.displayClientMessage(
                        Component.literal("§5[▓▒░ ТЕЛО СТАТИКИ ░▒▓] §dПохищено: §f" + session.abductedCount + "/" + REQUIRED_ABDUCTIONS + " " + hint),
                        true
                );
                level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 6, 0.3, 0.6, 0.3, 0.01);
            }
            return;
        }
        if (session.exitLocked) {
            session.dialogueTicks++;
            if (session.dialogueTicks % 80 == 1) {
                session.dialogueStep++;
                switch (session.dialogueStep) {
                    case 1 -> {
                        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 1.0F, 0.45F);
                        player.sendSystemMessage(Component.literal("§5[▓▒░ СТАТИКА ░▒▓] §dВремя вышло... Рычаги замерли, а код больше не откроет дверь..."));
                    }
                    case 2 -> {
                        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
                        level.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.get(), SoundSource.HOSTILE, 1.0F, 0.5F);
                        player.sendSystemMessage(Component.literal("§5[▓▒░ СТАТИКА ░▒▓] §dПомехи переписали твой голос и твоё лицо. §5Теперь ТЫ и есть Статика..."));
                    }
                    case 3 -> {
                        player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, false));
                        level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0F, 0.45F);
                        player.sendSystemMessage(Component.literal("§5[▓▒░ СТАТИКА ░▒▓] §dХочешь вернуть своё тело? Забери в экран §f5 Странников§d вместо себя..."));
                    }
                    default -> {
                        enterPastAsStaticBody(player, session);
                    }
                }
            }
            return;
        }

        session.elapsedTicks++;
        int remainingTicks = TOTAL_SIM_TICKS - session.elapsedTicks;

        if (session.elapsedTicks % 20 == 0) {
            int secLeft = Math.max(0, remainingTicks / 20);
            int mins = secLeft / 60;
            int secs = secLeft % 60;
            String color = secLeft <= 60 ? "§c" : (secLeft <= 180 ? "§e" : "§d");
            player.displayClientMessage(
                    Component.literal(String.format(Locale.ROOT, "§5[▓▒░ СИМУЛЯЦИЯ ░▒▓] %sДо блокировки выхода: %02d:%02d", color, mins, secs)),
                    true
            );

            if (!session.leversSolved && session.leverStep < session.orderedLevers.size()) {
                BlockPos next = session.orderedLevers.get(session.leverStep);
                level.sendParticles(ParticleTypes.WITCH, next.getX() + 0.5, next.getY() + 0.5, next.getZ() + 0.5, 4, 0.2, 0.2, 0.2, 0.01);
            }

            if (secLeft == 360) {
                player.sendSystemMessage(Component.literal("§5[▓▒░ 06:00 ░▒▓] §dСимуляция пробивает защиту... помехи усиливаются..."));
            } else if (secLeft == 180) {
                player.sendSystemMessage(Component.literal("§5[▓▒░ 03:00 ░▒▓] §cКРИТИЧЕСКИЕ ПОМЕХИ! Границы комнаты сжимаются, экран разъедает сознание!"));
            } else if (secLeft == 60) {
                player.sendSystemMessage(Component.literal("§5[▓▒░ 01:00 ░▒▓] §4ОСТАЛАСЬ 1 МИНУТА! Введи код разрыва немедленно!"));
            }

            if (session.elapsedTicks >= 3600 && session.elapsedTicks < 7200) {
                if (secLeft % 15 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 45, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 0, false, false));
                    level.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_CAVE.get(), SoundSource.HOSTILE, 0.8F, 0.6F);
                }
            } else if (session.elapsedTicks >= 7200 && session.elapsedTicks < 9600) {
                if (secLeft % 10 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 90, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0, false, false));
                    level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 0.9F, 0.5F);
                }
            } else if (session.elapsedTicks >= 9600) {
                if (secLeft % 3 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0, false, false));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1, false, false));
                    level.playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.45F);
                }
            }
        }

        if (remainingTicks <= 0) {
            session.exitLocked = true;
            session.dialogueTicks = 0;
            session.dialogueStep = 0;
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 3, false, false));
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 400, 0, false, false));
        }
    }

    @SubscribeEvent
    public void onPlayerDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SimulationSession session = ACTIVE_SIMS.remove(player.getUUID());
            if (session != null) {
                player.setGameMode(session.previousGameMode);
                player.removeAllEffects();
                if (session.inPastStaticBody) {
                    if (session.staticShellUuid != null) {
                        Entity shell = player.serverLevel().getEntity(session.staticShellUuid);
                        if (shell != null) shell.discard();
                    }
                    if (session.activeWandererUuid != null) {
                        Entity w = player.serverLevel().getEntity(session.activeWandererUuid);
                        if (w != null) w.discard();
                    }
                } else {
                    clearSimulationRoom(player.serverLevel(), session.roomOrigin);
                }
            }
        }
    }
}
