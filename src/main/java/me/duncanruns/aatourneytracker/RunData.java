package me.duncanruns.aatourneytracker;

import com.google.gson.*;

import java.util.*;

public class RunData {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final JsonObject VALID_GENERATOR_OPTIONS = GSON.fromJson("{\"bonus_chest\":false,\"dimensions\":{\"minecraft:overworld\":{\"type\":\"minecraft:overworld\",\"generator\":{\"biome_source\":{\"large_biomes\":false,\"type\":\"minecraft:vanilla_layered\"},\"settings\":\"minecraft:overworld\",\"type\":\"minecraft:noise\"}},\"minecraft:the_nether\":{\"type\":\"minecraft:the_nether\",\"generator\":{\"biome_source\":{\"preset\":\"minecraft:nether\",\"type\":\"minecraft:multi_noise\"},\"settings\":\"minecraft:nether\",\"type\":\"minecraft:noise\"}},\"minecraft:the_end\":{\"type\":\"minecraft:the_end\",\"generator\":{\"biome_source\":{\"type\":\"minecraft:the_end\"},\"settings\":\"minecraft:end\",\"type\":\"minecraft:noise\"}}},\"generate_features\":true}", JsonObject.class);
    private static final JsonObject VALID_GAME_INFOS = GSON.fromJson("{\"cheats_allowed\":false,\"open_to_lan\":false,\"default_gamemode\":\"survival\",\"data_packs\":[\"vanilla\"],\"enabled_data_packs\":[\"vanilla\"],\"non_default_game_rules\":{}}", JsonObject.class);

    public Map<String, Advancement> advancements = new HashMap<>();
    public Map<String, Statistic> stats = new HashMap<>();
    public Set<Problem> problems = new HashSet<>();
    public String playerName = null;
    public boolean initialized = false;
    private boolean otherDirty = false;


    private static final Set<String> USEFUL_ENTRY_TYPES = new HashSet<>(Arrays.asList(
            "advancement",
            "stat",
            "initialize",
            "game_info"
    ));

    public static boolean isUsefulEntry(PlayLogEntry entry) {
        if ("advancement".equals(entry.type)) {
            return (entry.data.has("display")
                    && !isNull(entry.data.get("display")));
        }
        return USEFUL_ENTRY_TYPES.contains(entry.type);
    }

    private static boolean isNull(Object value) {
        return value == null || value == JsonNull.INSTANCE;
    }

    public void update(PlayLogEntry entry) {
        if ("initialize".equals(entry.type)) {
            // e.g. {"time":1783169263884,"type":"initialize","data":{"hermes_version":"0.12.4+MC1.16.1","mc_version":"1.16.1","generator_options":{"bonus_chest":false,"dimensions":{"minecraft:overworld":{"type":"minecraft:overworld","generator":{"biome_source":{"large_biomes":false,"type":"minecraft:vanilla_layered"},"settings":"minecraft:overworld","type":"minecraft:noise"}},"minecraft:the_nether":{"type":"minecraft:the_nether","generator":{"biome_source":{"preset":"minecraft:nether","type":"minecraft:multi_noise"},"settings":"minecraft:nether","type":"minecraft:noise"}},"minecraft:the_end":{"type":"minecraft:the_end","generator":{"biome_source":{"type":"minecraft:the_end"},"settings":"minecraft:end","type":"minecraft:noise"}}},"generate_features":true},"entered_seed":"","world_time":0},"speedrunigt":{"rta":0,"igt":0,"retime":0}}

            if (!Objects.equals(entry.data.get("generator_options"), VALID_GENERATOR_OPTIONS)) {
                if (addProblem(Problem.INVALID_WORLD)) otherDirty = true;
                return;
            }

            if (!initialized) {
                if (!entry.data.has("entered_seed") || !entry.data.get("entered_seed").getAsString().isEmpty() || entry.data.get("world_time").getAsInt() != 0) {
                    addProblem(Problem.INVALID_WORLD);
                } else {
                    initialized = true;
                    otherDirty = true;
                }
            }
        } else if ("advancement".equals(entry.type)) {
            // e.g. {"time":1783172407584,"type":"advancement","data":{"player":{"name":"DuncanRuns","uuid":"e9cfbd14-803e-4c05-aab4-6cb84633993c"},"id":"minecraft:adventure/adventuring_time","criterion_name":"minecraft:plains","completed":false,"display":{"hidden":false,"announce_to_chat":true,"show_toast":true}},"speedrunigt":{"rta":0,"igt":0,"retime":0}}
            String id = entry.data.get("id").getAsString();
            Advancement advancement = advancements.computeIfAbsent(id, _id -> new Advancement());
            advancement.criterions.add(entry.data.get("criterion_name").getAsString());
            advancement.completed = entry.data.get("completed").getAsBoolean();
            advancement.srigt = entry.speedrunigt;
            advancement.dirty = true;
            String player = entry.data.get("player").getAsJsonObject().get("name").getAsString();
            if (!Objects.equals(player, playerName)) {
                playerName = player;
                otherDirty = true;
            }
        } else if ("stat".equals(entry.type)) {
            // e.g. {"time":1783173098144,"type":"stat","data":{"player":{"name":"DuncanRuns","uuid":"e9cfbd14-803e-4c05-aab4-6cb84633993c"},"stat":"minecraft.used:minecraft.water_bucket","value":1,"diff":1},"speedrunigt":{"rta":690456,"igt":21503,"retime":21453}}
            Statistic stat = stats.computeIfAbsent(entry.data.get("stat").getAsString(), s -> new Statistic());
            stat.dirty = true;
            stat.value = entry.data.get("value").getAsInt();
        } else if ("game_info".equals(entry.type)) {
            for (String key : entry.data.keySet()) {
                if ("difficulty".equals(key)) {
                    if (entry.data.get(key).getAsString().equals("peaceful")) {
                        addProblem(Problem.CHEATS);
                    }
                } else if ("players".equals(key)) {
                    JsonArray players = entry.data.get(key).getAsJsonArray();
                    if (players.size() > 1) {
                        addProblem(Problem.CHEATS);
                        otherDirty = true;
                        return;
                    }
                    for (JsonElement player : players) {
                        if (!"survival".equals(player.getAsJsonObject().get("gamemode").getAsString())) {
                            addProblem(Problem.CHEATS);
                            otherDirty = true;
                        }
                    }
                } else if (VALID_GAME_INFOS.has(key) && !Objects.equals(entry.data.get(key), VALID_GAME_INFOS.get(key))) {
                    addProblem(Problem.CHEATS);
                    otherDirty = true;
                }
            }
        }
    }

