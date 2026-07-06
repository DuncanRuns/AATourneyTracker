package me.duncanruns.aatourneytracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

public class Message {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    public static final Message WATCHER_MESSAGE = new Message(Message.Type.WATCHER, null);
    public static final Message CLEAR_RUN_DATA_MESSAGE = new Message(Type.CLEAR_RUN_DATA, null);
    public Type type;
    public JsonObject data;

    public Message(Type type, JsonObject data) {
        this.type = type;
        this.data = data;
    }

    @Override
    public String toString() {
        return GSON.toJson(this);
    }

    public enum Type {
        WATCHER,
        CLEAR_RUN_DATA,
        UPDATE_RUN_DATA,
        FORGET,
    }

}
