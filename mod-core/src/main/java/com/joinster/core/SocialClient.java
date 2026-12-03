package com.joinster.core;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import java.net.URI;
import java.util.function.Consumer;

public class SocialClient {
    private static final Gson GSON = new Gson();
    private WebSocketClient ws;
    private Consumer<JsonObject> eventListener;

    public void connect(String serverUrl, Consumer<JsonObject> onPacketReceived) {
        this.eventListener = onPacketReceived;
        try {
            ws = new WebSocketClient(new URI(serverUrl)) {
                @Override public void onOpen(ServerHandshake h) { System.out.println("[Joinster] Connected!"); }
                @Override public void onMessage(String m) {
                    if (eventListener != null) eventListener.accept(GSON.fromJson(m, JsonObject.class));
                }
                @Override public void onClose(int c, String r, boolean rem) {}
                @Override public void onError(Exception ex) { ex.printStackTrace(); }
            };
            ws.connect();
        } catch (Exception e) { e.printStackTrace(); }
    }

    public void sendPacket(String type, JsonObject payload) {
        if (ws != null && ws.isOpen()) {
            JsonObject root = new JsonObject();
            root.addProperty("type", type);
            root.add("payload", payload);
            ws.send(GSON.toJson(root));
        }
    }

    public void login(String username, String password, boolean register) {
        JsonObject p = new JsonObject();
        p.addProperty("username", username);
        p.addProperty("password", password);
        p.addProperty("register", register);
        sendPacket("AUTH_LOGIN", p);
    }

    public void friendAction(String action, String target, boolean byName) {
        JsonObject p = new JsonObject();
        p.addProperty("action", action);
        if (byName) p.addProperty("targetUsername", target);
        else p.addProperty("targetUserId", target);
        sendPacket("FRIEND_ACTION", p);
    }

    public void sendChatMessage(String targetUserId, String content) {
        JsonObject p = new JsonObject();
        p.addProperty("targetUserId", targetUserId);
        p.addProperty("content", content);
        sendPacket("SEND_CHAT", p);
    }

    public void setAllowJoiningInWorld(boolean allow, String worldName, String privacy) {
        JsonObject p = new JsonObject();
        p.addProperty("status", allow ? "IN_WORLD" : "ONLINE");
        p.addProperty("allowJoiningInWorld", allow);
        p.addProperty("worldName", worldName);
        p.addProperty("worldPrivacy", privacy);
        sendPacket("UPDATE_WORLD_STATUS", p);
    }

    public void inviteFriend(String targetUserId) {
        JsonObject p = new JsonObject();
        p.addProperty("targetUserId", targetUserId);
        sendPacket("INVITE_FRIEND", p);
    }

    public void requestStats(String targetUserId) {
        JsonObject p = new JsonObject();
        p.addProperty("targetUserId", targetUserId);
        sendPacket("GET_STATS", p);
    }

    public void reportUser(String targetUserId, String reason, String evidence) {
        JsonObject p = new JsonObject();
        p.addProperty("targetUserId", targetUserId);
        p.addProperty("reason", reason);
        p.addProperty("evidence", evidence);
        sendPacket("REPORT_USER", p);
    }
}