    private boolean addProblem(Problem problem) {
        if (problems.add(problem)) {
            otherDirty = true;
            return true;
        }
        return false;
    }

    @Override
    public String toString() {
        return "RunData{" +
                "problems=" + problems +
                ", advancements=" + advancements +
                ", stats=" + stats +
                ", initialized=" + initialized +
                '}';
    }

    public void markAllDirty() {
        otherDirty = true;
        advancements.forEach((s, advancement) -> advancement.dirty = true);
        stats.forEach((s, stat) -> stat.dirty = true);
    }

    public JsonObject takeDirty() {
        JsonObject out = new JsonObject();
        if (otherDirty) {
            out.addProperty("initialized", initialized);
            out.add("problems", GSON.toJsonTree(problems));
            if (playerName != null) out.addProperty("playerName", playerName);
            otherDirty = false;
        }
        JsonObject advancementsOut = new JsonObject();
        advancements.forEach((s, advancement) -> {
            if (advancement.dirty) {
                JsonElement advancementJ = GSON.toJsonTree(advancement);
                advancementJ.getAsJsonObject().remove("dirty");
                advancementsOut.add(s, advancementJ);
                advancement.dirty = false;
            }
        });

        JsonObject statsOut = new JsonObject();
        stats.forEach((s, stat) -> {
            if (stat.dirty) {
                JsonElement statJ = GSON.toJsonTree(stat);
                statJ.getAsJsonObject().remove("dirty");
                statsOut.add(s, statJ);
                stat.dirty = false;
            }
        });
        if (advancementsOut.size() > 0)
            out.add("advancements", advancementsOut);
        if (statsOut.size() > 0)
            out.add("stats", statsOut);
        return out;
    }

    public void updateWithDirty(JsonObject dirty) {
        if (dirty.has("playerName")) {
            playerName = dirty.get("playerName").getAsString();
        }
        if (dirty.has("initialized")) {
            initialized = dirty.get("initialized").getAsBoolean();
        }
        if (dirty.has("problems")) {
            for (JsonElement jsonElement : dirty.get("problems").getAsJsonArray()) {
                problems.add(GSON.fromJson(jsonElement, Problem.class));
            }
        }
        if (dirty.has("advancements")) {
            dirty.get("advancements").getAsJsonObject().entrySet().forEach(e ->
                    advancements.put(e.getKey(), GSON.fromJson(e.getValue(), Advancement.class))
            );
        }
        if (dirty.has("stats")) {
            dirty.get("stats").getAsJsonObject().entrySet().forEach(e ->
                    stats.put(e.getKey(), GSON.fromJson(e.getValue(), Statistic.class))
            );
        }
    }

    public enum Problem {
        INVALID_WORLD("The world was created incorrectly!"),
        CHEATS("The world has cheats, creative mode, open to lan, peaceful, or datapacks enabled"),
        ;

        final String message;

        Problem(String message) {
            this.message = message;
        }
    }

    public static class Advancement {
        List<String> criterions = new ArrayList<>();
        boolean completed = false;
        JsonObject srigt = new JsonObject();
        boolean dirty = false;

        @Override
        public String toString() {
            return "Advancement{" +
                    "criterions=" + criterions +
                    ", completed=" + completed +
                    ", srigt=" + srigt +
                    '}';
        }
    }

    public static class Statistic {
        int value = 0;
        boolean dirty = false;

        @Override
        public String toString() {
            return Integer.toString(value);
        }
    }

    public static class PlayLogEntry {
        public String type;
        public JsonObject data;
        public JsonObject speedrunigt;

        @Override
        public String toString() {
            return "PlayLogEntry{" +
                    "type='" + type + '\'' +
                    ", data=" + data +
                    '}';
        }
    }
}
