package me.duncanruns.aatourneytracker.server;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import me.duncanruns.aatourneytracker.Board;
import me.duncanruns.aatourneytracker.Message;
import me.duncanruns.aatourneytracker.RunData;
import me.duncanruns.aatourneytracker.util.ArgUtil;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

import java.net.InetSocketAddress;
import java.util.*;

public class AATourneyTrackerServer extends WebSocketServer {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final List<WebSocket> watchers = new ArrayList<>();
    private final Map<WebSocket, RunData> runDataMap = new HashMap<>();
    private final Board board = new Board();

    public AATourneyTrackerServer(int port) {
        super(new InetSocketAddress(port));
        setReuseAddr(true);
        setDaemon(false);
    }

    public static void main(String[] args) {
        int port = Integer.parseInt(ArgUtil.getArg(args, "port", "80"));
        AATourneyTrackerServer server = new AATourneyTrackerServer(port);
        System.out.println("Starting AATourney Tracker Server on port " + port);
        System.out.println("Use command `exit` to stop");
        server.start();
        createInputThread(server).start();
    }

    private static Thread createInputThread(AATourneyTrackerServer server) {
        Thread inputThread = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);
            while (true) {
                String line = scanner.nextLine();
                if (line.equals("exit")) {
                    break;
                } else if (line.startsWith("forget ")) {
                    if (server.board.forget(line.substring("forget ".length()))) {
                        System.out.println("Player forgetten successfully");
                    }
                } else {
                    System.out.println("Unknown command, type `exit` to stop");
                }
            }
            try {
                System.out.println("Stopping (timeout 15 seconds)");
                server.stop(15000, "Server closing");
                System.out.println("Stopped");
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        });
        inputThread.setDaemon(true);
        return inputThread;
    }

    private static String getHashString(Object o) {
        return Integer.toHexString(o.hashCode());
    }

    private void updateRunData(WebSocket conn, JsonObject data) {
        if (data == null) return;
        RunData runData = runDataMap.computeIfAbsent(conn, w -> {
            System.out.println("Created run data for " + getHashString(conn));
            return new RunData();
        });
        runData.updateWithDirty(data);
        updateBoard();
    }

    private void updateBoard() {
        JsonObject update = board.update(runDataMap.values());
        if (update.size() > 0) {
//            board.writeFiles();
            watchers.forEach(c -> c.send(update.toString()));
        }
    }

    @Override
    public synchronized void onOpen(WebSocket conn, ClientHandshake handshake) {
        System.out.println("Connection opened (" + getHashString(conn) + ")");
    }

    @Override
    public synchronized void onClose(WebSocket conn, int code, String reason, boolean remote) {
        System.out.println("Connection closed (" + getHashString(conn) + ") (code: " + code + ") (reason: " + reason + ")");
        watchers.remove(conn);
        runDataMap.remove(conn);
    }

    @Override
    public synchronized void onMessage(WebSocket conn, String str) {
        Message m;
        try {
            m = GSON.fromJson(str, Message.class);
            if (m.type == null) throw new IllegalStateException();
        } catch (Exception e) {
            conn.close(1002, "Invalid message");
            return;
        }
        switch (m.type) {
            case WATCHER:
                System.out.println(getHashString(conn) + " is a watcher");
                conn.send(board.getAll().toString());
                watchers.add(conn);
                break;
            case CLEAR_RUN_DATA:
                System.out.println("Clearing run data for " + getHashString(conn));
                runDataMap.remove(conn);
                break;
            case UPDATE_RUN_DATA:
                updateRunData(conn, m.data);
                break;
            case FORGET:
                if (m.data.has("playerName") && m.data.get("playerName").isJsonPrimitive()) {
                    board.forget(m.data.get("playerName").getAsString());
                }
                break;
        }
    }

    @Override
    public synchronized void onError(WebSocket conn, Exception ex) {
    }

    @Override
    public synchronized void onStart() {
        System.out.println("Server Started");
    }
}
