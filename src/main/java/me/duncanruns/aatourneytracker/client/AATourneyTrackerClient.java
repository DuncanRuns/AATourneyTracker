package me.duncanruns.aatourneytracker.client;

import com.formdev.flatlaf.FlatDarkLaf;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import me.duncanruns.aatourneytracker.Message;
import me.duncanruns.aatourneytracker.RunData;
import me.duncanruns.aatourneytracker.client.gui.AATourneyTrackerGUI;
import me.duncanruns.aatourneytracker.util.ArgUtil;
import me.duncanruns.aatourneytracker.util.HermesUtil;
import me.duncanruns.hermes.rot.Rotator;
import me.duncanruns.kerykeion.Kerykeion;
import me.duncanruns.kerykeion.KerykeionUtil;
import me.duncanruns.kerykeion.listeners.HermesRestrictedPlayLogListener;
import me.duncanruns.kerykeion.listeners.HermesWorldLogListener;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AATourneyTrackerClient implements HermesRestrictedPlayLogListener, HermesWorldLogListener {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final AATourneyTrackerClient INSTANCE = new AATourneyTrackerClient();
    public static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> new Thread(r, "AATourneyTrackerClient"));
    public static final String VERSION = Optional.ofNullable(AATourneyTrackerClient.class.getPackage().getImplementationVersion()).orElse("DEV");
    private static boolean nogui;

    private Connection connection = null;

    private final Map<Path, RunData> runDataMap = new HashMap<>();

    private boolean hasSentData = false;

    public static void main(String[] args) {
        nogui = Arrays.stream(args).anyMatch("nogui"::equalsIgnoreCase);

        if (nogui) {
            String address = ArgUtil.getArg(args, "address", () -> new RuntimeException("Address must be entered via an argument such as `address:wss://example.com`"));
            if (!INSTANCE.connectInternal(address)) {
                throw new RuntimeException("Could not connect to server");
            }
        } else if (ArgUtil.getArg(args, "address").map(INSTANCE::connectInternal).map(b -> !b).orElse(false)) {
            throw new RuntimeException("Could not connect to server");
        }

        Kerykeion.addListener(INSTANCE, 1, EXECUTOR);
        Kerykeion.start();

        if (!nogui) {
            FlatDarkLaf.setup();
            AATourneyTrackerGUI.getInstance().setVisible(true);
            AATourneyTrackerGUI.getInstance().setDisconnected(null);
        }
    }

    public static void stop() {
        EXECUTOR.execute(INSTANCE::stopInternal);
    }

    public static void disconnect() {
        EXECUTOR.execute(INSTANCE::disconnectInternal);
    }

    public static void connect(String address) {
        EXECUTOR.execute(() -> INSTANCE.connectInternal(address));
    }

    private boolean shouldSendData() {
        return runDataMap.size() == 1 && connection != null && connection.isOpen();
    }

    private void stopInternal() {
        EXECUTOR.shutdown();
        disconnectInternal();
        Kerykeion.stop();
    }

    private void disconnectInternal() {
        if (connection != null) {
            connection.expectingDisconnection = true;
            connection.close();
            connection = null;
        }
        if (!nogui) {
            AATourneyTrackerGUI.getInstance().setDisconnected(null);
        }
    }

    private boolean connectInternal(String address) {
        if (connection != null) return false;
        URI serverUri;
        try {
            serverUri = URI.create(address);
        } catch (Exception e) {
            AATourneyTrackerGUI.getInstance().setDisconnected("Invalid Address");
            return false;
        }
        connection = new Connection(serverUri);
        boolean success;
        try {
            success = connection.connectBlocking();
        } catch (InterruptedException e) {
            success = false;
        }
        return success;
    }


    @Override
    public void onLivePlayLogEntry(JsonObject instanceInfo, Path worldPath, byte[] lineBytes) {
        int lineLength = lineBytes[lineBytes.length - 1] == '\n' ? lineBytes.length - 1 : lineBytes.length;
        Rotator.ROT_HERMES.rotateAndHalfReverse(lineBytes, lineLength);
        String s = new String(lineBytes, StandardCharsets.UTF_8).trim();
        RunData.PlayLogEntry entry = GSON.fromJson(s, RunData.PlayLogEntry.class);
        worldPath = worldPath.normalize().toAbsolutePath();
        if (runDataMap.containsKey(worldPath) && RunData.isUsefulEntry(entry)) {
            runDataMap.get(worldPath).update(entry);
            checkSend();
        }
    }

    private void checkSend() {
        if (shouldSendData()) {
            RunData runData = runDataMap.entrySet().stream().findAny().orElseThrow(() -> new IllegalStateException("shouldSendData(), but no map")).getValue();
            if (!hasSentData) {
                runData.markAllDirty();
            }
            JsonObject toSend = runData.takeDirty();
            if (toSend.size() > 0) {
                send(new Message(Message.Type.UPDATE_RUN_DATA, toSend));
            }
            hasSentData = true;
        } else {
            if (hasSentData) {
                send(Message.CLEAR_RUN_DATA_MESSAGE);
            }
            hasSentData = false;
        }
    }

    private void send(Message message) {
        if (connection != null && connection.isOpen()) {
            connection.send(message.toString());
        }
    }

    @Override
    public void onWorldLogEntry(JsonObject instanceInfo, JsonObject entryJ, boolean isNew) {
        WorldLogEntry entry = GSON.fromJson(entryJ, WorldLogEntry.class);
        String type = entry.type;
        if ("entering".equals(type)) {
            runDataMap.put(entry.getPath(instanceInfo), new RunData());
        } else if ("leave".equals(type)) {
            runDataMap.remove(entry.getPath(instanceInfo));
        }
        checkSend();
    }

    // {"world":{"relative":true,"path":"saves/New World (16)"},"type":"leave","time":1783169267685}
    private static class WorldLogEntry {
        JsonObject world;
        String type;

        public Path getPath(Path instancePath) {
            return KerykeionUtil.resolveGameDirRelativePath(instancePath, world).normalize().toAbsolutePath();
        }

        public Path getPath(JsonObject instanceInfo) {
            return getPath(HermesUtil.getInstancePath(instanceInfo));
        }
    }

    private class Connection extends WebSocketClient {
        private boolean expectingDisconnection = false;

        public Connection(URI serverUri) {
            super(serverUri);
        }

        @Override
        public void onMessage(String message) {
        }

        @Override
        public void onClose(int code, String reason, boolean remote) {
            if (expectingDisconnection) return;
            EXECUTOR.execute(() -> {
                connection = null;
                if (!nogui) {
                    AATourneyTrackerGUI.getInstance().setDisconnected(reason + " (code: " + code + ")");
                }
                checkSend();
            });
        }

        @Override
        public void onOpen(ServerHandshake handshakedata) {
            if (!nogui) {
                AATourneyTrackerGUI.getInstance().setConnected();
            }
            EXECUTOR.execute(AATourneyTrackerClient.this::checkSend);
        }

        @Override
        public void onError(Exception ex) {
        }
    }
}
