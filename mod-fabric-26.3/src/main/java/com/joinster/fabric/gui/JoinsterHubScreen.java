package com.joinster.fabric.gui;

import com.joinster.core.*;
import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.files.PackAndModManager;
import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.io.File;
import java.nio.file.*;
import java.util.*;

public class JoinsterHubScreen extends Screen {
    private static final Identifier DEFAULT_SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private final Screen parent;
    private int activeTab = 0, chatMode = 0, skinIdx = 0, page = 0; // chatMode: 0=Global, 1=Party, 2=DM
    private boolean wasLoggedIn = false, slimModel = false, showHelp = false;
    private String selectedFriendId = null, selectedFriendName = null, viewedUser = null;
    private EditBox input1, input2;
    public JoinsterHubScreen(Screen parent) { super(Component.literal("Joinster")); this.parent = parent; }
    public void setActiveTab(int t) { this.activeTab = t; this.page = 0; }
    private void btn(int x, int y, int w, int h, String label, Button.OnPress act) { this.addRenderableWidget(Button.builder(Component.literal(label), act).bounds(x, y, w, h).build()); }
    private void openFolder(Path dir) {
        try { Files.createDirectories(dir); String os = System.getProperty("os.name", "").toLowerCase();
            if (os.contains("win")) new ProcessBuilder("explorer.exe", dir.toAbsolutePath().toString()).start();
            else if (os.contains("mac")) new ProcessBuilder("open", dir.toAbsolutePath().toString()).start();
            else new ProcessBuilder("xdg-open", dir.toAbsolutePath().toString()).start();
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Folder: " + dir.toAbsolutePath()); }
    }
    private Identifier skinTex(String u) { SkinManager.SkinEntry e = SkinManager.getSkinFor(u); return (e != null && e.id() != null) ? e.id() : DEFAULT_SKIN; }
    private void drawFace(GuiGraphicsExtractor ctx, String u, int x, int y, int s) { Identifier t = skinTex(u); ctx.blit(RenderPipelines.GUI_TEXTURED, t, x, y, 8.0F, 8.0F, s, s, 8, 8, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, t, x, y, 40.0F, 8.0F, s, s, 8, 8, 64, 64); }
    private void drawSkinPreview(GuiGraphicsExtractor ctx, String u, int x, int y) {
        Identifier t = skinTex(u);
        ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 16, y, 8.0F, 8.0F, 32, 32, 8, 8, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 16, y, 40.0F, 8.0F, 32, 32, 8, 8, 64, 64);
        ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 16, y + 32, 20.0F, 20.0F, 32, 48, 8, 12, 64, 64);
        ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 2, y + 32, 44.0F, 20.0F, 14, 48, 4, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 48, y + 32, 36.0F, 52.0F, 14, 48, 4, 12, 64, 64);
        ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 16, y + 80, 4.0F, 20.0F, 16, 48, 4, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, t, x + 32, y + 80, 20.0F, 52.0F, 16, 48, 4, 12, 64, 64);
    }
    private void sendCurrentChat(String text) {
        if (text == null || text.isBlank()) return;
        if (chatMode == 0) JoinsterClientMod.SOCIAL.sendChatMessage(null, "GLOBAL", text);
        else if (chatMode == 1) { if (JoinsterClientMod.SOCIAL.activePartyId == null) JoinsterClientMod.SOCIAL.showToast("Create or join a party first!"); else JoinsterClientMod.SOCIAL.partyAction("CHAT", "content", text); }
        else if (selectedFriendId != null) JoinsterClientMod.SOCIAL.sendChatMessage(selectedFriendId, "DM", text);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (activeTab == 2 && event.key() == 257 && input1 != null && !input1.getValue().isBlank()) { sendCurrentChat(input1.getValue()); input1.setValue(""); return true; }
        return super.keyPressed(event);
    }
    @Override
    protected void init() {
        wasLoggedIn = JoinsterClientMod.SOCIAL.loggedInUserId != null;
        int pw = Math.min(490, this.width - 16), px = (this.width - pw) / 2, cx = px + 94;
        if (!wasLoggedIn) {
            int bx = this.width / 2 - 110;
            input1 = new EditBox(this.font, bx, 84, 220, 20, Component.literal("User")); input1.setHint(Component.literal("Username"));
            if (this.minecraft != null) input1.setValue(JoinsterClientMod.SOCIAL.savedUser.isEmpty() ? this.minecraft.getUser().getName() : JoinsterClientMod.SOCIAL.savedUser);
            this.addRenderableWidget(input1);
            input2 = new EditBox(this.font, bx, 110, 220, 20, Component.literal("Pass")); input2.setHint(Component.literal("Password")); this.addRenderableWidget(input2);
            btn(bx, 138, 106, 20, "§cLogin", b -> JoinsterClientMod.SOCIAL.login(input1.getValue(), input2.getValue(), false));
            btn(bx + 114, 138, 106, 20, "§cNew Account", b -> JoinsterClientMod.SOCIAL.login(input1.getValue(), input2.getValue(), true));
            btn(bx, 164, 220, 20, "Back", b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); });
            return;
        }
        String[] tabs = {"Social", "Requests", "Chat", "Wardrobe", "Insta-Mods", "Host World", "Profile"};
        for (int i = 0; i < tabs.length; i++) { final int idx = i; btn(px + 6, 32 + i * 22, 82, 19, (activeTab == i ? "§c► §f" : "") + tabs[i], b -> { activeTab = idx; page = 0; if (idx == 6) { viewedUser = JoinsterClientMod.SOCIAL.loggedInUsername; JoinsterClientMod.SOCIAL.requestProfile(viewedUser); } rebuildWidgets(); }); }
        btn(px + 6, 188, 39, 17, "§7?", b -> { showHelp = !showHelp; });
        btn(px + 48, 188, 40, 17, "Logout", b -> { JoinsterClientMod.SOCIAL.logout(); rebuildWidgets(); });
        btn(px + 6, 208, 82, 18, "Close", b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); });
        btn(px + pw - 146, 13, 44, 15, JoinsterClientMod.SOCIAL.presenceMode, b -> { String[] m = {"ONLINE", "AFK", "DND"}; String nxt = m[(Arrays.asList(m).indexOf(JoinsterClientMod.SOCIAL.presenceMode) + 1) % 3]; JoinsterClientMod.SOCIAL.updateProfile(null, nxt, null); rebuildWidgets(); });
        if (JoinsterClientMod.SOCIAL.pendingPartyInviteId != null) btn(cx, 32, 180, 16, "§aParty Invite: Join " + JoinsterClientMod.SOCIAL.pendingPartyInviteFrom, b -> { JoinsterClientMod.SOCIAL.partyAction("JOIN", "partyId", JoinsterClientMod.SOCIAL.pendingPartyInviteId); JoinsterClientMod.SOCIAL.pendingPartyInviteId = null; rebuildWidgets(); });
        if (JoinsterClientMod.SOCIAL.warpHostId != null) btn(cx + 184, 32, 150, 16, "§eWarp to " + JoinsterClientMod.SOCIAL.warpHostName, b -> { FriendEntry f = new FriendEntry(); f.userId = JoinsterClientMod.SOCIAL.warpHostId; f.username = JoinsterClientMod.SOCIAL.warpHostName; JoinsterClientMod.SOCIAL.warpHostId = null; connectViaTunnel(f); });
        int topY = (JoinsterClientMod.SOCIAL.pendingPartyInviteId != null || JoinsterClientMod.SOCIAL.warpHostId != null) ? 50 : 32;
        if (activeTab == 0) {
            input1 = new EditBox(this.font, cx, topY, 118, 17, Component.literal("User")); input1.setHint(Component.literal("Player / Creator...")); this.addRenderableWidget(input1);
            btn(cx + 121, topY, 50, 17, "§c+Friend", b -> { JoinsterClientMod.SOCIAL.friendAction("REQUEST", input1.getValue(), true); input1.setValue(""); });
            btn(cx + 174, topY, 48, 17, "§eFollow", b -> { JoinsterClientMod.SOCIAL.friendAction("FOLLOW", input1.getValue(), true); input1.setValue(""); });
            btn(cx + 225, topY, 52, 17, JoinsterClientMod.SOCIAL.activePartyId == null ? "§c+Party" : "Leave", b -> JoinsterClientMod.SOCIAL.partyAction(JoinsterClientMod.SOCIAL.activePartyId == null ? "CREATE" : "LEAVE", null, null));
            if (JoinsterClientMod.SOCIAL.activePartyId != null) { btn(cx + 280, topY, 44, 17, "Ready", b -> JoinsterClientMod.SOCIAL.partyAction("READY_CHECK", null, null)); btn(cx + 327, topY, 42, 17, "Warp", b -> JoinsterClientMod.SOCIAL.partyAction("WARP", "target", "LAN")); }
            int ry = topY + 34;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.relationStatus) || "FOLLOWING".equals(f.relationStatus)) {
                    btn(cx + 125, ry, 38, 16, "Profile", b -> { viewedUser = f.username; activeTab = 6; JoinsterClientMod.SOCIAL.requestProfile(f.username); rebuildWidgets(); });
                    btn(cx + 166, ry, 30, 16, "Chat", b -> { selectedFriendId = f.userId; selectedFriendName = f.username; chatMode = 2; activeTab = 2; rebuildWidgets(); });
                    if (JoinsterClientMod.SOCIAL.activePartyId != null && !"OFFLINE".equals(f.presenceStatus)) btn(cx + 199, ry, 42, 16, "§c+Party", b -> JoinsterClientMod.SOCIAL.partyAction("INVITE", "targetUserId", f.userId));
                    if (!"OFFLINE".equals(f.presenceStatus) && f.allowJoiningInWorld) btn(cx + 244, ry, 38, 16, "§aJoin", b -> connectViaTunnel(f));
                    ry += 20; if (ry > 205) break;
                }
            }
        } else if (activeTab == 1) {
            int ry = topY + 18;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("PENDING_INCOMING".equals(f.relationStatus)) {
                    btn(cx + 150, ry, 46, 16, "§aAccept", b -> JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.userId, false));
                    btn(cx + 200, ry, 48, 16, "§cDecline", b -> JoinsterClientMod.SOCIAL.friendAction("DECLINE", f.userId, false));
                    ry += 20;
                } else if ("PENDING_OUTGOING".equals(f.relationStatus)) {
                    btn(cx + 170, ry, 52, 16, "§7Cancel", b -> JoinsterClientMod.SOCIAL.friendAction("CANCEL", f.userId, false));
                    ry += 20;
                }
            }
        } else if (activeTab == 2) {
            int chatX = cx + 86;
            btn(cx, topY, 82, 17, (chatMode == 0 ? "§c► " : "") + "Global Chat", b -> { chatMode = 0; rebuildWidgets(); });
            btn(cx, topY + 19, 82, 17, (chatMode == 1 ? "§c► " : "") + "Party Chat", b -> { chatMode = 1; rebuildWidgets(); });
            int fy = topY + 40;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) if ("ACCEPTED".equals(f.relationStatus)) { btn(cx, fy, 82, 17, (chatMode == 2 && f.userId.equals(selectedFriendId) ? "§c► " : "") + f.username, b -> { selectedFriendId = f.userId; selectedFriendName = f.username; chatMode = 2; rebuildWidgets(); }); fy += 19; if (fy > 205) break; }
            String[] qc = {"👋 Hey!", "🎮 Join me!", "⚔️ Help!", "🔥 GG!", "😂 LOL"};
            for (int i = 0; i < qc.length; i++) { final String q = qc[i]; btn(chatX + i * 54, 184, 52, 15, q, b -> sendCurrentChat(q)); }
            btn(px + pw - 56, 184, 48, 15, "📍Coords", b -> { if (this.minecraft != null && this.minecraft.player != null) sendCurrentChat("📍 X:" + (int)this.minecraft.player.getX() + " Y:" + (int)this.minecraft.player.getY() + " Z:" + (int)this.minecraft.player.getZ()); });
            input1 = new EditBox(this.font, chatX, 204, pw - 190 - 48, 18, Component.literal("Msg"));
            input1.setHint(Component.literal(chatMode == 0 ? "Global chat..." : (chatMode == 1 ? "Party chat..." : "DM " + (selectedFriendName == null ? "" : selectedFriendName) + "...")));
            this.addRenderableWidget(input1);
            btn(px + pw - 52, 204, 44, 18, "§cSend", b -> { sendCurrentChat(input1.getValue()); input1.setValue(""); });
        }
        else if (activeTab == 3) {
            List<File> skins = SkinManager.listLocalSkins(), capes = SkinManager.listLocalCapes();
            btn(cx + 12, 174, 20, 17, "<", b -> { if (!skins.isEmpty()) { skinIdx = (skinIdx + skins.size() - 1) % skins.size(); SkinManager.previewLocalFile(skins.get(skinIdx)); } });
            btn(cx + 46, 174, 20, 17, ">", b -> { if (!skins.isEmpty()) { skinIdx = (skinIdx + 1) % skins.size(); SkinManager.previewLocalFile(skins.get(skinIdx)); } });
            btn(cx, 196, 80, 18, "§cChange Skin", b -> { if (!skins.isEmpty()) SkinManager.applyAndUploadLocalSkin(skins.get(skinIdx % skins.size()), slimModel ? "slim" : "default"); });
            btn(cx + 95, 36, 98, 18, "Open Skins Folder", b -> openFolder(SkinManager.getSkinsDir()));
            btn(cx + 197, 36, 68, 18, slimModel ? "Arm: Slim" : "Arm: Wide", b -> { slimModel = !slimModel; rebuildWidgets(); });
            btn(cx + 95, 60, 98, 18, "Open Capes Folder", b -> openFolder(SkinManager.getCapesDir()));
            if (!capes.isEmpty()) btn(cx + 197, 60, 78, 18, "§cEquip Cape", b -> SkinManager.applyAndUploadLocalCape(capes.get(0)));
        } else if (activeTab == 4) {
            input1 = new EditBox(this.font, cx, 34, 128, 17, Component.literal("Search")); input1.setHint(Component.literal("Search Mods/Packs/Skins...")); this.addRenderableWidget(input1);
            String ver = this.minecraft != null ? this.minecraft.getLaunchedVersion() : "26.3";
            btn(cx + 131, 34, 42, 17, "§cMods", b -> ModBrowserClient.search(input1.getValue(), "mod", ver));
            btn(cx + 176, 34, 44, 17, "§cPacks", b -> ModBrowserClient.search(input1.getValue(), "resourcepack", ver));
            btn(cx + 223, 34, 44, 17, "§eSkins", b -> ModBrowserClient.search(input1.getValue(), "skin", ver));
            if (ModBrowserClient.results.isEmpty() && !ModBrowserClient.loading) ModBrowserClient.search("", "mod", ver);
            int iy = 58;
            for (var item : ModBrowserClient.results) { btn(cx + 210, iy, 62, 17, "§c+ InstaAdd", b -> PackAndModManager.installCatalogItem(item)); iy += 21; if (iy > 175) break; }
            if (selectedFriendId != null) {
                var packs = PackAndModManager.listFiles(PackAndModManager.getPacksDir(), ".zip");
                if (!packs.isEmpty()) btn(cx, 198, 134, 18, "§cSend Pack -> " + selectedFriendName, b -> PackAndModManager.sendFileToFriend(selectedFriendId, "PACK", packs.get(0)));
                var mods = PackAndModManager.listFiles(PackAndModManager.getModsDir(), ".jar");
                if (!mods.isEmpty()) btn(cx + 138, 198, 134, 18, "§cSend Mod -> " + selectedFriendName, b -> PackAndModManager.sendFileToFriend(selectedFriendId, "MOD", mods.get(0)));
            }
        } else if (activeTab == 5) {
            input1 = new EditBox(this.font, cx, 118, 130, 17, Component.literal("IP")); input1.setHint(Component.literal("play.pika-network.net")); this.addRenderableWidget(input1);
            input2 = new EditBox(this.font, cx + 134, 118, 110, 17, Component.literal("Pass")); input2.setHint(Component.literal("/login pass")); this.addRenderableWidget(input2);
            btn(cx + 248, 118, 86, 17, "§cSave /login", b -> { try { JoinsterClientMod.VAULT.savePassword(input1.getValue().trim(), input2.getValue().trim(), true); input2.setValue(""); JoinsterClientMod.SOCIAL.showToast("Saved server auto-login!"); } catch (Exception ignored) {} });
            btn(cx, 36, 170, 18, "Privacy: §e" + ("FRIENDS".equals(JoinsterClientMod.SOCIAL.worldPrivacy) ? "Friends Only" : "Public (Anyone)"), b -> { String nxt = "FRIENDS".equals(JoinsterClientMod.SOCIAL.worldPrivacy) ? "PUBLIC" : "FRIENDS"; JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(JoinsterClientMod.SOCIAL.activeLanPort > 0, "Joinster World", nxt); rebuildWidgets(); });
            int wy = 76;
            for (FriendEntry w : JoinsterClientMod.SOCIAL.publicWorlds) { btn(cx + 210, wy, 50, 16, "§aJoin", b -> connectViaTunnel(w)); wy += 20; if (wy > 205) break; }
        } else if (activeTab == 6) {
            var prof = JoinsterClientMod.SOCIAL.viewedProfile;
            String target = prof != null && prof.has("username") ? prof.get("username").getAsString() : JoinsterClientMod.SOCIAL.loggedInUsername;
            if (target != null && target.equalsIgnoreCase(JoinsterClientMod.SOCIAL.loggedInUsername)) {
                input1 = new EditBox(this.font, cx, 112, 180, 17, Component.literal("Bio")); input1.setHint(Component.literal("Edit your Discord-style bio..."));
                if (prof != null && prof.has("bio")) input1.setValue(prof.get("bio").getAsString());
                this.addRenderableWidget(input1);
                btn(cx + 184, 112, 54, 17, "§cSave Bio", b -> JoinsterClientMod.SOCIAL.updateProfile(input1.getValue(), null, null));
                btn(cx + 242, 112, 85, 17, "Upload Banner", b -> { try { File f = SkinManager.getSkinsDir().resolve("banner.png").toFile(); if (f.exists()) { byte[] b = Files.readAllBytes(f.toPath()); if (b.length > 42000) JoinsterClientMod.SOCIAL.showToast("Banner PNG max 42KB!"); else JoinsterClientMod.SOCIAL.updateProfile(null, null, Base64.getEncoder().encodeToString(b)); } else if (false) JoinsterClientMod.SOCIAL.updateProfile(null, null, Base64.getEncoder().encodeToString(Files.readAllBytes(f.toPath()))); else { openFolder(SkinManager.getSkinsDir()); JoinsterClientMod.SOCIAL.showToast("Put banner.png in folder & click again!"); } } catch (Exception ignored) {} });
            } else if (target != null) {
                boolean isFlw = prof != null && prof.has("isFollowing") && prof.get("isFollowing").getAsBoolean();
                btn(cx + 180, 74, 66, 17, isFlw ? "§7Following" : "§e+ Follow", b -> { JoinsterClientMod.SOCIAL.friendAction(isFlw ? "UNFOLLOW" : "FOLLOW", target, true); JoinsterClientMod.SOCIAL.requestProfile(target); });
                btn(cx + 250, 74, 70, 17, "§c+ Friend", b -> JoinsterClientMod.SOCIAL.friendAction("REQUEST", target, true));
            }
        }
    }
    @Override public void tick() { super.tick(); boolean now = JoinsterClientMod.SOCIAL.loggedInUserId != null; if (now != wasLoggedIn || JoinsterClientMod.SOCIAL.dirty) { wasLoggedIn = now; JoinsterClientMod.SOCIAL.dirty = false; rebuildWidgets(); } }
    private void connectViaTunnel(FriendEntry friend) { try { int port = JoinsterClientMod.TUNNEL.startGuestLocalProxy(friend.userId); String addr = "127.0.0.1:" + port; if (this.minecraft != null) ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(addr), new ServerData(friend.username, addr, ServerData.Type.OTHER), false, null); } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Tunnel error: " + e.getMessage()); } }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        int pw = Math.min(490, this.width - 16), px = (this.width - pw) / 2, cx = px + 94;
        ctx.fill(px, 10, px + pw, 232, 0xCC16161E); ctx.fill(px, 10, px + pw, 12, 0xFFE53935);
        super.extractRenderState(ctx, mx, my, delta);
        ctx.text(this.font, "§c♦ §fJOINSTER", px + 8, 16, 0xFFFFFFFF);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.lastStatusMessage, cx, 16, 0xFFFF8A80);
        if (!wasLoggedIn) { ctx.text(this.font, "Account auto-saves locally so you stay logged in!", this.width / 2 - 125, 62, 0xFFEEEEEE); return; }
        drawFace(ctx, JoinsterClientMod.SOCIAL.loggedInUsername, px + pw - 96, 14, 14);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.loggedInUsername, px + pw - 78, 16, 0xFFFFFFFF);
        if (showHelp) { ctx.fill(cx, 36, px + pw - 8, 200, 0xEE101016); ctx.text(this.font, "§cQuick Guide:", cx + 8, 44, 0xFFFFFFFF); ctx.text(this.font, "• Social: Add friends, Follow creators, +Party & Warp!", cx + 8, 60, 0xFFDDDDDD); ctx.text(this.font, "• Chat: Global, Party & DM + Roblox Quick Chat & Coords!", cx + 8, 76, 0xFFDDDDDD); ctx.text(this.font, "• Insta-Mods: 1-click Mods, Packs & Skins + Send to friends!", cx + 8, 92, 0xFFDDDDDD); ctx.text(this.font, "• ESC Pause Menu: Toggle World Privacy (Friends / Public)!", cx + 8, 108, 0xFFDDDDDD); return; }
        int topY = (JoinsterClientMod.SOCIAL.pendingPartyInviteId != null || JoinsterClientMod.SOCIAL.warpHostId != null) ? 50 : 32;
        if (activeTab == 0) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activePartyId != null ? "§cParty: §f" + JoinsterClientMod.SOCIAL.activePartyName + " (" + String.join(", ", JoinsterClientMod.SOCIAL.partyMembers) + ") §aReady:" + JoinsterClientMod.SOCIAL.partyReady.size() : "No active party - click +Party!", cx, topY + 21, 0xFFEEEEEE);
            int ry = topY + 36;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) if ("ACCEPTED".equals(f.relationStatus) || "FOLLOWING".equals(f.relationStatus)) {
                drawFace(ctx, f.username, cx, ry, 14);
                String tag = "FOLLOWING".equals(f.relationStatus) ? "§e[Creator] " : (!"OFFLINE".equals(f.presenceStatus) ? "§a● " : "§7● ");
                ctx.text(this.font, tag + f.username + (f.allowJoiningInWorld ? " §b[World]" : ""), cx + 18, ry + 3, 0xFFFFFFFF);
                ry += 20; if (ry > 205) break;
            }
        }
        else if (activeTab == 1) {
            ctx.text(this.font, "§cPending Friend Requests (Incoming & Outgoing)", cx, topY + 2, 0xFFFFFFFF);
            int ry = topY + 18;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) if ("PENDING_INCOMING".equals(f.relationStatus) || "PENDING_OUTGOING".equals(f.relationStatus)) {
                drawFace(ctx, f.username, cx, ry, 14);
                ctx.text(this.font, ("PENDING_INCOMING".equals(f.relationStatus) ? "§a[Incoming] " : "§7[Sent] ") + f.username, cx + 18, ry + 3, 0xFFFFFFFF);
                ry += 20;
            }
        } else if (activeTab == 2) {
            int chatX = cx + 86; ctx.fill(chatX - 4, topY, px + pw - 8, 180, 0x990D0D12);
            List<String> lines = chatMode == 0 ? JoinsterClientMod.SOCIAL.globalChatHistory : (chatMode == 1 ? JoinsterClientMod.SOCIAL.partyChatHistory : (selectedFriendId == null ? List.of("Pick a friend or Global/Party Chat!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("Say hi!"))));
            int ly = topY + 6; for (int i = Math.max(0, lines.size() - 10); i < lines.size(); i++) { ctx.text(this.font, lines.get(i), chatX + 2, ly, 0xFFFFFFFF); ly += 15; }
        } else if (activeTab == 3) {
            ctx.fill(cx + 4, 36, cx + 76, 170, 0x880D0D12); Identifier prev = SkinManager.localPreviewId != null ? SkinManager.localPreviewId : skinTex(JoinsterClientMod.SOCIAL.loggedInUsername); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 24, 40, 8.0F, 8.0F, 32, 32, 8, 8, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 24, 40, 40.0F, 8.0F, 32, 32, 8, 8, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 24, 72, 20.0F, 20.0F, 32, 48, 8, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 10, 72, 44.0F, 20.0F, 14, 48, 4, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 56, 72, 36.0F, 52.0F, 14, 48, 4, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 24, 120, 4.0F, 20.0F, 16, 48, 4, 12, 64, 64); ctx.blit(RenderPipelines.GUI_TEXTURED, prev, cx + 40, 120, 20.0F, 52.0F, 16, 48, 4, 12, 64, 64);
            List<File> skins = SkinManager.listLocalSkins(), capes = SkinManager.listLocalCapes();
            ctx.text(this.font, skins.isEmpty() ? "Drop .png skins in folder" : "Skin: " + skins.get(skinIdx % skins.size()).getName(), cx + 95, 86, 0xFFFFFFFF);
            ctx.text(this.font, "Capes found: " + capes.size() + " (64x32 .png)", cx + 95, 102, 0xFFCCCCCC);
        } else if (activeTab == 4) {
            int iy = 58; if (ModBrowserClient.loading) ctx.text(this.font, "Searching...", cx, iy, 0xFFFFCC80);
            for (var item : ModBrowserClient.results) {
                Identifier ico = PackAndModManager.getIcon(item);
                if (ico != null) ctx.blit(RenderPipelines.GUI_TEXTURED, ico, cx, iy, 0.0F, 0.0F, 16, 16, 16, 16, 16, 16);
                else { ctx.fill(cx, iy, cx + 16, iy + 16, "skin".equals(item.projectType()) ? 0xFF43A047 : 0xFFE53935); ctx.text(this.font, item.projectType().substring(0, 1).toUpperCase(), cx + 5, iy + 4, 0xFFFFFFFF); }
                ctx.text(this.font, item.title() + " §7by " + item.author(), cx + 22, iy + 4, 0xFFFFFFFF);
                iy += 21; if (iy > 175) break;
            }
        } else if (activeTab == 5) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activeLanPort > 0 ? "§aHosting LIVE on port " + JoinsterClientMod.SOCIAL.activeLanPort : "Open Singleplayer -> Pause -> Open to LAN", cx, 60, 0xFFFFFFFF);
            int wy = 78; for (FriendEntry w : JoinsterClientMod.SOCIAL.publicWorlds) { ctx.text(this.font, "§a● §f" + w.username + ": " + w.worldName, cx, wy + 3, 0xFFFFFFFF); wy += 20; if (wy > 205) break; }
        } else if (activeTab == 6) {
            var prof = JoinsterClientMod.SOCIAL.viewedProfile;
            String u = prof != null && prof.has("username") ? prof.get("username").getAsString() : JoinsterClientMod.SOCIAL.loggedInUsername;
            Identifier ban = prof != null && prof.has("bannerData") ? SkinManager.getBannerTexture(u, prof.get("bannerData").getAsString()) : null;
            if (ban != null) ctx.blit(RenderPipelines.GUI_TEXTURED, ban, cx, 32, 0.0F, 0.0F, pw - 104, 48, pw - 104, 48, pw - 104, 48);
            else ctx.fill(cx, 32, pw - 10 + px, 80, 0xFF8E1C1C);
            drawFace(ctx, u, cx + 8, 62, 28);
            ctx.text(this.font, "§l" + u + " §7(" + (prof != null && prof.has("status") ? prof.get("status").getAsString() : "ONLINE") + ")", cx + 42, 84, 0xFFFFFFFF);
            if (prof != null) {
                ctx.text(this.font, "§eFollowers: §f" + prof.get("followers").getAsInt() + "  §eFollowing: §f" + prof.get("following").getAsInt() + "  §eFriends: §f" + prof.get("friendsCount").getAsInt(), cx + 42, 98, 0xFFFFFFFF);
                int wh = prof.get("worldsHosted").getAsInt(), fl = prof.get("followers").getAsInt();
                String badges = "§c[Founder]" + (wh > 0 ? " §a[World Host]" : "") + (fl >= 1 ? " §e[Creator]" : "") + (SkinManager.localPreviewId != null ? " §b[Fashionista]" : "");
                ctx.text(this.font, "Badges: " + badges, cx, 136, 0xFFFFFFFF);
                ctx.text(this.font, "Worlds Hosted: " + wh + " | Setup: " + (prof.has("modInfo") ? prof.get("modInfo").getAsString() : ""), cx, 152, 0xFFCCCCCC);
            }
        }
    }
}
