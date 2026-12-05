package com.shadowstatic.mod;

import com.google.gson.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

public class StaticAiBrain {
    private static final String API_URL = "https://openrouter.ai";
    private static final String DEFAULT_MODEL = "openrouter/free";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private static final Map<UUID, List<String>> HISTORY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> TRUCE_UNTIL = new ConcurrentHashMap<>();
    private static final Set<UUID> FIRST_SHOW_DONE = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> ACT2_UNLOCKED = ConcurrentHashMap.newKeySet();
    private static String cachedKey = null;
    private static String cachedModel = DEFAULT_MODEL;

    private static long lastCfgRead = 0L;

    private static void loadConfig() {
        if (cachedModel == null || cachedModel.isBlank()) cachedModel = DEFAULT_MODEL;
        long now = System.currentTimeMillis();
        if (cachedKey != null && (!cachedKey.isEmpty() || now - lastCfgRead < 30000L)) return;
        lastCfgRead = now;
        String env = System.getenv("SHADOWSTATIC_AI_KEY");
        if (env != null && !env.isBlank()) { cachedKey = env.trim(); return; }
        try {
            Path cfg = FMLPaths.CONFIGDIR.get().resolve("shadowstatic-ai.json");
            if (!Files.exists(cfg)) {
                Files.writeString(cfg, "{\"api_key\": \"\", \"model\": \"openrouter/free\"}\n");
                cachedKey = ""; return;
            }
            JsonObject obj = JsonParser.parseString(Files.readString(cfg)).getAsJsonObject();
            cachedKey = obj.has("api_key") ? obj.get("api_key").getAsString().trim() : "";
            if (obj.has("model") && !obj.get("model").getAsString().isBlank())
                cachedModel = obj.get("model").getAsString().trim();
        } catch (Exception e) { cachedKey = ""; }
    }

    private static class BrainData extends net.minecraft.world.level.saveddata.SavedData {
        final Set<UUID> act2 = new HashSet<>();
        final Set<UUID> firstShow = new HashSet<>();

        static BrainData get(net.minecraft.server.MinecraftServer srv) {
            return srv.overworld().getDataStorage().computeIfAbsent(BrainData::load, BrainData::new, "shadowstatic_brain");
        }

        static BrainData load(net.minecraft.nbt.CompoundTag tag) {
            BrainData d = new BrainData();
            for (var el : tag.getList("act2", 8)) {
                try { d.act2.add(UUID.fromString(el.getAsString())); } catch (Exception ignored) {}
            }
            for (var el : tag.getList("show", 8)) {
                try { d.firstShow.add(UUID.fromString(el.getAsString())); } catch (Exception ignored) {}
            }
            return d;
        }

        @Override
        public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag) {
            var l1 = new net.minecraft.nbt.ListTag();
            for (UUID id : act2) l1.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
            var l2 = new net.minecraft.nbt.ListTag();
            for (UUID id : firstShow) l2.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
            tag.put("act2", l1); tag.put("show", l2);
            return tag;
        }
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public void onServerStarting(net.minecraftforge.event.server.ServerStartingEvent event) {
        BrainData d = BrainData.get(event.getServer());
        ACT2_UNLOCKED.addAll(d.act2);
        FIRST_SHOW_DONE.addAll(d.firstShow);
    }

