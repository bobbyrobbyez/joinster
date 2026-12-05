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
import net.minecraft.util.Util;
import java.io.File;
import java.util.*;

public class JoinsterHubScreen extends Screen {
    private static final Identifier DEFAULT_FACE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");
    private final Screen parent;
    private int activeTab = 0, tutorialStep = 0; // 0:Friends&Party, 1:Chat, 2:Wardrobe, 3:Store&Send, 4:Vault, 5:Host, 6:Guide
    private boolean wasLoggedIn = false, partyChatMode = false;
    private String selectedFriendId = null, selectedFriendName = null;
    private EditBox input1, input2;

    public JoinsterHubScreen(Screen parent) { super(Component.literal("Joinster")); this.parent = parent; }
    public void setActiveTab(int t) { this.activeTab = t; }
    private void redBtn(int x, int y, int w, int h, String label, Button.OnPress act) {
        this.addRenderableWidget(Button.builder(Component.literal(label), act).bounds(x, y, w, h).build());
    }
    private void drawFace(GuiGraphicsExtractor ctx, String username, int x, int y, int size) {
        SkinManager.SkinEntry e = SkinManager.getSkinFor(username);
        Identifier tex = (e != null && e.id() != null) ? e.id() : DEFAULT_FACE;
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 8.0F, 8.0F, size, size, 8, 8, 64, 64);
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 40.0F, 8.0F, size, size, 8, 8, 64, 64);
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
            redBtn(px + 8, 36 + i * 24, 80, 20, (activeTab == i ? "§c► §f" : "") + tabs[i], b -> { activeTab = idx; rebuildWidgets(); });
        }
        redBtn(px + 8, 210, 80, 18, "Close", b -> { if (this.minecraft != null) this.minecraft.gui.setScreen(parent); });
        if (activeTab == 0) {
            input1 = new EditBox(this.font, cx, 36, 130, 18, Component.literal("Add"));
            input1.setHint(Component.literal("Friend username...")); this.addRenderableWidget(input1);
            redBtn(cx + 134, 36, 54, 18, "§c+ Friend", b -> { JoinsterClientMod.SOCIAL.friendAction("SEND", input1.getValue()); input1.setValue(""); });
            redBtn(cx + 192, 36, 66, 18, JoinsterClientMod.SOCIAL.activePartyId == null ? "§c+ Party" : "§aIn Party", b -> { JoinsterClientMod.SOCIAL.partyAction("CREATE", "name", JoinsterClientMod.SOCIAL.loggedInUsername + "'s Party"); });
            if (JoinsterClientMod.SOCIAL.pendingPartyInviteId != null) {
                redBtn(cx + 262, 36, 95, 18, "§aJoin " + JoinsterClientMod.SOCIAL.pendingPartyInviteFrom, b -> { JoinsterClientMod.SOCIAL.partyAction("JOIN", "partyId", JoinsterClientMod.SOCIAL.pendingPartyInviteId); JoinsterClientMod.SOCIAL.pendingPartyInviteId = null; });
            }
            int rowY = 74;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.status)) {
                    redBtn(cx + 145, rowY, 34, 16, "Chat", b -> { selectedFriendId = f.userId; selectedFriendName = f.username; partyChatMode = false; activeTab = 1; rebuildWidgets(); });
                    if (JoinsterClientMod.SOCIAL.activePartyId != null && f.online) redBtn(cx + 182, rowY, 44, 16, "§c+Party", b -> JoinsterClientMod.SOCIAL.partyAction("INVITE", "targetUserId", f.userId));
                    if (f.online && f.hostingLan) redBtn(cx + 229, rowY, 44, 16, "§aJoin", b -> connectViaTunnel(f));
                    rowY += 22;
                } else if ("INCOMING".equals(f.status)) {
                    redBtn(cx + 160, rowY, 52, 16, "§aAccept", b -> JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.username));
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            redBtn(cx, 36, 86, 18, (partyChatMode ? "§c► " : "") + "Party Chat", b -> { partyChatMode = true; rebuildWidgets(); });
            int fy = 58;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.status)) {
                    redBtn(cx, fy, 86, 18, (!partyChatMode && f.userId.equals(selectedFriendId) ? "§c► " : "") + f.username, b -> { selectedFriendId = f.userId; selectedFriendName = f.username; partyChatMode = false; rebuildWidgets(); });
                    fy += 20;
                }
            }
            input1 = new EditBox(this.font, chatX, 206, pw - 196 - 52, 18, Component.literal("Msg"));
            input1.setHint(Component.literal(partyChatMode ? "Message party..." : (selectedFriendName != null ? "Message " + selectedFriendName + "..." : "Pick a friend on left...")));
            this.addRenderableWidget(input1);
            redBtn(px + pw - 54, 206, 46, 18, "§cSend", b -> {
                if (!input1.getValue().isBlank()) {
                    if (partyChatMode) JoinsterClientMod.SOCIAL.partyAction("CHAT", "content", input1.getValue());
                    else if (selectedFriendId != null) JoinsterClientMod.SOCIAL.sendDm(selectedFriendId, selectedFriendName, input1.getValue());
                    input1.setValue("");
                }
            });
        } else if (activeTab == 2) {
            redBtn(cx, 36, 118, 18, "Open Skins Folder", b -> { try { java.awt.Desktop.getDesktop().open(SkinManager.getSkinsDir().toFile()); } catch (Exception ignored) {} });
            redBtn(cx + 122, 36, 56, 18, "Refresh", b -> rebuildWidgets());
            int sy = 62;
            for (File f : SkinManager.listLocalSkins()) {
                redBtn(cx + 135, sy, 48, 16, "§cClassic", b -> SkinManager.applyAndUploadLocalSkin(f, "default"));
                redBtn(cx + 186, sy, 44, 16, "§cSlim", b -> SkinManager.applyAndUploadLocalSkin(f, "slim"));
                sy += 20; if (sy > 205) break;
            }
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
            redBtn(cx, 90, 160, 20, "§cSave Encrypted Auto-Login", b -> { if (JoinsterClientMod.VAULT != null) { JoinsterClientMod.VAULT.saveServerPassword(input1.getValue().trim(), input2.getValue().trim(), true); JoinsterClientMod.SOCIAL.showToast("Saved server auto-login!"); } });
        } else if (activeTab == 5) {
            redBtn(cx, 56, 210, 22, "§cHow to Host: Pause -> Open to LAN", b -> JoinsterClientMod.SOCIAL.showToast("Open any singleplayer world & click Open to LAN!"));
        } else {
            redBtn(cx, 175, 100, 20, "§cNext Tip ->", b -> { tutorialStep = (tutorialStep + 1) % 4; rebuildWidgets(); });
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
            int port = JoinsterClientMod.TUNNEL.startGuestProxy(friend.userId);
            String addr = "127.0.0.1:" + port;
            if (this.minecraft != null) ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(addr), new ServerData(friend.username, addr, ServerData.Type.OTHER), false, null);
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Tunnel error: " + e.getMessage()); }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mx, int my, float delta) {
        super.extractRenderState(ctx, mx, my, delta);
        int pw = Math.min(480, this.width - 24), px = (this.width - pw) / 2, cx = px + 96;
        ctx.fill(px, 10, px + pw, 232, 0xEE14141A);
        ctx.fill(px, 10, px + pw, 13, 0xFFE53935);
        ctx.text(this.font, "§c♦ §fJOINSTER", px + 10, 18, 0xFFFFFFFF);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.lastStatusMessage, cx, 18, 0xFFFF7961);
        if (!wasLoggedIn) {
            ctx.text(this.font, "Sign in with your Minecraft name to sync skins, parties & worlds", this.width / 2 - 145, 62, 0xFFCCCCCC);
            return;
        }
        drawFace(ctx, JoinsterClientMod.SOCIAL.loggedInUsername, px + 8, 186, 16);
        ctx.text(this.font, JoinsterClientMod.SOCIAL.loggedInUsername, px + 28, 190, 0xFFFFFFFF);
        if (activeTab == 0) {
            String pInfo = JoinsterClientMod.SOCIAL.activePartyId != null ? "§cParty: §f" + JoinsterClientMod.SOCIAL.activePartyName + " (" + String.join(", ", JoinsterClientMod.SOCIAL.partyMembers) + ")" : "No active party - click + Party to group up!";
            ctx.text(this.font, pInfo, cx, 58, 0xFFEEEEEE);
            int rowY = 74;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("ACCEPTED".equals(f.status) || "INCOMING".equals(f.status)) {
                    drawFace(ctx, f.username, cx, rowY, 14);
                    ctx.text(this.font, (f.online ? "§a● " : "§7● ") + f.username + (f.hostingLan ? " §e[World]" : ""), cx + 18, rowY + 3, 0xFFFFFFFF);
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            ctx.fill(chatX - 4, 34, px + pw - 8, 202, 0x990D0D12);
            List<String> lines = partyChatMode ? JoinsterClientMod.SOCIAL.partyChatHistory : (selectedFriendId == null ? List.of("Pick a friend or Party Chat on the left!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int ly = 40;
            for (int i = Math.max(0, lines.size() - 10); i < lines.size(); i++) { ctx.text(this.font, lines.get(i), chatX + 2, ly, 0xFFFFFFFF); ly += 15; }
        } else if (activeTab == 2) {
            int sy = 62;
            for (File f : SkinManager.listLocalSkins()) { ctx.text(this.font, f.getName(), cx, sy + 4, 0xFFFFFFFF); sy += 20; if (sy > 205) break; }
        } else if (activeTab == 3) {
            int iy = 62;
            if (ModBrowserClient.loading) ctx.text(this.font, "Searching Modrinth...", cx, iy, 0xFFFFCC80);
            for (var item : ModBrowserClient.results) {
                ctx.fill(cx, iy, cx + 16, iy + 16, "mod".equals(item.projectType()) ? 0xFFE53935 : 0xFFAB47BC);
                ctx.text(this.font, "mod".equals(item.projectType()) ? "M" : "P", cx + 5, iy + 4, 0xFFFFFFFF);
                ctx.text(this.font, item.title() + " §7by " + item.author(), cx + 22, iy + 4, 0xFFFFFFFF);
                iy += 22; if (iy > 175) break;
            }
            if (selectedFriendId == null) ctx.text(this.font, "Tip: Click 'Chat' on a friend to unlock 1-click Send Pack/Mod!", cx, 198, 0xFFAAAAAA);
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
                if ("ACCEPTED".equals(f.status) || "INCOMING".equals(f.status)) {
                    drawFace(ctx, f.username, cx, rowY, 14);
                    ctx.text(this.font, (f.online ? "§a● " : "§7● ") + f.username + (f.hostingLan ? " §e[World]" : ""), cx + 18, rowY + 3, 0xFFFFFFFF);
                    rowY += 22;
                }
            }
        } else if (activeTab == 1) {
            int chatX = cx + 92;
            ctx.fill(chatX - 4, 34, px + pw - 8, 202, 0x990D0D12);
            List<String> lines = partyChatMode ? JoinsterClientMod.SOCIAL.partyChatHistory : (selectedFriendId == null ? List.of("Pick a friend or Party Chat on the left!") : JoinsterClientMod.SOCIAL.dmHistory.getOrDefault(selectedFriendId, List.of("No messages yet - say hi!")));
            int ly = 40;
            for (int i = Math.max(0, lines.size() - 10); i < lines.size(); i++) { ctx.text(this.font, lines.get(i), chatX + 2, ly, 0xFFFFFFFF); ly += 15; }
        } else if (activeTab == 2) {
            int sy = 62;
            for (File f : SkinManager.listLocalSkins()) { ctx.text(this.font, f.getName(), cx, sy + 4, 0xFFFFFFFF); sy += 20; if (sy > 205) break; }
        } else if (activeTab == 3) {
            int iy = 62;
            if (ModBrowserClient.loading) ctx.text(this.font, "Searching Modrinth...", cx, iy, 0xFFFFCC80);
            for (var item : ModBrowserClient.results) {
                ctx.fill(cx, iy, cx + 16, iy + 16, "mod".equals(item.projectType()) ? 0xFFE53935 : 0xFFAB47BC);
                ctx.text(this.font, "mod".equals(item.projectType()) ? "M" : "P", cx + 5, iy + 4, 0xFFFFFFFF);
                ctx.text(this.font, item.title() + " §7by " + item.author(), cx + 22, iy + 4, 0xFFFFFFFF);
                iy += 22; if (iy > 175) break;
            }
            if (selectedFriendId == null) ctx.text(this.font, "Tip: Click 'Chat' on a friend to unlock 1-click Send Pack/Mod!", cx, 198, 0xFFAAAAAA);
        } else if (activeTab == 5) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activeLanPort > 0 ? "§aHosting LIVE on port " + JoinsterClientMod.SOCIAL.activeLanPort : "Open a singleplayer world -> Pause -> Open to LAN", cx, 40, 0xFFFFFFFF);
        } else if (activeTab == 6) {
            String[] tips = {"1. Social & Party: Add friends (with player faces!) or click + Party.", "2. Chat: Roblox-style sidebar for Party Chat and Friend DMs.", "3. Insta-Mods: 1-click install mods/packs + Send directly to friends.", "4. Host World: Pause in singleplayer -> Open to LAN -> friends click Join!"};
            ctx.text(this.font, tips[tutorialStep], cx, 50, 0xFFFFFFFF);
        }
    }
}
            }
            if (selectedFriendId == null) ctx.text(this.font, "Tip: Click 'Chat' on a friend to unlock 1-click Send Pack/Mod!", cx, 198, 0xFFAAAAAA);
        } else if (activeTab == 5) {
            ctx.text(this.font, JoinsterClientMod.SOCIAL.activeLanPort > 0 ? "§aHosting LIVE on port " + JoinsterClientMod.SOCIAL.activeLanPort : "Open a singleplayer world -> Pause -> Open to LAN", cx, 40, 0xFFFFFFFF);
        } else if (activeTab == 6) {
            String[] tips = {"1. Social & Party: Add friends (with player faces!) or click + Party.", "2. Chat: Roblox-style sidebar for Party Chat and Friend DMs.", "3. Insta-Mods: 1-click install mods/packs + Send directly to friends.", "4. Host World: Pause in singleplayer -> Open to LAN -> friends click Join!"};
            ctx.text(this.font, tips[tutorialStep], cx, 50, 0xFFFFFFFF);
        }
    }
}
