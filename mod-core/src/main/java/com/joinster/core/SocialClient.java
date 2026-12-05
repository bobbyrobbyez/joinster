package com.joinster.core;

import com.google.gson.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import javax.net.ssl.SSLContext;
import java.net.URI;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class SocialClient {
    private static final Gson GSON = new Gson();
    private WebSocketClient ws;
    private Consumer<JsonObject> eventListener;

    public String loggedInUserId = null, loggedInUsername = null, lastStatusMessage = "Not logged in", localModInfo = "";
    public int activeLanPort = -1;
    public volatile String toastText = "";
    public volatile long toastExpireMs = 0;
    public volatile String activePartyId = null, activePartyName = "", pendingPartyInviteId = null, pendingPartyInviteFrom = null, pendingPartyInviteName = null;
    public final List<String> partyMembers = new CopyOnWriteArrayList<>(), partyChatHistory = new CopyOnWriteArrayList<>();
    public void showToast(String msg) { this.lastStatusMessage = msg; this.toastText = msg; this.toastExpireMs = System.currentTimeMillis() + 4500; }
    public final List<FriendEntry> friends = new CopyOnWriteArrayList<>();
    public final List<String> globalChatHistory = new CopyOnWriteArrayList<>();
    public final Map<String, List<String>> dmHistory = new ConcurrentHashMap<>();
    public void connect(String serverUrl, Consumer<JsonObject> onPacketReceived) {
        this.eventListener = onPacketReceived;
        try {
            if (ws != null) try { ws.close(); } catch (Exception ignored) {}
            ws = new WebSocketClient(new URI(serverUrl), Map.of("User-Agent", "Joinster-Mod/1.0")) {
                @Override
                public void onOpen(ServerHandshake h) {
                    lastStatusMessage = "Connected! Please Login or Register.";
                    new Thread(() -> {
                        while (isOpen()) { try { Thread.sleep(20000); sendPacket("PING", new JsonObject()); } catch (Exception ignored) {} }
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
                    new Thread(() -> { try { Thread.sleep(3000); SocialClient.this.connect(serverUrl, eventListener); } catch (Exception ignored) {} }, "Joinster-Reconnect").start();
                }
                @Override
                public void onError(Exception ex) { lastStatusMessage = "Connection error: " + ex.getMessage(); }
            };
            if (serverUrl.startsWith("wss://")) ws.setSocketFactory(SSLContext.getDefault().getSocketFactory());
            ws.connect();
        } catch (Exception e) { lastStatusMessage = "Invalid server URL."; }
    }

    private void handleInternalState(JsonObject json) {
        String type = json.get("type").getAsString();
        JsonObject p = json.has("payload") && json.get("payload").isJsonObject() ? json.getAsJsonObject("payload") : new JsonObject();
        switch (type) {
            case "AUTH_SUCCESS" -> {
                loggedInUserId = p.get("userId").getAsString();
                loggedInUsername = p.get("username").getAsString();
                lastStatusMessage = "Logged in as " + loggedInUsername;
                if (!localModInfo.isEmpty()) sendModInfo(localModInfo);
                refreshFriends();
            }
            case "AUTH_ERROR", "TOAST_ERROR", "TOAST_INFO" -> { if (p.has("message")) showToast(p.get("message").getAsString()); }
            case "PARTY_UPDATE" -> { activePartyId = p.get("partyId").getAsString(); activePartyName = p.get("name").getAsString(); partyMembers.clear(); for (var e : p.getAsJsonArray("members")) partyMembers.add(e.getAsString()); showToast("Party: " + activePartyName); }
            case "PARTY_INVITE" -> { pendingPartyInviteId = p.get("partyId").getAsString(); pendingPartyInviteFrom = p.get("fromName").getAsString(); pendingPartyInviteName = p.get("partyName").getAsString(); showToast(pendingPartyInviteFrom + " invited you to party!"); }
            case "PARTY_CHAT" -> { partyChatHistory.add("[" + p.get("fromName").getAsString() + "] " + p.get("content").getAsString()); if (partyChatHistory.size() > 60) partyChatHistory.remove(0); }
            case "FRIENDS_LIST" -> {
                friends.clear();
                for (JsonElement el : p.getAsJsonArray("friends")) friends.add(GSON.fromJson(el, FriendEntry.class));
            }
            case "FRIEND_REQUEST_RECEIVED" -> { lastStatusMessage = "Friend request from " + p.get("fromName").getAsString() + "!"; refreshFriends(); }
            case "CHAT_MESSAGE" -> {
                String ch = p.has("channel") ? p.get("channel").getAsString() : "DM";
                String line = p.get("fromName").getAsString() + ": " + p.get("content").getAsString();
                if ("GLOBAL".equals(ch)) globalChatHistory.add(line);
                else {
                    String fromId = p.get("fromId").getAsString();
                    String peerId = fromId.equals(loggedInUserId) ? p.get("toId").getAsString() : fromId;
                    dmHistory.computeIfAbsent(peerId, k -> new CopyOnWriteArrayList<>()).add(line);
                }
            }
            case "USER_STATS" -> lastStatusMessage = p.get("username").getAsString() + " | Playtime: " + p.get("playtime_minutes").getAsInt() + "m | Worlds: " + p.get("worlds_hosted").getAsInt();
        }
    }

    public void sendPacket(String type, JsonObject payload) {
        if (ws != null && ws.isOpen()) {
            JsonObject root = new JsonObject(); root.addProperty("type", type); root.add("payload", payload); ws.send(GSON.toJson(root));
        } else lastStatusMessage = "Not connected to backend server!";
    }
    public void sendModInfo(String info) { this.localModInfo = info; JsonObject o = new JsonObject(); o.addProperty("modInfo", info); sendPacket("UPDATE_MOD_INFO", o); }
    public void login(String u, String p, boolean reg) { JsonObject o = new JsonObject(); o.addProperty("username", u); o.addProperty("password", p); o.addProperty("register", reg); sendPacket("AUTH_LOGIN", o); }
    public void refreshFriends() { sendPacket("GET_FRIENDS", new JsonObject()); }
    public void partyAction(String act, String k, String v) { JsonObject o = new JsonObject(); o.addProperty("action", act); if (k != null) o.addProperty(k, v); sendPacket("PARTY_ACTION", o); }
    public void friendAction(String action, String target, boolean byName) { JsonObject o = new JsonObject(); o.addProperty("action", action); if (byName) o.addProperty("targetUsername", target); else o.addProperty("targetUserId", target); sendPacket("FRIEND_ACTION", o); refreshFriends(); }
    public void sendChatMessage(String targetUserId, String channel, String content) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", targetUserId); o.addProperty("channel", channel); o.addProperty("content", content); sendPacket("SEND_CHAT", o); }
    public void setAllowJoiningInWorld(boolean allow, String worldName, String privacy) { JsonObject o = new JsonObject(); o.addProperty("status", allow ? "IN_WORLD" : "ONLINE"); o.addProperty("allowJoiningInWorld", allow); o.addProperty("worldName", worldName); o.addProperty("worldPrivacy", privacy); sendPacket("UPDATE_WORLD_STATUS", o); }
    public void inviteFriend(String id) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); sendPacket("INVITE_FRIEND", o); }
    public void requestStats(String id) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); sendPacket("GET_STATS", o); }
    public void reportUser(String id, String reason, String ev) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); o.addProperty("reason", reason); o.addProperty("evidence", ev); sendPacket("REPORT_USER", o); }
}