    public static boolean isTruceActive(UUID id) {
        return TRUCE_UNTIL.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    public static boolean isAct2Unlocked(UUID id) { return ACT2_UNLOCKED.contains(id); }

    public static boolean isAct2Unlocked(ServerPlayer sp) { return isAct2Unlocked(sp.getUUID()); }

    public static void unlockAct2(ServerPlayer sp) {
        ACT2_UNLOCKED.add(sp.getUUID());
        var srv = sp.getServer();
        if (srv != null) { var d = BrainData.get(srv); d.act2.add(sp.getUUID()); d.setDirty(); }
    }

    public static boolean hasSeenFirstShow(ServerPlayer sp) { return FIRST_SHOW_DONE.contains(sp.getUUID()); }

    public static void markFirstShow(ServerPlayer sp) {
        FIRST_SHOW_DONE.add(sp.getUUID());
        var srv = sp.getServer();
        if (srv != null) { var d = BrainData.get(srv); d.firstShow.add(sp.getUUID()); d.setDirty(); }
    }

    public static void onStaticTick(WanderingStaticEntity entity, ServerLevel level) {
        if (entity.tickCount % 20 != 0) return;
        ServerPlayer target = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer sp : level.players()) {
            if (!sp.isAlive() || sp.isSpectator()) continue;
            double d = entity.distanceToSqr(sp);
            if (d < best) { best = d; target = sp; }
        }
        if (target == null) return;
        double dist = Math.sqrt(best);
        if (dist > 28.0) {
            for (int i = 0; i < 14; i++) {
                double ang = target.getRandom().nextDouble() * Math.PI * 2.0;
                double r = 18.0 + target.getRandom().nextDouble() * 6.0;
                int bx = (int) Math.floor(target.getX() + Math.cos(ang) * r);
                int bz = (int) Math.floor(target.getZ() + Math.sin(ang) * r);
                int by = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
                var pos = new net.minecraft.core.BlockPos(bx, by, bz);
                if (by > level.getMinBuildHeight() + 1 && by + entity.getBbHeight() < level.getMaxBuildHeight()
                        && level.getBlockState(pos.below()).blocksMotion()) {
                    double nx = bx + 0.5, nz = bz + 0.5;
                    var movedBox = entity.getBoundingBox().move(nx - entity.getX(), by - entity.getY(), nz - entity.getZ());
                    if (level.noCollision(entity, movedBox) && !level.containsAnyLiquid(movedBox)) {
                        entity.setTarget(null);
                        entity.getNavigation().stop();
                        entity.teleportTo(nx, by, nz);
                        entity.getLookControl().setLookAt(target, 30.0F, 30.0F);
                        level.sendParticles(ParticleTypes.LARGE_SMOKE, nx, by + 1.0, nz, 18, 0.4, 0.8, 0.4, 0.02);
                        break;
                    }
                }
            }
        } else if (dist <= 14.0 && !hasSeenFirstShow(target)) {
            markFirstShow(target);
            entity.setTarget(null);
            entity.getNavigation().stop();
            entity.getLookControl().setLookAt(target, 30.0F, 30.0F);
            level.playSound(null, entity.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.0F, 0.5F);
            target.sendSystemMessage(Component.literal("\u00a75[\u2593\u2592\u2591 СТАТИКА \u2591\u2592\u2593] \u00a7d...я вижу тебя сквозь снег экрана. Поговори со мной."));
        }
    }

    private static final Set<UUID> IN_FLIGHT = ConcurrentHashMap.newKeySet();

    public static void askStatic(ServerPlayer sp, WanderingStaticEntity entity, String msg) {
        UUID id = sp.getUUID();
        if (!IN_FLIGHT.add(id)) return;
        loadConfig();
        List<String> hist = HISTORY.computeIfAbsent(id, k -> new ArrayList<>());
        List<String> snapshot;
        synchronized (hist) {
            hist.add("Игрок: " + msg);
            while (hist.size() > 6) hist.remove(0);
            snapshot = List.copyOf(hist);
        }

        CompletableFuture.supplyAsync(() -> {
            if (cachedKey != null && !cachedKey.isEmpty()) {
                String ai = callOpenRouter(snapshot);
                if (ai != null && !ai.isBlank()) return ai;
            }
            return offlineReply(msg, snapshot.size());
        }).whenComplete((reply, err) -> {
            String finalReply = (err != null || reply == null || reply.isBlank()) ? offlineReply(msg, snapshot.size()) : reply;
            var srv = sp.getServer();
            if (srv == null) { IN_FLIGHT.remove(id); return; }
            try {
                srv.execute(() -> {
                    try {
                        if (!sp.isAlive() || entity == null || !entity.isAlive() || entity.level() != sp.serverLevel()) return;
                        boolean heart = finalReply.contains("[ACT:HEART]") || isCompliment(msg);
                        String clean = finalReply.replaceAll("\\[ACT:[^\\]]+\\]", "").trim();
                        if (clean.isEmpty()) clean = "*экран мягко мерцает тёплым светом*";
                        synchronized (hist) {
                            hist.add("Статика: " + clean);
                            while (hist.size() > 6) hist.remove(0);
                        }
                        if (heart) {
                            TRUCE_UNTIL.put(id, System.currentTimeMillis() + 180_000L);
                            entity.setTarget(null);
                            entity.getNavigation().stop();
                            sp.serverLevel().sendParticles(ParticleTypes.HEART, entity.getX(), entity.getY() + 2.2, entity.getZ(), 10, 0.5, 0.4, 0.5, 0.05);
                        }
                        boolean meaningful = msg.replaceAll("[^\\p{L}]", "").length() >= 3;
                        boolean firstAct2 = meaningful && !isAct2Unlocked(sp);
                        if (meaningful) unlockAct2(sp);
                        sp.sendSystemMessage(Component.literal("\u00a75[\u2593\u2592\u2591 СТАТИКА \u2591\u2592\u2593] \u00a7d" + clean));
                        if (firstAct2) {
                            sp.sendSystemMessage(Component.literal("\u00a76[АКТ II ОТКРЫТ] \u00a7eТелевизоры Будущего в Пустоте пробудились..."));
                        }
                    } finally {
                        IN_FLIGHT.remove(id);
                    }
                });
            } catch (Exception e) {
                IN_FLIGHT.remove(id);
            }
        });
    }

