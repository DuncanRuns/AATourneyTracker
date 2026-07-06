package me.duncanruns.aatourneytracker.watcher;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import me.duncanruns.aatourneytracker.Board;
import me.duncanruns.aatourneytracker.Message;
import me.duncanruns.aatourneytracker.util.ArgUtil;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.framing.CloseFrame;
import org.java_websocket.handshake.ServerHandshake;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

public class AATourneyTrackerWatcher extends WebSocketClient {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private final Board board = new Board();

    public AATourneyTrackerWatcher(URI serverUri) {
        super(serverUri);
    }

    public static void main(String[] args) {
        String address = ArgUtil.getArg(args, "address", () -> new RuntimeException("Address must be entered via an argument such as `address:wss://example.com`"));
        AATourneyTrackerWatcher watcher = new AATourneyTrackerWatcher(URI.create(address));
        watcher.tryLoadReplacementsFile();

        System.out.println("Connecting...");
        try {
            if (!watcher.connectBlocking()) {
                throw new RuntimeException("Could not connect to server!");
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        createInputThread(watcher).start();
    }

    private static Thread createInputThread(AATourneyTrackerWatcher watcher) {
        Thread inputThread = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);
            while (true) {
                String line = scanner.nextLine();
                if (line.equals("exit")) {
                    break;
                } else if (line.startsWith("forget ")) {
                    System.out.println("Asking server to forget player...");
                    watcher.sendForget(line.substring("forget ".length()));
                } else {
                    System.out.println("Unknown command, type `exit` to stop");
                }
            }
            watcher.close(CloseFrame.NORMAL, "goodbye");
        });
        inputThread.setDaemon(true);
        return inputThread;
    }

    private void tryLoadReplacementsFile() {
        try {
            loadReplacementsFile();
        } catch (IOException e) {
            System.out.println("Failed to load replacements file!");
            throw new RuntimeException(e);
        }
    }

    private void loadReplacementsFile() throws IOException {
        Path replacementsFilePath = Paths.get("./replacements.json");
        if (!Files.exists(replacementsFilePath)) return;
        JsonObject json = GSON.fromJson(new String(Files.readAllBytes(replacementsFilePath), StandardCharsets.UTF_8), JsonObject.class);
        json.entrySet().forEach(e -> board.addReplacement(e.getKey(), e.getValue().getAsString()));
    }

    private synchronized void sendForget(String playerName) {
        JsonObject data = new JsonObject();
        data.addProperty("playerName", playerName);
        send(new Message(Message.Type.FORGET, data).toString());
    }

    @Override
    public synchronized void onOpen(ServerHandshake handshakedata) {
        this.send(Message.WATCHER_MESSAGE.toString());
        System.out.println("Connected");
    }

    @Override
    public synchronized void onMessage(String message) {
        System.out.println(message);
        board.update(GSON.fromJson(message, JsonObject.class));
        board.writeFiles();
    }

    @Override
    public void onClose(int code, String reason, boolean remote) {
        System.out.println("Disconnected (code: " + code + ") (reason: " + reason + ")");
    }

    @Override
    public void onError(Exception ex) {
        System.out.println("An error occurred.");
        ex.printStackTrace();
    }
}
