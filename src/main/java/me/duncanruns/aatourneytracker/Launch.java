package me.duncanruns.aatourneytracker;

import me.duncanruns.aatourneytracker.client.AATourneyTrackerClient;
import me.duncanruns.aatourneytracker.server.AATourneyTrackerServer;
import me.duncanruns.aatourneytracker.watcher.AATourneyTrackerWatcher;

import java.util.Arrays;

public class Launch {
    public static void main(String[] args) {
        if (Arrays.stream(args).anyMatch("server"::equalsIgnoreCase)) {
            AATourneyTrackerServer.main(args);
        } else if (Arrays.stream(args).anyMatch("watcher"::equalsIgnoreCase)) {
            AATourneyTrackerWatcher.main(args);
        } else {
            AATourneyTrackerClient.main(args);
        }
    }
}
