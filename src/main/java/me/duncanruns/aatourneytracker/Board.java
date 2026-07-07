package me.duncanruns.aatourneytracker;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class Board {
    private static final Gson GSON = new Gson();
    public Map<String, String> columns = new HashMap<>();
    private final Map<String, RunData> permanentPlayerMemory = new HashMap<>();

    private final Map<String, String> replacements = new HashMap<>();

    public synchronized void update(JsonObject jsonObject) {
        jsonObject.entrySet().forEach(e -> columns.put(e.getKey(), e.getValue().getAsString()));
    }

    public synchronized JsonObject update(Collection<RunData> inputRuns) {
        List<RunData> runs = inputRuns.stream().filter(rd -> rd.playerName != null).collect(Collectors.toList());
        runs.forEach(rd -> permanentPlayerMemory.put(rd.playerName, rd));
        Set<String> incomingPlayers = runs.stream().map(rd -> rd.playerName).collect(Collectors.toSet());
        permanentPlayerMemory.keySet().stream().filter(playerName -> !incomingPlayers.contains(playerName)).forEach(playerName -> runs.add(permanentPlayerMemory.get(playerName)));

        runs.sort(Comparator.comparingInt(Board::getCompletedAdvancements).reversed());
        JsonObject changes = new JsonObject();
        update(runs, rd -> rd.playerName, "player names", changes);
        update(runs, Board::getCompletedAdvancements, "total advancements", changes);
        update(runs, Board::getTotalBreeds, "total breeds", changes);
        update(runs, Board::getTotalMonstersKilled, "total monsters killed", changes);
        update(runs, Board::getTotalFoodsEaten, "total foods eaten", changes);
        update(runs, Board::getTotalCatsTamed, "total cats tamed", changes);
        update(runs, Board::getTotalBiomes, "total biomes explored", changes);
        update(runs, Board::getGoldBlockEstimate, "gold block estimates", changes);
        update(runs, Board::getShellsEstimate, "shells estimates", changes);
        update(runs, Board::getWitherSkeletonsKilled, "wither skeletons killed", changes);
        update(runs, Board::getLecternsPlaced, "lecterns placed", changes);
        update(runs, Board::getEndermitesKilled, "endermites killed", changes);
        update(runs, Board::getCreepersKilled, "creepers killed", changes);
        update(runs, Board::getDrownedsKilled, "drowneds killed", changes);
        update(runs, Board::getTrapdoorsPlaced, "trapdoors placed", changes);
        update(runs, Board::getDamageTaken, "damage taken", changes);
        update(runs, Board::getDeaths, "deaths", changes);
        update(runs, Board::getEnderChestsOpened, "ender chests opened", changes);
        update(runs, Board::getRaidsTriggered, "raids triggered", changes);
        update(runs, Board::getTnt, "tnt estimates", changes);
        update(runs, Board::getAncientDebris, "debris estimates", changes);
        update(runs, Board::getGoldBlocksPlaced, "gold blocks placed", changes);

        List<RunData> completedRuns = runs.stream().filter(r -> getCompletedAdvancements(r) >= 80)
                .sorted(Comparator.comparingInt(Board::getLatestAdvancementIGT).reversed()).collect(Collectors.toList());
        update(completedRuns, rd -> rd.playerName, "finished players", changes);
        update(completedRuns, rd -> displayIGT(getLatestAdvancementIGT(rd)), "finished players igt", changes);

        List<RunData> completedThunderlessRuns = runs.stream().filter(r -> getCompletedThunderlessAdvancements(r) >= 79)
                .sorted(Comparator.comparingInt(Board::getLatestThunderlessAdvancementIGT).reversed()).collect(Collectors.toList());
        update(completedThunderlessRuns, rd -> rd.playerName, "finished thunderless players", changes);
        update(completedThunderlessRuns, rd -> displayIGT(getLatestThunderlessAdvancementIGT(rd)), "finished thunderless players igt", changes);

        return changes;
    }

    private synchronized void update(List<RunData> runs, Function<RunData, Object> func, String columnName, JsonObject changes) {
        String newColumn = runs.stream()
                .map(func)
                .map(Object::toString)
                .collect(Collectors.joining("\n"));
        if (!Objects.equals(columns.get(columnName), newColumn)) {
            columns.put(columnName, newColumn);
            changes.addProperty(columnName, newColumn);
        }
    }

    private static int getGoldBlocksPlaced(RunData runData) {
        return getUsed(runData, "gold_block");
    }

    private static int getCompletedAdvancements(RunData runData) {
        return (int) (runData.advancements.values().stream()
                .filter(a -> a.completed)
                .count());
    }

    private static int getCompletedThunderlessAdvancements(RunData runData) {
        return (int) (runData.advancements.entrySet().stream()
                .filter(e -> !Objects.equals(e.getKey(), "minecraft:adventure/very_very_frightening"))
                .map(Map.Entry::getValue)
                .filter(a -> a.completed).count());
    }

    private static int getLatestAdvancementIGT(RunData runData) {
        return runData.advancements.values().stream()
                .filter(a -> a.completed)
                .filter(a -> a.srigt != null && a.srigt.has("igt"))
                .mapToInt(a -> a.srigt.get("igt").getAsInt())
                .max().orElse(Integer.MAX_VALUE);
    }

    private static int getLatestThunderlessAdvancementIGT(RunData runData) {
        return runData.advancements.entrySet().stream()
                .filter(e -> !Objects.equals(e.getKey(), "minecraft:adventure/very_very_frightening"))
                .map(Map.Entry::getValue)
                .filter(a -> a.completed)
                .filter(a -> a.srigt != null && a.srigt.has("igt"))
                .mapToInt(a -> a.srigt.get("igt").getAsInt())
                .max().orElse(Integer.MAX_VALUE);
    }

    private static String displayIGT(int igt) {
        int totalSeconds = igt / 1000;

        int hours = totalSeconds / 3600;
        int minutes = (totalSeconds % 3600) / 60;
        int seconds = totalSeconds % 60;

        return String.format("%d:%02d:%02d", hours, minutes, seconds);
    }

    private static int getTotalBreeds(RunData runData) {
        return getAdvancement(runData, "minecraft:husbandry/bred_all_animals").criterions.size();
    }

    private static int getTotalMonstersKilled(RunData runData) {
        return getAdvancement(runData, "minecraft:adventure/kill_all_mobs").criterions.size();
    }

    private static int getTotalFoodsEaten(RunData runData) {
        return getAdvancement(runData, "minecraft:husbandry/balanced_diet").criterions.size();
    }

    private static int getTotalCatsTamed(RunData runData) {
        return getAdvancement(runData, "minecraft:husbandry/complete_catalogue").criterions.size();
    }

    private static int getTotalBiomes(RunData runData) {
        return getAdvancement(runData, "minecraft:adventure/adventuring_time").criterions.size();
    }

    private static int getGoldBlockEstimate(RunData runData) {
        return getItemEstimate(runData, "gold_block")
                - ((int) Math.floor(getCrafted(runData, "gold_ingot") / 9d));
    }

    private static int getShellsEstimate(RunData runData) {
        return getPickedUp(runData, "nautilus_shell") - getDropped(runData, "nautilus_shell");
    }

    private static int getWitherSkeletonsKilled(RunData runData) {
        return getKills(runData, "wither_skeleton");
    }

    private static int getLecternsPlaced(RunData runData) {
        return getStat(runData, "minecraft.used:minecraft.lectern");
    }

    private static int getEndermitesKilled(RunData runData) {
        return getKills(runData, "endermite");
    }

    private static int getCreepersKilled(RunData runData) {
        return getKills(runData, "creeper");
    }

    private static int getDrownedsKilled(RunData runData) {
        return getKills(runData, "drowned");
    }

    private static int getTrapdoorsPlaced(RunData runData) {
        return getStat(runData, "minecraft.used:minecraft.oak_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.spruce_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.birch_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.jungle_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.acacia_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.dark_oak_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.crimson_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.warped_trapdoor")
                + getStat(runData, "minecraft.used:minecraft.iron_trapdoor");
    }

    private static float getDamageTaken(RunData runData) {
        return getStat(runData, "minecraft.custom:minecraft.damage_taken") / 10f;
    }

    private static int getDeaths(RunData runData) {
        return getStat(runData, "minecraft.custom:minecraft.deaths");
    }

    private static int getEnderChestsOpened(RunData runData) {
        return getStat(runData, "minecraft.custom:minecraft.open_enderchest");
    }

    private static int getRaidsTriggered(RunData runData) {
        return getStat(runData, "minecraft.custom:minecraft.raid_trigger");
    }

    private static int getTnt(RunData runData) {
        return getItemEstimate(runData, "tnt");
    }

    private static int getAncientDebris(RunData data) {
        return getItemEstimate(data, "ancient_debris");
    }

    private static int getKills(RunData runData, String enitityName) {
        return getStat(runData, "minecraft.killed:minecraft." + enitityName);
    }

    private static int getItemEstimate(RunData runData, String item) {
        return getPickedUp(runData, item)
                + getCrafted(runData, item)
                - getUsed(runData, item)
                - getDropped(runData, item);
    }

    private static int getDropped(RunData runData, String item) {
        return getStat(runData, "minecraft.dropped:minecraft." + item);
    }

    private static int getUsed(RunData runData, String item) {
        return getStat(runData, "minecraft.used:minecraft." + item);
    }

    private static int getPickedUp(RunData runData, String item) {
        return getStat(runData, "minecraft.picked_up:minecraft." + item);
    }

    private static int getCrafted(RunData runData, String item) {
        return getStat(runData, "minecraft.crafted:minecraft." + item);
    }

    private static int getStat(RunData runData, String stat) {
        return runData.stats.getOrDefault(stat, new RunData.Statistic()).value;
    }

    private static RunData.Advancement getAdvancement(RunData runData, String key) {
        return runData.advancements.getOrDefault(key, new RunData.Advancement());
    }

    public synchronized boolean forget(String playerName) {
        return permanentPlayerMemory.remove(playerName) != null;
    }

    public JsonObject getAll() {
        return GSON.toJsonTree(columns).getAsJsonObject();
    }

    public void addReplacement(String a, String b) {
        replacements.put(a, b);
    }

    private String applyReplacements(String contents) {
        for (Map.Entry<String, String> e : replacements.entrySet()) {
            contents = contents.replace(e.getKey(), e.getValue());
        }
        return contents;
    }

    public synchronized void writeFiles() {
        try {
            Files.createDirectories(Paths.get("out"));
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        columns.forEach((fileName, contents) -> {
            try (FileWriter fileWriter = new FileWriter("out/" + fileName + ".txt")) {
                fileWriter.write(applyReplacements(contents));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }
}
