package com.joinster.core;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.util.Map;
import javax.net.ssl.SSLContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public class SocialClient {
    private static final Gson GSON = new Gson();
    private WebSocketClient ws;
    private Consumer<JsonObject> eventListener;

    public String loggedInUserId = null;
    public String loggedInUsername = null;
    public String lastStatusMessage = "Not logged in";
    public final List<FriendEntry> friends = new CopyOnWriteArrayList<>();
    public final List<String> chatHistory = new CopyOnWriteArrayList<>();

    public void connect(String serverUrl, Consumer<JsonObject> onPacketReceived) {
        this.eventListener = onPacketReceived;
        try {
            ws = new WebSocketClient(new URI(serverUrl), Map.of("User-Agent", "Joinster-Mod/1.0")) {
                @Override
                public void onOpen(ServerHandshake h) {
                    lastStatusMessage = "Connected! Please Login or Register.";
                    new Thread(() -> {
                        while (isOpen()) {
                            try { Thread.sleep(20000); sendPacket("PING", new JsonObject()); } catch (Exception ignored) {}
                        }
                    }, "Joinster-KeepAlive").start();
                }

                @Override
                public void onMessage(String m) {
                    JsonObject json = GSON.fromJson(m, JsonObject.class);
                    handleInternalState(json);
                    if (eventListener != null) eventListener.accept(json);
                }

                @Override
                public void onClose(int c, String r, boolean rem) {
                    lastStatusMessage = "Waking server, reconnecting... (" + c + ")";
                    new Thread(() -> {
                        try { Thread.sleep(3000); SocialClient.this.connect(serverUrl, eventListener); } catch (Exception ignored) {}
                    }, "Joinster-Reconnect").start();
                }

                @Override
                public void onError(Exception ex) {
                    lastStatusMessage = "Connection error: " + ex.getMessage();
                }
            };
            if (serverUrl.startsWith("wss://")) {
                SSLContext ssl = SSLContext.getDefault();
                ws.setSocketFactory(ssl.getSocketFactory());
            }
            ws.connect();
        } catch (Exception e) {
            lastStatusMessage = "Invalid server URL.";
        }
    }

    private void handleInternalState(JsonObject json) {
        String type = json.get("type").getAsString();
        JsonObject p = json.has("payload") && json.get("payload").isJsonObject()
                ? json.getAsJsonObject("payload") : new JsonObject();

        switch (type) {
            case "AUTH_SUCCESS" -> {
                loggedInUserId = p.get("userId").getAsString();
                loggedInUsername = p.get("username").getAsString();
                lastStatusMessage = "Logged in as " + loggedInUsername;
                refreshFriends();
            }
            case "AUTH_ERROR", "TOAST_ERROR", "TOAST_INFO" -> {
                if (p.has("message")) lastStatusMessage = p.get("message").getAsString();
            }
            case "FRIENDS_LIST" -> {
                friends.clear();
                JsonArray arr = p.getAsJsonArray("friends");
                for (JsonElement el : arr) {
                    friends.add(GSON.fromJson(el, FriendEntry.class));
                }
            }
            case "FRIEND_REQUEST_RECEIVED" -> {
                lastStatusMessage = "Friend request from " + p.get("fromName").getAsString() + "!";
                refreshFriends();
            }
            case "CHAT_MESSAGE" -> {
                chatHistory.add(p.get("fromName").getAsString() + ": " + p.get("content").getAsString());
            }
            case "USER_STATS" -> {
                lastStatusMessage = p.get("username").getAsString()
                        + " | Playtime: " + p.get("playtime_minutes").getAsInt()
                        + "m | Worlds Hosted: " + p.get("worlds_hosted").getAsInt();
            }
        }
    }

    public void sendPacket(String type, JsonObject payload) {
        if (ws != null && ws.isOpen()) {
            JsonObject root = new JsonObject();
            root.addProperty("type", type);
            root.add("payload", payload);
            ws.send(GSON.toJson(root));
        } else {
            lastStatusMessage = "Not connected to backend server!";
        }
    }

    public void login(String username, String password, boolean register) {
        JsonObject p = new JsonObject();
        p.addProperty("username", username);
        p.addProperty("password", password);
        p.addProperty("register", register);
        sendPacket("AUTH_LOGIN", p);
    }

    public void refreshFriends() {
        sendPacket("GET_FRIENDS", new JsonObject());
    }

    public void friendAction(String action, String target, boolean byName) {
        JsonObject p = new JsonObject();
        p.addProperty("action", action);
        if (byName) p.addProperty("targetUsername", target);
        else p.addProperty("targetUserId", target);
        sendPacket("FRIEND_ACTION", p);
        refreshFriends();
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
