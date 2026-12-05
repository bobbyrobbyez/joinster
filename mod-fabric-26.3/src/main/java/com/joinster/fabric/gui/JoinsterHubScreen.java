package com.joinster.fabric.gui;

import com.joinster.core.FriendEntry;
import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.files.PackAndModManager;
import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.util.List;

public class JoinsterHubScreen extends Screen {
    private final Screen parent;
    private String activeTab = "FRIENDS", chatChannel = "GLOBAL", selectedFriendId = null, selectedFriendName = "None", selectedModel = "default";
    private EditBox inputField1, inputField2;
    private boolean allowJoiningInWorld = false;
    private File selectedSkinFile = null;
    private int tutorialStep = 0;
    private boolean wasLoggedIn = false;

    public JoinsterHubScreen(Screen parent) { super(Component.literal("Joinster Social Hub")); this.parent = parent; }

    @Override
    protected void init() {
        int sx = 16, cx = 140;
        this.addRenderableWidget(Button.builder(Component.literal("Close [R-Shift]"), b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); }).bounds(sx, this.height - 30, 110, 20).build());
        if (JoinsterClientMod.SOCIAL.loggedInUserId == null) {
            EditBox urlBox = new EditBox(this.font, cx, 42, 175, 18, Component.literal("URL"));
            urlBox.setMaxLength(200); urlBox.setValue(JoinsterClientMod.backendUrl); this.addRenderableWidget(urlBox);
            this.addRenderableWidget(Button.builder(Component.literal("Connect"), b -> {
                JoinsterClientMod.backendUrl = urlBox.getValue().trim().replace("https://", "wss://").replace("http://", "ws://");
                JoinsterClientMod.connectToBackend(JoinsterClientMod.backendUrl);
            }).bounds(cx + 180, 42, 60, 18).build());
            inputField1 = new EditBox(this.font, cx, 66, 160, 20, Component.literal("User")); inputField1.setHint(Component.literal("Username")); if (this.minecraft != null) inputField1.setValue(this.minecraft.getUser().getName()); this.addRenderableWidget(inputField1);
            inputField2 = new EditBox(this.font, cx, 94, 160, 20, Component.literal("Pass")); inputField2.setHint(Component.literal("Password")); this.addRenderableWidget(inputField2);
            this.addRenderableWidget(Button.builder(Component.literal("Login"), b -> JoinsterClientMod.SOCIAL.login(inputField1.getValue(), inputField2.getValue(), false)).bounds(cx, 122, 76, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("New Account"), b -> JoinsterClientMod.SOCIAL.login(inputField1.getValue(), inputField2.getValue(), true)).bounds(cx + 84, 122, 86, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("Refresh Screen"), b -> this.rebuildWidgets()).bounds(cx, 150, 170, 20).build());
            return;
        }
        this.addRenderableWidget(Button.builder(Component.literal("Friends & Worlds"), b -> switchTab("FRIENDS")).bounds(sx, 34, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Chat (Global/DM)"), b -> switchTab("CHAT")).bounds(sx, 55, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Skin Wardrobe"), b -> switchTab("SKINS")).bounds(sx, 76, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Packs & Mods"), b -> switchTab("FILES")).bounds(sx, 97, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Server /login"), b -> switchTab("VAULT")).bounds(sx, 118, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Host World"), b -> switchTab("HOST")).bounds(sx, 139, 110, 18).build());
        this.addRenderableWidget(Button.builder(Component.literal("Beginner Guide"), b -> switchTab("GUIDE")).bounds(sx, 160, 110, 18).build());

        if (JoinsterClientMod.VOICE.incomingFromId != null) {
            this.addRenderableWidget(Button.builder(Component.literal("Answer " + JoinsterClientMod.VOICE.incomingFromName), b -> { JoinsterClientMod.VOICE.acceptIncomingCall(); this.rebuildWidgets(); }).bounds(cx, 32, 130, 16).build());
            this.addRenderableWidget(Button.builder(Component.literal("Decline"), b -> { JoinsterClientMod.VOICE.endCall(); this.rebuildWidgets(); }).bounds(cx + 134, 32, 55, 16).build());
        } else if (JoinsterClientMod.VOICE.activePeerId != null) {
            this.addRenderableWidget(Button.builder(Component.literal(JoinsterClientMod.VOICE.muted ? "Unmute" : "Mute"), b -> { JoinsterClientMod.VOICE.muted = !JoinsterClientMod.VOICE.muted; this.rebuildWidgets(); }).bounds(cx, 32, 55, 16).build());
            this.addRenderableWidget(Button.builder(Component.literal(JoinsterClientMod.VOICE.deafened ? "Undeafen" : "Deafen"), b -> { JoinsterClientMod.VOICE.deafened = !JoinsterClientMod.VOICE.deafened; this.rebuildWidgets(); }).bounds(cx + 58, 32, 65, 16).build());
            this.addRenderableWidget(Button.builder(Component.literal("Hang Up"), b -> { JoinsterClientMod.VOICE.endCall(); this.rebuildWidgets(); }).bounds(cx + 126, 32, 60, 16).build());
        }

        int topY = (JoinsterClientMod.VOICE.incomingFromId != null || JoinsterClientMod.VOICE.activePeerId != null) ? 52 : 34;
        if ("FRIENDS".equals(activeTab)) {
            inputField1 = new EditBox(this.font, cx, topY, 135, 18, Component.literal("User")); inputField1.setHint(Component.literal("Type friend name...")); this.addRenderableWidget(inputField1);
            this.addRenderableWidget(Button.builder(Component.literal("Add"), b -> { JoinsterClientMod.SOCIAL.friendAction("REQUEST", inputField1.getValue(), true); inputField1.setValue(""); }).bounds(cx + 139, topY, 38, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> { JoinsterClientMod.SOCIAL.refreshFriends(); this.rebuildWidgets(); }).bounds(cx + 181, topY, 52, 18).build());
            int ry = topY + 24;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("PENDING_INCOMING".equals(f.relationStatus)) {
                    this.addRenderableWidget(Button.builder(Component.literal("Accept"), b -> { JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.userId, false); this.rebuildWidgets(); }).bounds(cx + 110, ry, 50, 16).build());
                } else {
                    int bx = cx + 80;
                    if (f.allowJoiningInWorld) { this.addRenderableWidget(Button.builder(Component.literal("Join"), b -> joinFriendWorld(f)).bounds(bx, ry, 28, 16).build()); bx += 30; }
                    this.addRenderableWidget(Button.builder(Component.literal("Call"), b -> { JoinsterClientMod.VOICE.startCall(f.userId, f.username); this.rebuildWidgets(); }).bounds(bx, ry, 28, 16).build()); bx += 30;
                    this.addRenderableWidget(Button.builder(Component.literal("Mods"), b -> JoinsterClientMod.SOCIAL.lastStatusMessage = f.username + ": " + (f.modInfo != null && !f.modInfo.isEmpty() ? f.modInfo : "Unknown")).bounds(bx, ry, 30, 16).build()); bx += 32;
                    this.addRenderableWidget(Button.builder(Component.literal("DM"), b -> { selectedFriendId = f.userId; selectedFriendName = f.username; chatChannel = "DM"; switchTab("CHAT"); }).bounds(bx, ry, 22, 16).build()); bx += 24;
                    this.addRenderableWidget(Button.builder(Component.literal("Send"), b -> { selectedFriendId = f.userId; selectedFriendName = f.username; switchTab("FILES"); }).bounds(bx, ry, 28, 16).build()); bx += 30;
                    this.addRenderableWidget(Button.builder(Component.literal("Inv"), b -> JoinsterClientMod.SOCIAL.inviteFriend(f.userId)).bounds(bx, ry, 22, 16).build()); bx += 24;
                    this.addRenderableWidget(Button.builder(Component.literal(f.notifyOnline ? "Bell*" : "Bell"), b -> { JoinsterClientMod.SOCIAL.friendAction("TOGGLE_NOTIFY", f.userId, false); this.rebuildWidgets(); }).bounds(bx, ry, 28, 16).build()); bx += 30;
                    this.addRenderableWidget(Button.builder(Component.literal("Unf"), b -> { JoinsterClientMod.SOCIAL.friendAction("UNFRIEND", f.userId, false); this.rebuildWidgets(); }).bounds(bx, ry, 22, 16).build()); bx += 24;
                    this.addRenderableWidget(Button.builder(Component.literal("Blk"), b -> { JoinsterClientMod.SOCIAL.friendAction("BLOCK", f.userId, false); this.rebuildWidgets(); }).bounds(bx, ry, 22, 16).build()); bx += 24;
                    this.addRenderableWidget(Button.builder(Component.literal("Rpt"), b -> JoinsterClientMod.SOCIAL.reportUser(f.userId, "Report", "")).bounds(bx, ry, 22, 16).build());
                }
                ry += 21;
            }
        } else if ("CHAT".equals(activeTab)) {
            this.addRenderableWidget(Button.builder(Component.literal("Global Chat"), b -> { chatChannel = "GLOBAL"; this.rebuildWidgets(); }).bounds(cx, topY, 80, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("DM: " + selectedFriendName), b -> { chatChannel = "DM"; this.rebuildWidgets(); }).bounds(cx + 84, topY, 120, 18).build());
            inputField1 = new EditBox(this.font, cx, this.height - 32, 210, 20, Component.literal("Msg"));
            inputField1.setHint(Component.literal("GLOBAL".equals(chatChannel) ? "Message everyone online..." : "Private DM to " + selectedFriendName + "..."));
            this.addRenderableWidget(inputField1);
            this.addRenderableWidget(Button.builder(Component.literal("Send"), b -> {
                if ("GLOBAL".equals(chatChannel) || selectedFriendId != null) { JoinsterClientMod.SOCIAL.sendChatMessage(selectedFriendId, chatChannel, inputField1.getValue()); inputField1.setValue(""); }
            }).bounds(cx + 216, this.height - 32, 55, 20).build());
        } else if ("SKINS".equals(activeTab)) {
            this.addRenderableWidget(Button.builder(Component.literal("Open Skins Folder"), b -> { try { java.awt.Desktop.getDesktop().open(SkinManager.getSkinsDir().toFile()); } catch (Exception ignored) {} }).bounds(cx, topY, 118, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Arms: " + ("slim".equals(selectedModel) ? "Slim (Alex)" : "Classic (Steve)")), b -> { selectedModel = "slim".equals(selectedModel) ? "default" : "slim"; this.rebuildWidgets(); }).bounds(cx + 122, topY, 124, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("Refresh"), b -> this.rebuildWidgets()).bounds(cx + 250, topY, 52, 18).build());
            int sy = topY + 24;
            for (File f : SkinManager.listLocalSkins()) {
                this.addRenderableWidget(Button.builder(Component.literal((f.equals(selectedSkinFile) ? "> " : "") + f.getName()), b -> { selectedSkinFile = f; SkinManager.applyAndUploadLocalSkin(f, selectedModel); this.rebuildWidgets(); }).bounds(cx, sy, 180, 18).build());
                if ((sy += 21) > this.height - 40) break;
            }
        } else if ("FILES".equals(activeTab)) {
            inputField1 = new EditBox(this.font, cx, topY, 195, 18, Component.literal("ModURL"));
            inputField1.setMaxLength(300); inputField1.setHint(Component.literal("Direct .jar mod URL to install...")); this.addRenderableWidget(inputField1);
            this.addRenderableWidget(Button.builder(Component.literal("Download"), b -> { PackAndModManager.downloadModFromUrl(inputField1.getValue()); inputField1.setValue(""); }).bounds(cx + 199, topY, 60, 18).build());
            if (PackAndModManager.restartRequired && this.minecraft != null) {
                this.addRenderableWidget(Button.builder(Component.literal("Restart Required! Click to Quit Game"), b -> this.minecraft.stop()).bounds(cx, topY + 22, 259, 18).build());
            }
            int fy = topY + (PackAndModManager.restartRequired ? 44 : 24);
            for (File p : PackAndModManager.listFiles(PackAndModManager.getPacksDir(), ".zip")) {
                this.addRenderableWidget(Button.builder(Component.literal("[Pack] " + p.getName() + " -> " + selectedFriendName), b -> { if (selectedFriendId != null) PackAndModManager.sendFileToFriend(selectedFriendId, "PACK", p); else JoinsterClientMod.SOCIAL.lastStatusMessage = "Click 'Send' next to a friend first!"; }).bounds(cx, fy, 259, 16).build());
                if ((fy += 19) > this.height - 40) break;
            }
            for (File m : PackAndModManager.listFiles(PackAndModManager.getModsDir(), ".jar")) {
                if (fy > this.height - 40) break;
                this.addRenderableWidget(Button.builder(Component.literal("[Mod] " + m.getName() + " -> " + selectedFriendName), b -> { if (selectedFriendId != null) PackAndModManager.sendFileToFriend(selectedFriendId, "MOD", m); else JoinsterClientMod.SOCIAL.lastStatusMessage = "Click 'Send' next to a friend first!"; }).bounds(cx, fy, 259, 16).build());
                fy += 19;
            }
        } else if ("VAULT".equals(activeTab)) {
            inputField1 = new EditBox(this.font, cx, topY + 14, 160, 20, Component.literal("IP")); inputField1.setHint(Component.literal("e.g. play.pika-network.net")); this.addRenderableWidget(inputField1);
            inputField2 = new EditBox(this.font, cx, topY + 42, 160, 20, Component.literal("Pass")); inputField2.setHint(Component.literal("Your /login password")); this.addRenderableWidget(inputField2);
            this.addRenderableWidget(Button.builder(Component.literal("Save Auto-Login"), b -> { try { JoinsterClientMod.VAULT.savePassword(inputField1.getValue(), inputField2.getValue(), true); inputField2.setValue(""); JoinsterClientMod.SOCIAL.lastStatusMessage = "Saved encrypted /login!"; } catch (Exception e) { e.printStackTrace(); } }).bounds(cx, topY + 70, 160, 20).build());
        } else if ("HOST".equals(activeTab)) {
            this.addRenderableWidget(Button.builder(Component.literal("Allow Friends to Join: " + (allowJoiningInWorld ? "ON" : "OFF")), b -> { allowJoiningInWorld = !allowJoiningInWorld; JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(allowJoiningInWorld, "Joinster World", "FRIENDS"); this.rebuildWidgets(); }).bounds(cx, topY + 14, 180, 20).build());
        } else if ("GUIDE".equals(activeTab)) {
            this.addRenderableWidget(Button.builder(Component.literal("< Prev"), b -> { tutorialStep = Math.max(0, tutorialStep - 1); this.rebuildWidgets(); }).bounds(cx, this.height - 32, 70, 20).build());
            this.addRenderableWidget(Button.builder(Component.literal("Next >"), b -> { tutorialStep = Math.min(4, tutorialStep + 1); this.rebuildWidgets(); }).bounds(cx + 76, this.height - 32, 70, 20).build());
        }
    }
    private void drawSkinPaperdoll(GuiGraphicsExtractor ctx, Identifier tex, int x, int y, boolean slim) {
        int armW = slim ? 6 : 8;
        ctx.fill(x - 10, y - 6, x + 58, y + 86, 0x66000000);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 16, y, 16, 16, 8, 8, 8, 8, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 16, y, 16, 16, 40, 8, 8, 8, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 16, y + 16, 16, 24, 20, 20, 8, 12, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 16 - armW, y + 16, armW, 24, 44, 20, slim ? 3 : 4, 12, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 32, y + 16, armW, 24, 36, 52, slim ? 3 : 4, 12, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 16, y + 40, 8, 24, 4, 20, 4, 12, 64, 64);
        ctx.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, tex, x + 24, y + 40, 8, 24, 20, 52, 4, 12, 64, 64);
    }

    private void joinFriendWorld(FriendEntry friend) {
        try {
            int port = JoinsterClientMod.TUNNEL.startGuestLocalProxy(friend.userId);
            String addr = "127.0.0.1:" + port;
            if (this.minecraft != null) ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(addr), new ServerData(friend.username, addr, ServerData.Type.OTHER), false, null);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void switchTab(String tab) { this.activeTab = tab; this.rebuildWidgets(); }

    @Override
    public void tick() { super.tick(); boolean now = JoinsterClientMod.SOCIAL.loggedInUserId != null; if (now != wasLoggedIn) { wasLoggedIn = now; this.rebuildWidgets(); } }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        
        ctx.fill(10, 10, 132, this.height - 10, 0xCC141418);
        ctx.fill(134, 10, this.width - 10, this.height - 10, 0xAA1E1E24);
        ctx.text(this.font, "\u00a7b\u00a7lJOINSTER", 22, 18, 0xFFFFFFFF);
        ctx.text(this.font, "\u00a7e" + JoinsterClientMod.SOCIAL.lastStatusMessage, 144, 16, 0xFFFFFFFF);
        int topY = (JoinsterClientMod.VOICE.incomingFromId != null || JoinsterClientMod.VOICE.activePeerId != null) ? 52 : 34;
        if (JoinsterClientMod.SOCIAL.loggedInUserId != null && "FRIENDS".equals(activeTab)) {
            int ry = topY + 28;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                String tag = "PENDING_INCOMING".equals(f.relationStatus) ? "\u00a76[Req] " : ("IN_WORLD".equals(f.presenceStatus) ? "\u00a7a\u25cf " : ("ONLINE".equals(f.presenceStatus) ? "\u00a72\u25cf " : "\u00a77\u25cf "));
                ctx.text(this.font, tag + "\u00a7f" + f.username, 142, ry, 0xFFFFFFFF);
                ry += 21;
            }
        } else if ("CHAT".equals(activeTab)) {
            List<String> lines = "GLOBAL".equals(chatChannel) ? JoinsterClientMod.SOCIAL.globalChatHistory : (selectedFriendId == null ? List.of("Click 'DM' next to a friend first!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int cy = topY + 24;
            for (String line : lines) { ctx.text(this.font, "\u00a7f" + line, 144, cy, 0xFFFFFFFF); cy += 12; }
        } else if ("SKINS".equals(activeTab)) {
            if (SkinManager.listLocalSkins().isEmpty()) ctx.text(this.font, "\u00a77Put 64x64 .png skins into joinster_skins folder!", 142, topY + 28, 0xFFFFFFFF);
            if (SkinManager.localPreviewId != null) { drawSkinPaperdoll(ctx, SkinManager.localPreviewId, this.width - 82, topY + 32, "slim".equals(selectedModel)); ctx.text(this.font, "\u00a7aActive Skin", this.width - 88, topY + 106, 0xFFFFFFFF); }
        } else if ("GUIDE".equals(activeTab)) {
            String[][] steps = {
                {"Step 1/5: Add Friends & Chat", "Go to 'Friends & Worlds', type a friend's Joinster name, and click Add.", "Use Global Chat to talk to everyone, or click 'DM' for private messages!"},
                {"Step 2/5: Play LAN Worlds Over Internet", "Host: Open any Singleplayer world -> Esc -> Open to LAN (no port forwarding!).", "Guest: Click 'Join' next to your friend. Click 'Mods' first to check their setup!"},
                {"Step 3/5: Bedrock-Style Skin Wardrobe", "Open 'Skin Wardrobe' -> 'Open Skins Folder' and drop any 64x64 .png skin.", "Choose Classic or Slim arms and click the skin to sync it for all friends!"},
                {"Step 4/5: Send Texture Packs & Mods", "Click 'Send' next to a friend, then pick a .zip pack or .jar mod in 'Packs & Mods'.", "Packs auto-apply! Downloaded mods prompt you to restart Minecraft safely."},
                {"Step 5/5: Voice Calls & Cracked Servers", "Click 'Call' next to any online friend for instant in-game voice chat.", "Use 'Server /login' (e.g. play.pika-network.net) to auto-login on cracked servers!"}
            };
            ctx.text(this.font, "\u00a7b\u00a7l" + steps[tutorialStep][0], 144, topY + 10, 0xFFFFFFFF);
            ctx.text(this.font, "\u00a7f" + steps[tutorialStep][1], 144, topY + 30, 0xFFFFFFFF);
            ctx.text(this.font, "\u00a77" + steps[tutorialStep][2], 144, topY + 46, 0xFFFFFFFF);
            ctx.text(this.font, "\u00a7eTip: Press Right Shift anytime in-game to open Joinster!", 144, topY + 72, 0xFFFFFFFF);
        }
        super.extractRenderState(ctx, mx, my, delta);
    }
}
