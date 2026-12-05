package com.shadowstatic.mod;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MonsterChatHandler {

    private static final double CHAT_RADIUS = 28.0D;
    private static final long INSULT_RESET_MS = 120_000L;
    private static final Set<String> LECTERN_COMMANDS = Set.of(
            "BASE_SMOKE", "SCREEN_PULSE", "TRANSFER_WORLD"
    );

    private static final Map<UUID, Integer> INSULT_COUNTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_INSULT_TIME = new ConcurrentHashMap<>();

    @SubscribeEvent(priority = EventPriority.LOW)
    public void onServerChat(ServerChatEvent event) {
        if (event.isCanceled()) return;

        ServerPlayer player = event.getPlayer();
        if (player == null || player.level().isClientSide) return;

        if (TvBaseBuilder.hasActiveLectern(player) || StaticSimulationHandler.isInSimulation(player.getUUID())) {
            return;
        }

        String rawMessage = event.getRawText().trim();
        if (rawMessage.isEmpty()) return;

        String upper = rawMessage.toUpperCase(Locale.ROOT);
        if (LECTERN_COMMANDS.contains(upper)) {
            return;
        }

        ServerLevel level = player.serverLevel();
        AABB box = player.getBoundingBox().inflate(CHAT_RADIUS);

        List<Entity> monsters = level.getEntities(player, box,
                e -> e.isAlive() && (e instanceof WanderingStaticEntity || e instanceof TvGuardianEntity));

        if (monsters.isEmpty()) return;

        Entity nearest = monsters.stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                .orElse(null);

        if (nearest == null || !player.isAlive() || !nearest.isAlive()) return;

        String lower = rawMessage.toLowerCase(Locale.ROOT);
        RandomSource rand = level.getRandom();

        if (nearest instanceof WanderingStaticEntity staticEntity) {
            handleWanderingStaticReply(level, player, staticEntity, rawMessage, lower, rand);
        } else if (nearest instanceof TvGuardianEntity guardian) {
            handleTvGuardianReply(level, player, guardian, rawMessage, lower, rand);
        }
    }

    private int recordInsult(UUID playerId) {
        long now = System.currentTimeMillis();
        Long last = LAST_INSULT_TIME.get(playerId);
        int count = (last == null || (now - last) > INSULT_RESET_MS) ? 1 : INSULT_COUNTS.getOrDefault(playerId, 0) + 1;
        INSULT_COUNTS.put(playerId, count);
        LAST_INSULT_TIME.put(playerId, now);
        return count;
    }

    private boolean isInsultText(String lower) {
        return containsAny(lower,
                "дурак", "тупой", "идиот", "дебил", "урод", "тварь", "мразь",
                "мусор", "слабак", "лох", "клоун", "ничтожество", "сука", "бля", "гад", "ублюдок");
    }

    private boolean isQuestionText(String raw, String lower) {
        return raw.contains("?") || containsAny(lower,
                "почему", "зачем", "как", "где", "куда", "откуда", "когда", "сколько", "ли ");
    }
    private void handleWanderingStaticReply(ServerLevel level, ServerPlayer player,
                                            WanderingStaticEntity entity, String raw,
                                            String lower, RandomSource rand) {
        int stage = entity.getDeformStage();
        String victimName = resolveVictimName(level, entity);
        String glitchWord = corruptText(extractKeyword(raw), rand);

        String reply;
        if (isInsultText(lower)) {
            int strike = recordInsult(player.getUUID());
            if (strike == 1) {
                reply = "н-не говори так... это злит помехи... я еле сдерживаю себя... («" + glitchWord + "»)";
                entity.getNavigation().stop();
                entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
                level.playSound(null, entity.blockPosition(), SoundEvents.AMBIENT_CAVE.get(), SoundSource.HOSTILE, 1.0F, 0.55F);
            } else if (strike == 2) {
                reply = "я просил тебя замолчать... плёнка рвётся... ещё одно слово — и я не смогу себя остановить...";
                teleportBehindPlayer(level, player, entity, rand);
                entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 70, 0, false, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, false, false));
                level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_STARE, SoundSource.HOSTILE, 1.0F, 0.5F);
            } else {
                INSULT_COUNTS.remove(player.getUUID());
                reply = "прости... сигнал сорвался... добро пожаловать внутрь экрана...";
                level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.0F, 0.45F);
                level.sendParticles(ParticleTypes.WITCH, entity.getX(), entity.getY() + 1.0, entity.getZ(), 30, 0.5, 0.9, 0.5, 0.05);
                player.sendSystemMessage(Component.literal("§5[▓▒░ " + victimName + " ░▒▓] §d" + reply));
                StaticSimulationHandler.trapPlayerInSimulation(player);
                return;
            }
        } else if (containsAny(lower, "кто ты", "что ты", "имя", "ты кто", "who")) {
            reply = "я был... " + victimName + "... пока экран не стёр моё лицо... стадия " + (stage + 1) + "...";
            entity.getNavigation().stop();
            entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
        } else if (containsAny(lower, "выход", "зеркало", "пульт", "уйти", "сбежать", "выбраться")) {
            reply = "зеркало треснуло... ищи Врата с Кафедрами под Мега-экраном... или тайный сундук наверху...";
            entity.getNavigation().stop();
            entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 1.2, entity.getZ(), 25, 0.4, 0.8, 0.4, 0.1);
        } else if (containsAny(lower, "база", "экран", "тв", "телевизор", "сигнал", "кафедра", "протокол")) {
            reply = "ОНИ смотрят на тебя сквозь " + glitchWord + "... на самом верху спрятан Протокол... берегись Стражей...";
            entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
        } else if (containsAny(lower, "страж", "охран", "робот", "монстр")) {
            reply = "Стражи заперты здесь навсегда... они никого не выпустят из Пустоты...";
            entity.getNavigation().stop();
        } else if (containsAny(lower, "помоги", "страшно", "спаси", "боюсь", "не трогай")) {
            reply = "беги, пока помехи не переписали тебя... " + glitchWord + "...";
            teleportBehindPlayer(level, player, entity, rand);
        } else if (containsAny(lower, "убью", "сдохни", "умри", "враг", "атак", "бей")) {
            reply = "боль... помехи... ты останешься здесь навсегда...";
            entity.setTarget(player);
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0, false, false));
            level.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 1.0F, 0.5F);
        } else if (isQuestionText(raw, lower)) {
            String[] questionHints = {
                    "спрашиваешь про «" + glitchWord + "»?.. загляни в сундук на верхней площадке, там всё записано...",
                    "тише... не спрашивай вслух про «" + glitchWord + "»... Кафедра у Врат знает команды переноса...",
                    "почему?.. потому что мы застряли между кадрами... стадия " + (stage + 1) + "... слышишь гул экрана?.."
            };
            reply = questionHints[rand.nextInt(questionHints.length)];
            entity.getNavigation().stop();
            entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, false, false));
            level.playSound(null, entity.blockPosition(), SoundEvents.AMBIENT_CAVE.get(), SoundSource.HOSTILE, 0.9F, 0.55F);
        } else if (containsAny(lower, "привет", "ку", "хай", "здаров", "hello", "hi")) {
            reply = "т-ты... слышишь меня?.. я всё ещё внутри " + glitchWord + "... не смотри в экран...";
            entity.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            level.playSound(null, entity.blockPosition(), SoundEvents.AMBIENT_CAVE.get(), SoundSource.HOSTILE, 0.9F, 0.6F);
        } else {
            String[] fallbacks = {
                    "ш-ш-ш... «" + glitchWord + "»... твой голос уже записан на плёнку...",
                    "повтори... частота рвётся... «" + glitchWord + "»... мы заперты за стеклом...",
                    "твой сигнал слишком яркий... «" + glitchWord + "»... оглянись..."
            };
            reply = fallbacks[rand.nextInt(fallbacks.length)];
            if (rand.nextFloat() < 0.35F) {
                teleportBehindPlayer(level, player, entity, rand);
            }
        }

        String formatted = "§5[▓▒░ " + victimName + " ░▒▓] §d" + reply;
        player.sendSystemMessage(Component.literal(formatted));
    }
    private static final Map<UUID, Integer> GUARDIAN_INSULT_COUNTS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> GUARDIAN_LAST_INSULT_TIME = new ConcurrentHashMap<>();

    private int recordGuardianInsult(UUID playerId) {
        long now = System.currentTimeMillis();
        Long last = GUARDIAN_LAST_INSULT_TIME.get(playerId);
        int count = (last == null || (now - last) > INSULT_RESET_MS) ? 1 : GUARDIAN_INSULT_COUNTS.getOrDefault(playerId, 0) + 1;
        GUARDIAN_INSULT_COUNTS.put(playerId, count);
        GUARDIAN_LAST_INSULT_TIME.put(playerId, now);
        return count;
    }

    private void handleTvGuardianReply(ServerLevel level, ServerPlayer player,
                                       TvGuardianEntity guardian, String raw,
                                       String lower, RandomSource rand) {
        String reply;
        if (isInsultText(lower)) {
            int strike = recordGuardianInsult(player.getUUID());
            if (strike == 1) {
                reply = "[Предупреждение 1/2]: Я слышу каждую твою помеху. Не испытывай моё терпение и отойди, пока можешь.";
                guardian.getNavigation().stop();
                guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 0.5F);
            } else if (strike == 2) {
                reply = "[Предупреждение 2/2]: Ты сам зовёшь беду. Скажешь это ещё раз — и Пустота поглотит тебя.";
                guardian.getNavigation().stop();
                guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                guardian.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 0));
                level.playSound(null, guardian.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.6F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, guardian.getX(), guardian.getY() + 1.5, guardian.getZ(), 15, 0.4, 0.6, 0.4, 0.1);
            } else {
                GUARDIAN_INSULT_COUNTS.remove(player.getUUID());
                reply = "[Срыв сигнала]: Ты сам выбрал этот конец. Теперь ты останешься в Пустоте навсегда.";
                guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
                guardian.setTarget(player);
                guardian.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 240, 0));
                guardian.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 180, 0));
                level.playSound(null, guardian.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.0F, 0.45F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, guardian.getX(), guardian.getY() + 1.5, guardian.getZ(), 35, 0.5, 0.8, 0.5, 0.15);
            }
        } else if (containsAny(lower, "база", "экран", "кафедра", "протокол", "перенос")) {
            reply = "Тебе запрещено приближаться к Базе и Протоколу. Отойди от экрана.";
            guardian.setTarget(player);
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
        } else if (containsAny(lower, "кто ты", "что ты", "страж", "кто вы")) {
            reply = "Я Страж этой Пустоты. Я слежу, чтобы ни одна тень не вышла за пределы экрана.";
            guardian.getNavigation().stop();
            guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
        } else if (containsAny(lower, "выход", "зеркало", "пульт", "уйти")) {
            reply = "Отсюда нет обратного пути. Пустота не отпускает тех, кто вошёл.";
            guardian.setTarget(player);
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
        } else if (isQuestionText(raw, lower)) {
            reply = "Тебе не стоит знать ответы. Твой след уже виден на координатах X="
                    + player.blockPosition().getX() + " Z=" + player.blockPosition().getZ() + ". Уходи.";
            guardian.getNavigation().stop();
            guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 0.6F);
        } else if (containsAny(lower, "привет", "мир", "не стреляй", "стой")) {
            reply = "Тебе здесь не рады. Уходи, пока экран не запомнил твоё лицо.";
            guardian.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition());
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
        } else {
            String[] signals = {
                    "Ты ступил на запретную частоту. Уровень помех: " + (400 + rand.nextInt(599)) + " МГц.",
                    "От тебя исходит чужой сигнал. Не задерживайся в этом секторе.",
                    "Мега-экран уже видит тебя. Не совершай резких движений."
            };
            reply = signals[rand.nextInt(signals.length)];
            level.playSound(null, guardian.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
        }

        String formatted = "§8[█ СИГНАЛ-СТРАЖ █] §7" + reply;
        player.sendSystemMessage(Component.literal(formatted));
    }

    private String resolveVictimName(ServerLevel level, WanderingStaticEntity entity) {
        UUID uuid = entity.getVictimUuid().orElse(null);
        if (uuid != null) {
            Player victim = level.getServer().getPlayerList().getPlayer(uuid);
            if (victim != null) {
                return victim.getGameProfile().getName();
            }
        }
        return "НОСИТЕЛЬ_404";
    }

    private void teleportBehindPlayer(ServerLevel level, ServerPlayer player,
                                      WanderingStaticEntity entity, RandomSource rand) {
        Vec3 look = player.getLookAngle();
        double dist = 2.5D + rand.nextDouble() * 1.5D;
        double tx = player.getX() - look.x * dist;
        double tz = player.getZ() - look.z * dist;
        double ty = player.getY();

        entity.teleportTo(tx, ty, tz);
        level.playSound(null, tx, ty, tz, SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 0.6F);
        level.sendParticles(ParticleTypes.SMOKE, tx, ty + 1.0, tz, 20, 0.3, 0.7, 0.3, 0.02);
    }

    private String extractKeyword(String raw) {
        String[] parts = raw.split("\\s+");
        String longest = parts[0];
        for (String p : parts) {
            if (p.length() > longest.length()) {
                longest = p;
            }
        }
        return longest.length() > 16 ? longest.substring(0, 16) : longest;
    }

    private String corruptText(String text, RandomSource rand) {
        char[] glitchChars = {'▓', '▒', '░', '#', '?'};
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (rand.nextFloat() < 0.25F) {
                sb.append(glitchChars[rand.nextInt(glitchChars.length)]);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private boolean containsAny(String text, String... keys) {
        for (String k : keys) {
            if (text.contains(k)) return true;
        }
        return false;
    }
}
