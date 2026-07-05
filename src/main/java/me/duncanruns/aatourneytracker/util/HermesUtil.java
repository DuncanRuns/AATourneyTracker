package me.duncanruns.aatourneytracker.util;

import com.google.gson.JsonObject;

import java.nio.file.Path;
import java.nio.file.Paths;

public final class HermesUtil {
    private HermesUtil() {
    }

    public static Path getInstancePath(JsonObject instanceInfo) {
        return Paths.get(instanceInfo.get("game_dir").getAsString()).normalize().toAbsolutePath();
    }
}
