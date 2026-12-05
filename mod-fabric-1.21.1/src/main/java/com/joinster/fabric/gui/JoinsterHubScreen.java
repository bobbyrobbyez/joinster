package com.joinster.fabric.gui;

import com.joinster.core.FriendEntry;
import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.files.PackAndModManager;
import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.*;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.widget.*;
import net.minecraft.client.network.*;
import net.minecraft.text.Text;
import net.minecraft.util.*;
import java.io.File;
import java.util.List;

public class JoinsterHubScreen extends Screen {
    private final Screen parent;
    private String activeTab = "FRIENDS", chatChannel = "GLOBAL", selectedFriendId = null, selectedFriendName = "None", selectedModel = "default";
    private TextFieldWidget inputField1, inputField2;
    private boolean allowJoiningInWorld = false;
    private File selectedSkinFile = null;
    private int tutorialStep = 0;
    private boolean wasLoggedIn = false;

    public JoinsterHubScreen(Screen parent) { super(Text.literal("Joinster Social Hub")); this.parent = parent; }

    @Override
    protected void init() {
        int sx = 16, cx = 140;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Close [R-Shift]"), b -> { if (this.client != null) this.client.setScreen(parent); }).dimensions(sx, this.height - 30, 110, 20).build());
        if (JoinsterClientMod.SOCIAL.loggedInUserId == null) {
            TextFieldWidget urlBox = new TextFieldWidget(this.textRenderer, cx, 42, 175, 18, Text.literal("URL"));
            urlBox.setMaxLength(200); urlBox.setText(JoinsterClientMod.backendUrl); this.addDrawableChild(urlBox);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Connect"), b -> {
                JoinsterClientMod.backendUrl = urlBox.getText().trim().replace("https://", "wss://").replace("http://", "ws://");
                JoinsterClientMod.connectToBackend(JoinsterClientMod.backendUrl);
            }).dimensions(cx + 180, 42, 60, 18).build());
            inputField1 = new TextFieldWidget(this.textRenderer, cx, 66, 160, 20, Text.literal("User")); inputField1.setPlaceholder(Text.literal("Choose Joinster Username")); this.addDrawableChild(inputField1);
            inputField2 = new TextFieldWidget(this.textRenderer, cx, 94, 160, 20, Text.literal("Pass")); inputField2.setPlaceholder(Text.literal("Password")); this.addDrawableChild(inputField2);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Login"), b -> JoinsterClientMod.SOCIAL.login(inputField1.getText(), inputField2.getText(), false)).dimensions(cx, 122, 76, 20).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("New Account"), b -> JoinsterClientMod.SOCIAL.login(inputField1.getText(), inputField2.getText(), true)).dimensions(cx + 84, 122, 86, 20).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh Screen"), b -> this.clearAndInit()).dimensions(cx, 150, 170, 20).build());
            return;
        }
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Friends & Worlds"), b -> switchTab("FRIENDS")).dimensions(sx, 34, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Chat (Global/DM)"), b -> switchTab("CHAT")).dimensions(sx, 55, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Skin Wardrobe"), b -> switchTab("SKINS")).dimensions(sx, 76, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Packs & Mods"), b -> switchTab("FILES")).dimensions(sx, 97, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Server /login"), b -> switchTab("VAULT")).dimensions(sx, 118, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Host World"), b -> switchTab("HOST")).dimensions(sx, 139, 110, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Beginner Guide"), b -> switchTab("GUIDE")).dimensions(sx, 160, 110, 18).build());

        if (JoinsterClientMod.VOICE.incomingFromId != null) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Answer " + JoinsterClientMod.VOICE.incomingFromName), b -> { JoinsterClientMod.VOICE.acceptIncomingCall(); this.clearAndInit(); }).dimensions(cx, 32, 130, 16).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Decline"), b -> { JoinsterClientMod.VOICE.endCall(); this.clearAndInit(); }).dimensions(cx + 134, 32, 55, 16).build());
        } else if (JoinsterClientMod.VOICE.activePeerId != null) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal(JoinsterClientMod.VOICE.muted ? "Unmute" : "Mute"), b -> { JoinsterClientMod.VOICE.muted = !JoinsterClientMod.VOICE.muted; this.clearAndInit(); }).dimensions(cx, 32, 55, 16).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal(JoinsterClientMod.VOICE.deafened ? "Undeafen" : "Deafen"), b -> { JoinsterClientMod.VOICE.deafened = !JoinsterClientMod.VOICE.deafened; this.clearAndInit(); }).dimensions(cx + 58, 32, 65, 16).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Hang Up"), b -> { JoinsterClientMod.VOICE.endCall(); this.clearAndInit(); }).dimensions(cx + 126, 32, 60, 16).build());
        }

        int topY = (JoinsterClientMod.VOICE.incomingFromId != null || JoinsterClientMod.VOICE.activePeerId != null) ? 52 : 34;
        if ("FRIENDS".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, topY, 135, 18, Text.literal("User")); inputField1.setPlaceholder(Text.literal("Type friend name...")); this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Add"), b -> { JoinsterClientMod.SOCIAL.friendAction("REQUEST", inputField1.getText(), true); inputField1.setText(""); }).dimensions(cx + 139, topY, 38, 18).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> { JoinsterClientMod.SOCIAL.refreshFriends(); this.clearAndInit(); }).dimensions(cx + 181, topY, 52, 18).build());
            int ry = topY + 24;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("PENDING_INCOMING".equals(f.relationStatus)) {
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Accept"), b -> { JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.userId, false); this.clearAndInit(); }).dimensions(cx + 110, ry, 50, 16).build());
                } else {
                    int bx = cx + 80;
                    if (f.allowJoiningInWorld) { this.addDrawableChild(ButtonWidget.builder(Text.literal("Join"), b -> joinFriendWorld(f)).dimensions(bx, ry, 28, 16).build()); bx += 30; }
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Call"), b -> { JoinsterClientMod.VOICE.startCall(f.userId, f.username); this.clearAndInit(); }).dimensions(bx, ry, 28, 16).build()); bx += 30;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Mods"), b -> JoinsterClientMod.SOCIAL.lastStatusMessage = f.username + ": " + (f.modInfo != null && !f.modInfo.isEmpty() ? f.modInfo : "Unknown")).dimensions(bx, ry, 30, 16).build()); bx += 32;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("DM"), b -> { selectedFriendId = f.userId; selectedFriendName = f.username; chatChannel = "DM"; switchTab("CHAT"); }).dimensions(bx, ry, 22, 16).build()); bx += 24;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Send"), b -> { selectedFriendId = f.userId; selectedFriendName = f.username; switchTab("FILES"); }).dimensions(bx, ry, 28, 16).build()); bx += 30;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Inv"), b -> JoinsterClientMod.SOCIAL.inviteFriend(f.userId)).dimensions(bx, ry, 22, 16).build()); bx += 24;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal(f.notifyOnline ? "Bell*" : "Bell"), b -> { JoinsterClientMod.SOCIAL.friendAction("TOGGLE_NOTIFY", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 28, 16).build()); bx += 30;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Unf"), b -> { JoinsterClientMod.SOCIAL.friendAction("UNFRIEND", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 22, 16).build()); bx += 24;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Blk"), b -> { JoinsterClientMod.SOCIAL.friendAction("BLOCK", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 22, 16).build()); bx += 24;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Rpt"), b -> JoinsterClientMod.SOCIAL.reportUser(f.userId, "Report", "")).dimensions(bx, ry, 22, 16).build());
                }
                ry += 21;
            }
        } else if ("CHAT".equals(activeTab)) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Global Chat"), b -> { chatChannel = "GLOBAL"; this.clearAndInit(); }).dimensions(cx, topY, 80, 18).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("DM: " + selectedFriendName), b -> { chatChannel = "DM"; this.clearAndInit(); }).dimensions(cx + 84, topY, 120, 18).build());
            inputField1 = new TextFieldWidget(this.textRenderer, cx, this.height - 32, 210, 20, Text.literal("Msg"));
            inputField1.setPlaceholder(Text.literal("GLOBAL".equals(chatChannel) ? "Message everyone online..." : "Private DM to " + selectedFriendName + "..."));
            this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Send"), b -> {
                if ("GLOBAL".equals(chatChannel) || selectedFriendId != null) { JoinsterClientMod.SOCIAL.sendChatMessage(selectedFriendId, chatChannel, inputField1.getText()); inputField1.setText(""); }
            }).dimensions(cx + 216, this.height - 32, 55, 20).build());
        } else if ("SKINS".equals(activeTab)) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Open Skins Folder"), b -> Util.getOperatingSystem().open(SkinManager.getSkinsDir().toFile())).dimensions(cx, topY, 118, 18).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Arms: " + ("slim".equals(selectedModel) ? "Slim (Alex)" : "Classic (Steve)")), b -> { selectedModel = "slim".equals(selectedModel) ? "default" : "slim"; this.clearAndInit(); }).dimensions(cx + 122, topY, 124, 18).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> this.clearAndInit()).dimensions(cx + 250, topY, 52, 18).build());
            int sy = topY + 24;
            for (File f : SkinManager.listLocalSkins()) {
                this.addDrawableChild(ButtonWidget.builder(Text.literal((f.equals(selectedSkinFile) ? "> " : "") + f.getName()), b -> { selectedSkinFile = f; SkinManager.applyAndUploadLocalSkin(f, selectedModel); this.clearAndInit(); }).dimensions(cx, sy, 180, 18).build());
                if ((sy += 21) > this.height - 40) break;
            }
        } else if ("FILES".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, topY, 195, 18, Text.literal("ModURL"));
            inputField1.setMaxLength(300); inputField1.setPlaceholder(Text.literal("Direct .jar mod URL to install...")); this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Download"), b -> { PackAndModManager.downloadModFromUrl(inputField1.getText()); inputField1.setText(""); }).dimensions(cx + 199, topY, 60, 18).build());
            if (PackAndModManager.restartRequired && this.client != null) {
                this.addDrawableChild(ButtonWidget.builder(Text.literal("Restart Required! Click to Quit Game"), b -> this.client.scheduleStop()).dimensions(cx, topY + 22, 259, 18).build());
            }
            int fy = topY + (PackAndModManager.restartRequired ? 44 : 24);
            for (File p : PackAndModManager.listFiles(PackAndModManager.getPacksDir(), ".zip")) {
                this.addDrawableChild(ButtonWidget.builder(Text.literal("[Pack] " + p.getName() + " -> " + selectedFriendName), b -> { if (selectedFriendId != null) PackAndModManager.sendFileToFriend(selectedFriendId, "PACK", p); else JoinsterClientMod.SOCIAL.lastStatusMessage = "Click 'Send' next to a friend first!"; }).dimensions(cx, fy, 259, 16).build());
                if ((fy += 19) > this.height - 40) break;
            }
            for (File m : PackAndModManager.listFiles(PackAndModManager.getModsDir(), ".jar")) {
                if (fy > this.height - 40) break;
                this.addDrawableChild(ButtonWidget.builder(Text.literal("[Mod] " + m.getName() + " -> " + selectedFriendName), b -> { if (selectedFriendId != null) PackAndModManager.sendFileToFriend(selectedFriendId, "MOD", m); else JoinsterClientMod.SOCIAL.lastStatusMessage = "Click 'Send' next to a friend first!"; }).dimensions(cx, fy, 259, 16).build());
                fy += 19;
            }
        } else if ("VAULT".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, topY + 14, 160, 20, Text.literal("IP")); inputField1.setPlaceholder(Text.literal("e.g. play.pika-network.net")); this.addDrawableChild(inputField1);
            inputField2 = new TextFieldWidget(this.textRenderer, cx, topY + 42, 160, 20, Text.literal("Pass")); inputField2.setPlaceholder(Text.literal("Your /login password")); this.addDrawableChild(inputField2);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Save Auto-Login"), b -> { try { JoinsterClientMod.VAULT.savePassword(inputField1.getText(), inputField2.getText(), true); inputField2.setText(""); JoinsterClientMod.SOCIAL.lastStatusMessage = "Saved encrypted /login!"; } catch (Exception e) { e.printStackTrace(); } }).dimensions(cx, topY + 70, 160, 20).build());
        } else if ("HOST".equals(activeTab)) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Allow Friends to Join: " + (allowJoiningInWorld ? "ON" : "OFF")), b -> { allowJoiningInWorld = !allowJoiningInWorld; JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(allowJoiningInWorld, "Joinster World", "FRIENDS"); this.clearAndInit(); }).dimensions(cx, topY + 14, 180, 20).build());
        } else if ("GUIDE".equals(activeTab)) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("< Prev"), b -> { tutorialStep = Math.max(0, tutorialStep - 1); this.clearAndInit(); }).dimensions(cx, this.height - 32, 70, 20).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Next >"), b -> { tutorialStep = Math.min(4, tutorialStep + 1); this.clearAndInit(); }).dimensions(cx + 76, this.height - 32, 70, 20).build());
        }
    }
    private void drawSkinPaperdoll(DrawContext ctx, Identifier tex, int x, int y, boolean slim) {
        int armW = slim ? 6 : 8;
        ctx.fill(x - 10, y - 6, x + 58, y + 86, 0x66000000);
        ctx.drawTexture(tex, x + 16, y, 16, 16, 8, 8, 8, 8, 64, 64);
        ctx.drawTexture(tex, x + 16, y, 16, 16, 40, 8, 8, 8, 64, 64);
        ctx.drawTexture(tex, x + 16, y + 16, 16, 24, 20, 20, 8, 12, 64, 64);
        ctx.drawTexture(tex, x + 16 - armW, y + 16, armW, 24, 44, 20, slim ? 3 : 4, 12, 64, 64);
        ctx.drawTexture(tex, x + 32, y + 16, armW, 24, 36, 52, slim ? 3 : 4, 12, 64, 64);
        ctx.drawTexture(tex, x + 16, y + 40, 8, 24, 4, 20, 4, 12, 64, 64);
        ctx.drawTexture(tex, x + 24, y + 40, 8, 24, 20, 52, 4, 12, 64, 64);
    }

    private void joinFriendWorld(FriendEntry friend) {
        try {
            int port = JoinsterClientMod.TUNNEL.startGuestLocalProxy(friend.userId);
            String addr = "127.0.0.1:" + port;
            if (this.client != null) ConnectScreen.connect(this, this.client, ServerAddress.parse(addr), new ServerInfo(friend.username, addr, ServerInfo.ServerType.OTHER), false, null);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void switchTab(String tab) { this.activeTab = tab; this.clearAndInit(); }

    @Override
    public void tick() { super.tick(); boolean now = JoinsterClientMod.SOCIAL.loggedInUserId != null; if (now != wasLoggedIn) { wasLoggedIn = now; this.clearAndInit(); } }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        this.renderBackground(ctx, mx, my, delta);
        ctx.fill(10, 10, 132, this.height - 10, 0xCC141418);
        ctx.fill(134, 10, this.width - 10, this.height - 10, 0xAA1E1E24);
        ctx.drawTextWithShadow(this.textRenderer, "\u00a7b\u00a7lJOINSTER", 22, 18, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "\u00a7e" + JoinsterClientMod.SOCIAL.lastStatusMessage, 144, 16, 0xFFFFFF);
        int topY = (JoinsterClientMod.VOICE.incomingFromId != null || JoinsterClientMod.VOICE.activePeerId != null) ? 52 : 34;
        if (JoinsterClientMod.SOCIAL.loggedInUserId != null && "FRIENDS".equals(activeTab)) {
            int ry = topY + 28;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                String tag = "PENDING_INCOMING".equals(f.relationStatus) ? "\u00a76[Req] " : ("IN_WORLD".equals(f.presenceStatus) ? "\u00a7a\u25cf " : ("ONLINE".equals(f.presenceStatus) ? "\u00a72\u25cf " : "\u00a77\u25cf "));
                ctx.drawTextWithShadow(this.textRenderer, tag + "\u00a7f" + f.username, 142, ry, 0xFFFFFF);
                ry += 21;
            }
        } else if ("CHAT".equals(activeTab)) {
            List<String> lines = "GLOBAL".equals(chatChannel) ? JoinsterClientMod.SOCIAL.globalChatHistory : (selectedFriendId == null ? List.of("Click 'DM' next to a friend first!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int cy = topY + 24;
            for (String line : lines) { ctx.drawTextWithShadow(this.textRenderer, "\u00a7f" + line, 144, cy, 0xFFFFFF); cy += 12; }
        } else if ("SKINS".equals(activeTab)) {
            if (SkinManager.listLocalSkins().isEmpty()) ctx.drawTextWithShadow(this.textRenderer, "\u00a77Put 64x64 .png skins into joinster_skins folder!", 142, topY + 28, 0xFFFFFF);
            if (SkinManager.localPreviewId != null) { drawSkinPaperdoll(ctx, SkinManager.localPreviewId, this.width - 82, topY + 32, "slim".equals(selectedModel)); ctx.drawTextWithShadow(this.textRenderer, "\u00a7aActive Skin", this.width - 88, topY + 106, 0xFFFFFF); }
        } else if ("GUIDE".equals(activeTab)) {
            String[][] steps = {
                {"Step 1/5: Add Friends & Chat", "Go to 'Friends & Worlds', type a friend's Joinster name, and click Add.", "Use Global Chat to talk to everyone, or click 'DM' for private messages!"},
                {"Step 2/5: Play LAN Worlds Over Internet", "Host: Open any Singleplayer world -> Esc -> Open to LAN (no port forwarding!).", "Guest: Click 'Join' next to your friend. Click 'Mods' first to check their setup!"},
                {"Step 3/5: Bedrock-Style Skin Wardrobe", "Open 'Skin Wardrobe' -> 'Open Skins Folder' and drop any 64x64 .png skin.", "Choose Classic or Slim arms and click the skin to sync it for all friends!"},
                {"Step 4/5: Send Texture Packs & Mods", "Click 'Send' next to a friend, then pick a .zip pack or .jar mod in 'Packs & Mods'.", "Packs auto-apply! Downloaded mods prompt you to restart Minecraft safely."},
                {"Step 5/5: Voice Calls & Cracked Servers", "Click 'Call' next to any online friend for instant in-game voice chat.", "Use 'Server /login' (e.g. play.pika-network.net) to auto-login on cracked servers!"}
            };
            ctx.drawTextWithShadow(this.textRenderer, "\u00a7b\u00a7l" + steps[tutorialStep][0], 144, topY + 10, 0xFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, "\u00a7f" + steps[tutorialStep][1], 144, topY + 30, 0xFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, "\u00a77" + steps[tutorialStep][2], 144, topY + 46, 0xFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, "\u00a7eTip: Press Right Shift anytime in-game to open Joinster!", 144, topY + 72, 0xFFFFFF);
        }
        super.render(ctx, mx, my, delta);
    }
}