    private static boolean isCompliment(String m) {
        String s = m.toLowerCase(Locale.ROOT);
        return s.contains("красив") || s.contains("мил") || s.contains("крут") || s.contains("нрави") || s.contains("любл") || s.contains("друг") || s.contains("спасиб") || s.contains("хорош");
    }

    private static String callOpenRouter(List<String> snapshot) {
        try {
            String endpoint = "https://openrouter.ai" + "/api/v1/chat/completions";
            JsonObject body = new JsonObject();
            body.addProperty("model", cachedModel);
            JsonArray msgs = new JsonArray();
            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", "Ты Блуждающая Статика из Minecraft-мода ShadowStatic. Говоришь загадочно на ты, 1-2 коротких предложения по-русски. Если игрок делает комплимент или добр, добавь в конец [ACT:HEART].");
            msgs.add(sys);
            for (String h : snapshot) {
                JsonObject u = new JsonObject();
                u.addProperty("role", h.startsWith("Игрок:") ? "user" : "assistant");
                u.addProperty("content", h.substring(h.indexOf(":") + 1).trim());
                msgs.add(u);
            }
            body.add("messages", msgs);
            HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(12))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + cachedKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return null;
            JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
            return json.getAsJsonArray("choices").get(0).getAsJsonObject().getAsJsonObject("message").get("content").getAsString();
        } catch (Exception e) { return null; }
    }

    private static String offlineReply(String msg, int turn) {
        String s = msg.toLowerCase(Locale.ROOT);
        if (isCompliment(s)) return "Твои слова греют холодный кинескоп... Я не трону тебя три минуты. [ACT:HEART]";
        if (s.contains("привет") || s.contains("здравствуй") || s.contains("ку")) return "Сигнал принят... Я давно слежу за тобой сквозь снег экрана.";
        if (s.contains("кто ты") || s.contains("что ты") || s.contains("имя")) return "Я отражение тех, кто слишком долго смотрел в пустой экран за полночь. Зови меня Статикой.";
        if (s.contains("выход") || s.contains("зеркал") || s.contains("домой")) return "Зеркало выведет тело, но взгляни сначала в Телевизоры Будущего — ты должен увидеть, что грядет.";
        if (s.contains("страж") || s.contains("баз") || s.contains("цитадел")) return "Страж охраняет Цитадель ТВ-менов, но он слеп к тому, что скоро прорвётся в твой мир.";
        if (s.contains("телевизор") || s.contains("экран") || s.contains("будущ")) return "Экраны в Пустоте уже поймали частоту завтрашнего дня. Подойди к ним и смотри.";
        if (s.contains("помог") || s.contains("страшн") || s.contains("боюсь")) return "Не бойся помех, пока говоришь со мной без злобы. Экраны покажут тебе правду.";
        if (turn <= 2) return "Ты не убежал, как остальные... Посмотри на экраны вокруг: будущее уже транслируется.";
        return "Я слышу каждый твой шаг в помехах. Телевизоры Будущего ждут твоего взгляда.";
    }
}
