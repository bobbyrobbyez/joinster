package com.joinster.fabric.gui;

import com.joinster.core.*;
import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.files.PackAndModManager;
import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.*;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import java.io.File;
import java.util.*;

public class JoinsterHubScreen extends Screen {
    private static final Identifier DEFAULT_SKIN = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private final Screen parent;
    private int activeTab = 0, tutorialStep = 0, skinIdx = 0;
    private boolean wasLoggedIn = false, partyChatMode = false, slimModel = false;
    private String selectedFriendId = null, selectedFriendName = null;
    private EditBox input1, input2;

    public JoinsterHubScreen(Screen parent) { super(Component.literal("Joinster")); this.parent = parent; }
    public void setActiveTab(int t) { this.activeTab = t; }
    private void redBtn(int x, int y, int w, int h, String label, Button.OnPress act) {
        this.addRenderableWidget(Button.builder(Component.literal(label), act).bounds(x, y, w, h).build());
    }
    private Identifier skinTex(String user) {
        SkinManager.SkinEntry e = SkinManager.getSkinFor(user);
        return (e != null && e.id() != null) ? e.id() : DEFAULT_SKIN;
    }
    private void drawFace(GuiGraphicsExtractor ctx, String username, int x, int y, int size) {
        Identifier tex = skinTex(username);
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 8.0F, 8.0F, size, size, 8, 8, 64, 64);
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 40.0F, 8.0F, size, size, 8, 8, 64, 64);
    }
    private void drawFullSkinPreview(GuiGraphicsExtractor ctx, String username, int x, int y) {
        Identifier tex = skinTex(username);
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 16, y, 8.0F, 8.0F, 32, 32, 8, 8, 64, 64); // Head
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 16, y, 40.0F, 8.0F, 32, 32, 8, 8, 64, 64); // Hat
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 16, y + 32, 20.0F, 20.0F, 32, 48, 8, 12, 64, 64); // Torso
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 2, y + 32, 44.0F, 20.0F, 14, 48, 4, 12, 64, 64); // Left Arm
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 48, y + 32, 36.0F, 52.0F, 14, 48, 4, 12, 64, 64); // Right Arm
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 16, y + 80, 4.0F, 20.0F, 16, 48, 4, 12, 64, 64); // Left Leg
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x + 32, y + 80, 20.0F, 52.0F, 16, 48, 4, 12, 64, 64); // Right Leg
    }
    @Override
    protected void init() {
        wasLoggedIn = JoinsterClientMod.SOCIAL.loggedInUserId != null;
        int pw = Math.min(480, this.width - 24), px = (this.width - pw) / 2, cx = px + 96;
        if (!wasLoggedIn) {
            int bx = this.width / 2 - 110;
            input1 = new EditBox(this.font, bx, 84, 220, 20, Component.literal("User"));
            input1.setHint(Component.literal("Username"));
            if (this.minecraft != null) input1.setValue(this.minecraft.getUser().getName());
            this.addRenderableWidget(input1);
            input2 = new EditBox(this.font, bx, 110, 220, 20, Component.literal("Pass"));
            input2.setHint(Component.literal("Password")); this.addRenderableWidget(input2);
            redBtn(bx, 138, 106, 20, "§cLogin", b -> JoinsterClientMod.SOCIAL.login(input1.getValue(), input2.getValue(), false));
            redBtn(bx + 114, 138, 106, 20, "§cNew Account", b -> JoinsterClientMod.SOCIAL.login(input1.getValue(), input2.getValue(), true));
            redBtn(bx, 164, 220, 20, "Back", b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); });
            return;
        }
        String[] tabs = {"Social & Party", "Chat", "Wardrobe", "Insta-Mods", "Server Login", "Host World", "Guide"};
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            redBtn(px + 8, 34 + i * 23, 80, 20, (activeTab == i ? "§c► §f" : "") + tabs[i], b -> { activeTab = idx; rebuildWidgets(); });
        }
        redBtn(px + 8, 204, 80, 18, "Close", b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); });
        if (activeTab == 0) {
            input1 = new EditBox(this.font, cx, 36, 130, 18, Component.literal("Add"));
            input1.setHint(Component.literal("Friend username...")); this.addRenderableWidget(input1);
            redBtn(cx + 134, 36, 54, 18, "§c+ Friend", b -> { JoinsterClientMod.SOCIAL.friendAction("SEND", input1.getValue(), true); input1.setValue(""); });
            redBtn(cx + 192, 36, 66, 18, JoinsterClientMod.SOCIAL.activePartyId == null ? "§c+ Party" : "§aIn Party", b -> JoinsterClientMod.SOCIAL.partyAction("CREATE", "name", JoinsterClientMod.SOCIAL.loggedInUsername + "'s Party"));
            if (JoinsterClientMod.SOCIAL.pendingPartyInviteId != null) redBtn(cx + 262, 36, 95, 18, "§aJoin " + JoinsterClientMod.SOCIAL.pendingPartyInviteFrom, b -> { JoinsterClientMod.SOCIAL.partyAction("JOIN", "partyId", JoinsterClientMod.SOCIAL.pendingPartyInviteId); JoinsterClientMod.SOCIAL.pendingPartyInviteId = null; });
            int rowY = 74;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.relationStatus)) {
                    redBtn(cx + 145, rowY, 34, 16, "Chat", b -> { selectedFriendId = f.userId; selectedFriendName = f.username; partyChatMode = false; activeTab = 1; rebuildWidgets(); });
                    if (JoinsterClientMod.SOCIAL.activePartyId != null && !"OFFLINE".equals(f.presenceStatus)) redBtn(cx + 182, rowY, 44, 16, "§c+Party", b -> JoinsterClientMod.SOCIAL.partyAction("INVITE", "targetUserId", f.userId));
                    if (!"OFFLINE".equals(f.presenceStatus) && f.allowJoiningInWorld) redBtn(cx + 229, rowY, 44, 16, "§aJoin", b -> connectViaTunnel(f));
                    rowY += 22;
                } else if ("INCOMING".equals(f.relationStatus)) {
                    redBtn(cx + 160, rowY, 52, 16, "§aAccept", b -> JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.userId, false));
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            redBtn(cx, 36, 86, 18, (partyChatMode ? "§c► " : "") + "Party Chat", b -> { partyChatMode = true; rebuildWidgets(); });
            int fy = 58;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.relationStatus)) {
                    redBtn(cx, fy, 86, 18, (!partyChatMode && f.userId.equals(selectedFriendId) ? "§c► " : "") + f.username, b -> { selectedFriendId = f.userId; selectedFriendName = f.username; partyChatMode = false; rebuildWidgets(); });
                    fy += 20;
                }
            }
            input1 = new EditBox(this.font, chatX, 204, pw - 196 - 52, 18, Component.literal("Msg"));
            input1.setHint(Component.literal(partyChatMode ? "Message party..." : (selectedFriendName != null ? "Message " + selectedFriendName + "..." : "Pick a friend on left...")));
            this.addRenderableWidget(input1);
            redBtn(px + pw - 54, 204, 46, 18, "§cSend", b -> {
                if (!input1.getValue().isBlank()) {
                    if (partyChatMode) JoinsterClientMod.SOCIAL.partyAction("CHAT", "content", input1.getValue());
                    else if (selectedFriendId != null) JoinsterClientMod.SOCIAL.sendChatMessage(selectedFriendId, "DM", input1.getValue());
                    input1.setValue("");
                }
            });
        } else if (activeTab == 2) {
            List<File> skins = SkinManager.listLocalSkins();
            redBtn(cx + 12, 174, 20, 18, "<", b -> { if (!skins.isEmpty()) skinIdx = (skinIdx + skins.size() - 1) % skins.size(); });
            redBtn(cx + 46, 174, 20, 18, ">", b -> { if (!skins.isEmpty()) skinIdx = (skinIdx + 1) % skins.size(); });
            redBtn(cx, 196, 80, 18, "§cChange Skin", b -> { if (!skins.isEmpty()) SkinManager.applyAndUploadLocalSkin(skins.get(skinIdx % skins.size()), slimModel ? "slim" : "default"); });
            redBtn(cx + 95, 36, 105, 18, "Open Skins Folder", b -> { try { java.awt.Desktop.getDesktop().open(SkinManager.getSkinsDir().toFile()); } catch (Exception ignored) {} });
            redBtn(cx + 204, 36, 72, 18, slimModel ? "Arm: Slim" : "Arm: Wide", b -> { slimModel = !slimModel; rebuildWidgets(); });
        } else if (activeTab == 3) {
            input1 = new EditBox(this.font, cx, 36, 148, 18, Component.literal("Search"));
            input1.setHint(Component.literal("Search Modrinth/CF...")); this.addRenderableWidget(input1);
            redBtn(cx + 152, 36, 56, 18, "§cMods", b -> ModBrowserClient.search(input1.getValue(), "mod", this.minecraft != null ? this.minecraft.getLaunchedVersion() : "26.3"));
            redBtn(cx + 212, 36, 58, 18, "§cPacks", b -> ModBrowserClient.search(input1.getValue(), "resourcepack", this.minecraft != null ? this.minecraft.getLaunchedVersion() : "26.3"));
            if (ModBrowserClient.results.isEmpty() && !ModBrowserClient.loading) ModBrowserClient.search("", "mod", this.minecraft != null ? this.minecraft.getLaunchedVersion() : "26.3");
            int iy = 62;
            for (var item : ModBrowserClient.results) {
                redBtn(cx + 210, iy, 62, 18, "§c+ InstaAdd", b -> PackAndModManager.installCatalogItem(item));
                iy += 22; if (iy > 175) break;
            }
            if (selectedFriendId != null) {
                var packs = PackAndModManager.listFiles(PackAndModManager.getPacksDir(), ".zip");
                if (!packs.isEmpty()) redBtn(cx, 198, 134, 18, "§cSend Pack -> " + selectedFriendName, b -> PackAndModManager.sendFileToFriend(selectedFriendId, "PACK", packs.get(0)));
                var mods = PackAndModManager.listFiles(PackAndModManager.getModsDir(), ".jar");
                if (!mods.isEmpty()) redBtn(cx + 138, 198, 134, 18, "§cSend Mod -> " + selectedFriendName, b -> PackAndModManager.sendFileToFriend(selectedFriendId, "MOD", mods.get(0)));
            }
        } else if (activeTab == 4) {
            input1 = new EditBox(this.font, cx, 42, 160, 18, Component.literal("IP")); input1.setHint(Component.literal("play.pika-network.net")); this.addRenderableWidget(input1);
            input2 = new EditBox(this.font, cx, 66, 160, 18, Component.literal("Pass")); input2.setHint(Component.literal("/login password")); this.addRenderableWidget(input2);
            redBtn(cx, 90, 160, 20, "§cSave Encrypted Auto-Login", b -> { try { JoinsterClientMod.VAULT.savePassword(input1.getValue().trim(), input2.getValue().trim(), true); JoinsterClientMod.SOCIAL.showToast("Saved server auto-login!"); } catch (Exception ignored) {} });
        } else if (activeTab == 5) {
            redBtn(cx, 56, 210, 22, "§cHow to Host: Pause -> Open to LAN", b -> JoinsterClientMod.SOCIAL.showToast("Open any singleplayer world & click Open to LAN!"));
        } else {
            redBtn(cx, 80, 100, 20, "§cNext Tip ->", b -> { tutorialStep = (tutorialStep + 1) % 4; rebuildWidgets(); });
        }
    }
    @Override
    public void tick() {
        super.tick();
        boolean now = JoinsterClientMod.SOCIAL.loggedInUserId != null;
        if (now != wasLoggedIn) { wasLoggedIn = now; rebuildWidgets(); }
    }

    private void connectViaTunnel(FriendEntry friend) {
        try {
            int port = JoinsterClientMod.TUNNEL.startGuestLocalProxy(friend.userId);
            String addr = "127.0.0.1:" + port;
            if (this.minecraft != null) ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(addr), new ServerData(friend.username, addr, ServerData.Type.OTHER), false, null);
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Tunnel error: " + e.getMessage()); }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        int pw = Math.min(480, this.width - 24), px = (this.width - pw) / 2, cx = px + 96;
        ctx.fill(px, 10, px + pw, 232, 0xCC16161E);
        ctx.fill(px, 10, px + pw, 13, 0xFFE53935);
        super.extractRenderState(ctx, mx, my, delta);
        ctx.text(this.font, "§c♦ §fJOINSTER", px + 10, 18, 0xFFFFFFFF);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.lastStatusMessage, cx, 18, 0xFFFF8A80);
        if (!wasLoggedIn) {
            ctx.text(this.font, "Sign in with your Minecraft name to sync skins, parties & worlds", this.width / 2 - 145, 62, 0xFFEEEEEE);
            return;
        }
        drawFace(ctx, JoinsterClientMod.SOCIAL.loggedInUsername, px + pw - 96, 15, 14);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.loggedInUsername, px + pw - 78, 18, 0xFFFFFFFF);
        if (activeTab == 0) {
            String pInfo = JoinsterClientMod.SOCIAL.activePartyId != null ? "§cParty: §f" + JoinsterClientMod.SOCIAL.activePartyName + " (" + String.join(", ", JoinsterClientMod.SOCIAL.partyMembers) + ")" : "No active party - click + Party to group up!";
            ctx.text(this.font, pInfo, cx, 58, 0xFFEEEEEE);
            int rowY = 74;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.relationStatus) || "INCOMING".equals(f.relationStatus)) {
                    drawFace(ctx, f.username, cx, rowY, 14);
                    ctx.text(this.font, (!"OFFLINE".equals(f.presenceStatus) ? "§a● " : "§7● ") + f.username + (f.allowJoiningInWorld ? " §e[World]" : ""), cx + 18, rowY + 3, 0xFFFFFFFF);
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            ctx.fill(chatX - 4, 34, px + pw - 8, 200, 0x990D0D12);
            List<String> lines = partyChatMode ? JoinsterClientMod.SOCIAL.partyChatHistory : (selectedFriendId == null ? List.of("Pick a friend or Party Chat on the left!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int ly = 40;
            for (int i = Math.max(0, lines.size() - 10); i < lines.size(); i++) { ctx.text(this.font, lines.get(i), chatX + 2, ly, 0xFFFFFFFF); ly += 15; }
        } else if (activeTab == 2) {
            ctx.fill(cx + 4, 36, cx + 76, 170, 0x880D0D12);
            drawFullSkinPreview(ctx, JoinsterClientMod.SOCIAL.loggedInUsername, cx + 8, 40);
            List<File> skins = SkinManager.listLocalSkins();
            ctx.text(this.font, skins.isEmpty() ? "Drop .png skins in folder ->" : "Selected: " + skins.get(skinIdx % skins.size()).getName(), cx + 95, 64, 0xFFFFFFFF);
            ctx.text(this.font, "Use < > below preview, then click Change Skin!", cx + 95, 80, 0xFFCCCCCC);
        } else if (activeTab == 3) {
            int iy = 62;
            if (ModBrowserClient.loading) ctx.text(this.font, "Searching Modrinth...", cx, iy, 0xFFFFCC80);
            for (var item : ModBrowserClient.results) {
                ctx.fill(cx, iy, cx + 16, iy + 16, "mod".equals(item.projectType()) ? 0xFFE53935 : 0xFFAB47BC);
                ctx.text(this.font, "mod".equals(item.projectType()) ? "M" : "P", cx + 5, iy + 4, 0xFFFFFFFF);
                ctx.text(this.font, item.title() + " §7by " + item.author(), cx + 22, iy + 4, 0xFFFFFFFF);
                iy += 22; if (iy > 175) break;
            }
            if (selectedFriendId == null) ctx.text(this.font, "Tip: Click 'Chat' on a friend to unlock 1-click Send Pack/Mod!", cx, 198, 0xFFBBBBBB);
        } else if (activeTab == 5) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activeLanPort > 0 ? "§aHosting LIVE on port " + JoinsterClientMod.SOCIAL.activeLanPort : "Open a singleplayer world -> Pause -> Open to LAN", cx, 40, 0xFFFFFFFF);
        } else if (activeTab == 6) {
            String[] tips = {"1. Social & Party: Add friends (with player faces!) or click + Party.", "2. Chat: Roblox-style sidebar for Party Chat and Friend DMs.", "3. Insta-Mods: 1-click install mods/packs + Send directly to friends.", "4. Host World: Pause in singleplayer -> Open to LAN -> friends click Join!"};
            ctx.text(this.font, tips[tutorialStep], cx, 50, 0xFFFFFFFF);
        }
    }
}
        if (activeTab == 0) {
            String pInfo = JoinsterClientMod.SOCIAL.activePartyId != null ? "§cParty: §f" + JoinsterClientMod.SOCIAL.activePartyName + " (" + String.join(", ", JoinsterClientMod.SOCIAL.partyMembers) + ")" : "No active party - click + Party to group up!";
            ctx.text(this.font, pInfo, cx, 58, 0xFFEEEEEE);
            int rowY = 74;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.relationStatus) || "INCOMING".equals(f.relationStatus)) {
                    drawFace(ctx, f.username, cx, rowY, 14);
                    ctx.text(this.font, (!"OFFLINE".equals(f.presenceStatus) ? "§a● " : "§7● ") + f.username + (f.allowJoiningInWorld ? " §e[World]" : ""), cx + 18, rowY + 3, 0xFFFFFFFF);
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            ctx.fill(chatX - 4, 34, px + pw - 8, 200, 0x990D0D12);
            List<String> lines = partyChatMode ? JoinsterClientMod.SOCIAL.partyChatHistory : (selectedFriendId == null ? List.of("Pick a friend or Party Chat on the left!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int ly = 40;
            for (int i = Math.max(0, lines.size() - 10); i < lines.size(); i++) { ctx.text(this.font, lines.get(i), chatX + 2, ly, 0xFFFFFFFF); ly += 15; }
        }
        else if (activeTab == 2) {
            ctx.fill(cx + 4, 36, cx + 76, 170, 0x880D0D12);
            drawFullSkinPreview(ctx, JoinsterClientMod.SOCIAL.loggedInUsername, cx + 8, 40);
            List<File> skins = SkinManager.listLocalSkins();
            ctx.text(this.font, skins.isEmpty() ? "Drop .png skins in folder ->" : "Selected: " + skins.get(skinIdx % skins.size()).getName(), cx + 95, 64, 0xFFFFFFFF);
            ctx.text(this.font, "Use < > below preview, then click Change Skin!", cx + 95, 80, 0xFFCCCCCC);
        } else if (activeTab == 3) {
            int iy = 62;
            if (ModBrowserClient.loading) ctx.text(this.font, "Searching Modrinth...", cx, iy, 0xFFFFCC80);
            for (var item : ModBrowserClient.results) {
                ctx.fill(cx, iy, cx + 16, iy + 16, "mod".equals(item.projectType()) ? 0xFFE53935 : 0xFFAB47BC);
                ctx.text(this.font, "mod".equals(item.projectType()) ? "M" : "P", cx + 5, iy + 4, 0xFFFFFFFF);
                ctx.text(this.font, item.title() + " §7by " + item.author(), cx + 22, iy + 4, 0xFFFFFFFF);
                iy += 22; if (iy > 175) break;
            }
            if (selectedFriendId == null) ctx.text(this.font, "Tip: Click 'Chat' on a friend to unlock 1-click Send Pack/Mod!", cx, 198, 0xFFBBBBBB);
        } else if (activeTab == 5) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activeLanPort > 0 ? "§aHosting LIVE on port " + JoinsterClientMod.SOCIAL.activeLanPort : "Open a singleplayer world -> Pause -> Open to LAN", cx, 40, 0xFFFFFFFF);
        } else if (activeTab == 6) {
            String[] tips = {"1. Social & Party: Add friends (with player faces!) or click + Party.", "2. Chat: Roblox-style sidebar for Party Chat and Friend DMs.", "3. Insta-Mods: 1-click install mods/packs + Send directly to friends.", "4. Host World: Pause in singleplayer -> Open to LAN -> friends click Join!"};
            ctx.text(this.font, tips[tutorialStep], cx, 50, 0xFFFFFFFF);
        }
    }
}
