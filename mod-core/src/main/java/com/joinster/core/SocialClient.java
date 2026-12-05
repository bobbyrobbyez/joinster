package com.joinster.core;

import com.google.gson.*;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import javax.net.ssl.SSLContext;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

public class SocialClient {
    private static final Gson GSON = new Gson();
    private WebSocketClient ws;
    private Consumer<JsonObject> eventListener;
    public Path sessionFile = null;
    public String savedUser = "", savedPass = "", loggedInUserId = null, loggedInUsername = null, lastStatusMessage = "Connecting...", localModInfo = "";
    public String presenceMode = "ONLINE", worldPrivacy = "FRIENDS";
    public int activeLanPort = -1;
    public volatile boolean dirty = false;
    public volatile String toastText = "", activePartyId = null, activePartyName = "", partyLeaderId = null, pendingPartyInviteId = null, pendingPartyInviteFrom = null, warpHostId = null, warpHostName = null;
    public volatile long toastExpireMs = 0;
    public final List<String> partyMembers = new CopyOnWriteArrayList<>(), partyReady = new CopyOnWriteArrayList<>(), partyChatHistory = new CopyOnWriteArrayList<>(), globalChatHistory = new CopyOnWriteArrayList<>();
    public final List<FriendEntry> friends = new CopyOnWriteArrayList<>(), publicWorlds = new CopyOnWriteArrayList<>();
    public final Map<String, List<String>> dmHistory = new ConcurrentHashMap<>();
    public volatile JsonObject viewedProfile = null;
    public void showToast(String msg) { this.lastStatusMessage = msg; this.toastText = msg; this.toastExpireMs = System.currentTimeMillis() + 5000; this.dirty = true; }
    public void initSessionFile(Path file) { this.sessionFile = file; try { if (Files.exists(file)) { JsonObject o = GSON.fromJson(Files.readString(file), JsonObject.class); savedUser = o.get("u").getAsString(); savedPass = o.get("p").getAsString(); } } catch (Exception ignored) {} }
    private void saveSession(String u, String p) { savedUser = u; savedPass = p; if (sessionFile != null) try { JsonObject o = new JsonObject(); o.addProperty("u", u); o.addProperty("p", p); Files.writeString(sessionFile, GSON.toJson(o)); } catch (Exception ignored) {} }
    public void logout() { loggedInUserId = null; loggedInUsername = null; savedPass = ""; if (sessionFile != null) try { Files.deleteIfExists(sessionFile); } catch (Exception ignored) {} dirty = true; }

