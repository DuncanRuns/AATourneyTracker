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

import java.net.URI;
import java.util.Scanner;

public class AATourneyTrackerWatcher extends WebSocketClient {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    public AATourneyTrackerWatcher(URI serverUri) {
        super(serverUri);
    }

    private final Board board = new Board();

    public static void main(String[] args) {
        String address = ArgUtil.getArg(args, "address", () -> new RuntimeException("Address must be entered via an argument such as `address:wss://example.com`"));
        AATourneyTrackerWatcher watcher = new AATourneyTrackerWatcher(URI.create(address));
        System.out.println("Connecting...");
        try {
            if (!watcher.connectBlocking()) {
                throw new RuntimeException("Could not connect to server!");
            }
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }


        Thread inputThread = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);
            while (true) {
                if (scanner.nextLine().equals("exit")) break;
                else System.out.println("Unknown command, type `exit` to stop");
            }
            watcher.close(CloseFrame.NORMAL, "goodbye");
        });
        inputThread.setDaemon(true);
        inputThread.start();
    }

    @Override
    public void onOpen(ServerHandshake handshakedata) {
        this.send(Message.WATCHER_MESSAGE.toString());
        System.out.println("Connected");
    }

    @Override
    public void onMessage(String message) {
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