    public void connect(String serverUrl, Consumer<JsonObject> onPacketReceived) {
        this.eventListener = onPacketReceived;
        try {
            if (ws != null) try { ws.close(); } catch (Exception ignored) {}
            ws = new WebSocketClient(new URI(serverUrl), Map.of("User-Agent", "Joinster-Mod/1.0")) {
                @Override public void onOpen(ServerHandshake h) {
                    lastStatusMessage = "Connected!";
                    if (!savedUser.isEmpty() && !savedPass.isEmpty()) login(savedUser, savedPass, false, true);
                    new Thread(() -> { while (isOpen()) { try { Thread.sleep(20000); sendPacket("PING", new JsonObject()); } catch (Exception ignored) {} } }, "Joinster-KeepAlive").start();
                }
                @Override public void onMessage(String m) { JsonObject json = GSON.fromJson(m, JsonObject.class); handleInternalState(json); if (eventListener != null) eventListener.accept(json); }
                @Override public void onClose(int c, String r, boolean rem) { lastStatusMessage = "Reconnecting..."; new Thread(() -> { try { Thread.sleep(3000); SocialClient.this.connect(serverUrl, eventListener); } catch (Exception ignored) {} }, "Joinster-Reconnect").start(); }
                @Override public void onError(Exception ex) { lastStatusMessage = "Error: " + ex.getMessage(); }
            };
            if (serverUrl.startsWith("wss://")) ws.setSocketFactory(SSLContext.getDefault().getSocketFactory());
            ws.connect();
        } catch (Exception e) { lastStatusMessage = "Invalid URL"; }
    }
    private void handleInternalState(JsonObject json) {
        String type = json.get("type").getAsString();
        JsonObject p = json.has("payload") && json.get("payload").isJsonObject() ? json.getAsJsonObject("payload") : new JsonObject();
        switch (type) {
            case "AUTH_SUCCESS" -> { loggedInUserId = p.get("userId").getAsString(); loggedInUsername = p.get("username").getAsString(); saveSession(savedUser, savedPass); showToast("Logged in as " + loggedInUsername); if (!localModInfo.isEmpty()) sendModInfo(localModInfo); refreshFriends(); requestProfile(loggedInUsername); JsonObject sk = new JsonObject(); sk.addProperty("username", loggedInUsername); sendPacket("GET_SKIN", sk); sendPacket("GET_CAPE", sk); }
            case "AUTH_ERROR", "TOAST_ERROR", "TOAST_INFO" -> { if (p.has("message")) { String m = p.get("message").getAsString(); if (m.contains("Invalid")) savedPass = ""; showToast(m); } }
            case "PARTY_UPDATE" -> { activePartyId = p.get("partyId").getAsString(); activePartyName = p.get("name").getAsString(); partyLeaderId = p.get("leaderId").getAsString(); partyMembers.clear(); for (var e : p.getAsJsonArray("members")) partyMembers.add(e.getAsString()); partyReady.clear(); if (p.has("ready")) for (var e : p.getAsJsonArray("ready")) partyReady.add(e.getAsString()); dirty = true; }
            case "PARTY_LEFT" -> { activePartyId = null; partyMembers.clear(); partyReady.clear(); showToast("Left party"); }
            case "PARTY_INVITE" -> { pendingPartyInviteId = p.get("partyId").getAsString(); pendingPartyInviteFrom = p.get("fromName").getAsString(); showToast(pendingPartyInviteFrom + " invited you to party!"); }
            case "PARTY_READY_PROMPT" -> showToast("Ready Check by " + p.get("leaderName").getAsString() + "! Click Ready!");
            case "PARTY_WARP" -> { warpHostId = p.get("hostUserId").getAsString(); warpHostName = p.get("hostName").getAsString(); showToast("Party Warp: " + warpHostName + " entered a world!"); }
            case "PARTY_CHAT" -> { partyChatHistory.add("[" + p.get("fromName").getAsString() + "] " + p.get("content").getAsString()); if (partyChatHistory.size() > 80) partyChatHistory.remove(0); dirty = true; }
            case "FRIENDS_LIST" -> { friends.clear(); for (JsonElement el : p.getAsJsonArray("friends")) friends.add(GSON.fromJson(el, FriendEntry.class)); dirty = true; }
            case "PUBLIC_WORLDS" -> { publicWorlds.clear(); for (JsonElement el : p.getAsJsonArray("worlds")) publicWorlds.add(GSON.fromJson(el, FriendEntry.class)); dirty = true; }
            case "FRIEND_REQUEST_RECEIVED" -> { showToast("Friend request from " + p.get("fromName").getAsString() + "!"); refreshFriends(); }
            case "PROFILE_DATA" -> { viewedProfile = p; dirty = true; }
            case "CHAT_MESSAGE" -> { String ch = p.has("channel") ? p.get("channel").getAsString() : "DM"; String line = p.get("fromName").getAsString() + ": " + p.get("content").getAsString(); if ("GLOBAL".equals(ch)) globalChatHistory.add(line); else { String fromId = p.get("fromId").getAsString(); String peerId = fromId.equals(loggedInUserId) ? p.get("toId").getAsString() : fromId; dmHistory.computeIfAbsent(peerId, k -> new CopyOnWriteArrayList<>()).add(line); } dirty = true; }
        }
    }
    public void sendPacket(String type, JsonObject payload) { if (ws != null && ws.isOpen()) { JsonObject r = new JsonObject(); r.addProperty("type", type); r.add("payload", payload); ws.send(GSON.toJson(r)); } else lastStatusMessage = "Connecting to server..."; }
    public void login(String u, String p, boolean reg) { login(u, p, reg, false); }
    public void login(String u, String p, boolean reg, boolean autoRestore) { savedUser = u.trim(); savedPass = p; JsonObject o = new JsonObject(); o.addProperty("username", savedUser); o.addProperty("password", p); o.addProperty("register", reg); o.addProperty("autoRestore", autoRestore); sendPacket("AUTH_LOGIN", o); }
    public void sendModInfo(String info) { this.localModInfo = info; JsonObject o = new JsonObject(); o.addProperty("modInfo", info); sendPacket("UPDATE_MOD_INFO", o); }
    public void refreshFriends() { sendPacket("GET_FRIENDS", new JsonObject()); }
    public void partyAction(String act, String k, String v) { JsonObject o = new JsonObject(); o.addProperty("action", act); if (k != null) o.addProperty(k, v); sendPacket("PARTY_ACTION", o); }
    public void friendAction(String action, String target, boolean byName) { JsonObject o = new JsonObject(); o.addProperty("action", action); if (byName) o.addProperty("targetUsername", target); else o.addProperty("targetUserId", target); sendPacket("FRIEND_ACTION", o); }
    public void sendChatMessage(String targetUserId, String channel, String content) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", targetUserId); o.addProperty("channel", channel); o.addProperty("content", content); sendPacket("SEND_CHAT", o); }
    public void setAllowJoiningInWorld(boolean allow, String worldName, String privacy) { this.worldPrivacy = privacy; JsonObject o = new JsonObject(); o.addProperty("status", allow ? "IN_WORLD" : presenceMode); o.addProperty("allowJoiningInWorld", allow); o.addProperty("worldName", worldName); o.addProperty("worldPrivacy", privacy); sendPacket("UPDATE_WORLD_STATUS", o); }
    public void requestProfile(String username) { JsonObject o = new JsonObject(); o.addProperty("username", username); sendPacket("GET_PROFILE", o); }
    public void updateProfile(String bio, String status, String bannerData) { if (status != null) this.presenceMode = status; JsonObject o = new JsonObject(); if (bio != null) o.addProperty("bio", bio); if (status != null) o.addProperty("status", status); if (bannerData != null) o.addProperty("bannerData", bannerData); sendPacket("UPDATE_PROFILE", o); }
    public void inviteFriend(String id) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); sendPacket("INVITE_FRIEND", o); }
    public void requestStats(String id) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); sendPacket("GET_STATS", o); }
    public void reportUser(String id, String reason, String ev) { JsonObject o = new JsonObject(); o.addProperty("targetUserId", id); o.addProperty("reason", reason); o.addProperty("evidence", ev); sendPacket("REPORT_USER", o); }
}
