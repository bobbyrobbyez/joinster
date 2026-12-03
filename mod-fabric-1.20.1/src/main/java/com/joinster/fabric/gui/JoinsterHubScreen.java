package com.joinster.fabric.gui;

import com.joinster.core.FriendEntry;
import com.joinster.fabric.JoinsterClientMod;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConnectScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;

public class JoinsterHubScreen extends Screen {
    private final Screen parent;
    private String activeTab = "FRIENDS";
    private TextFieldWidget inputField1, inputField2;
    private boolean allowJoiningInWorld = false;
    private String selectedFriendId = null, selectedFriendName = "None";

    public JoinsterHubScreen(Screen parent) {
        super(Text.literal("Joinster Social Hub"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int sx = 16, cx = 140;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> {
            if (this.client != null) this.client.setScreen(parent);
        }).dimensions(sx, this.height - 32, 110, 20).build());

        if (JoinsterClientMod.SOCIAL.loggedInUserId == null) {
            TextFieldWidget urlBox = new TextFieldWidget(this.textRenderer, cx, 34, 175, 18, Text.literal("URL"));
            urlBox.setMaxLength(200);
            urlBox.setText(JoinsterClientMod.backendUrl);
            this.addDrawableChild(urlBox);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Connect"), b -> {
                JoinsterClientMod.backendUrl = urlBox.getText().trim().replace("https://", "wss://").replace("http://", "ws://");
                JoinsterClientMod.connectToBackend(JoinsterClientMod.backendUrl);
            }).dimensions(cx + 180, 34, 60, 18).build());
            inputField1 = new TextFieldWidget(this.textRenderer, cx, 55, 160, 20, Text.literal("User"));
            inputField1.setPlaceholder(Text.literal("Joinster Username"));
            this.addDrawableChild(inputField1);
            inputField2 = new TextFieldWidget(this.textRenderer, cx, 83, 160, 20, Text.literal("Pass"));
            inputField2.setPlaceholder(Text.literal("Password"));
            this.addDrawableChild(inputField2);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Login"), b ->
                JoinsterClientMod.SOCIAL.login(inputField1.getText(), inputField2.getText(), false)).dimensions(cx, 112, 76, 20).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Register"), b ->
                JoinsterClientMod.SOCIAL.login(inputField1.getText(), inputField2.getText(), true)).dimensions(cx + 84, 112, 76, 20).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> this.clearAndInit()).dimensions(cx, 140, 160, 20).build());
            return;
        }

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Friends & Worlds"), b -> switchTab("FRIENDS")).dimensions(sx, 40, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Global Chat"), b -> switchTab("CHAT")).dimensions(sx, 66, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Server /login"), b -> switchTab("VAULT")).dimensions(sx, 92, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Host World"), b -> switchTab("HOST")).dimensions(sx, 118, 110, 20).build());
        if ("FRIENDS".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, 38, 140, 18, Text.literal("User"));
            inputField1.setPlaceholder(Text.literal("Friend username..."));
            this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Add"), b -> {
                JoinsterClientMod.SOCIAL.friendAction("REQUEST", inputField1.getText(), true);
                inputField1.setText("");
            }).dimensions(cx + 144, 38, 42, 18).build());
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Refresh"), b -> {
                JoinsterClientMod.SOCIAL.refreshFriends();
                this.clearAndInit();
            }).dimensions(cx + 190, 38, 54, 18).build());

            int ry = 66;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                if ("PENDING_INCOMING".equals(f.relationStatus)) {
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Accept"), b -> {
                        JoinsterClientMod.SOCIAL.friendAction("ACCEPT", f.userId, false);
                        this.clearAndInit();
                    }).dimensions(cx + 110, ry, 50, 16).build());
                } else {
                    int bx = cx + 95;
                    if (f.allowJoiningInWorld) {
                        this.addDrawableChild(ButtonWidget.builder(Text.literal("Join"), b -> joinFriendWorld(f)).dimensions(bx, ry, 34, 16).build());
                        bx += 36;
                    }
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Chat"), b -> { selectedFriendId = f.userId; selectedFriendName = f.username; switchTab("CHAT"); }).dimensions(bx, ry, 34, 16).build());
                    bx += 36;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Inv"), b -> JoinsterClientMod.SOCIAL.inviteFriend(f.userId)).dimensions(bx, ry, 26, 16).build());
                    bx += 28;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal(f.notifyOnline ? "Bell*" : "Bell"), b -> { JoinsterClientMod.SOCIAL.friendAction("TOGGLE_NOTIFY", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 32, 16).build());
                    bx += 34;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Stat"), b -> JoinsterClientMod.SOCIAL.requestStats(f.userId)).dimensions(bx, ry, 32, 16).build());
                    bx += 34;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Unf"), b -> { JoinsterClientMod.SOCIAL.friendAction("UNFRIEND", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 26, 16).build());
                    bx += 28;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Blk"), b -> { JoinsterClientMod.SOCIAL.friendAction("BLOCK", f.userId, false); this.clearAndInit(); }).dimensions(bx, ry, 26, 16).build());
                    bx += 28;
                    this.addDrawableChild(ButtonWidget.builder(Text.literal("Rpt"), b -> JoinsterClientMod.SOCIAL.reportUser(f.userId, "Report", "")).dimensions(bx, ry, 26, 16).build());
                }
                ry += 22;
            }
        } else if ("CHAT".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, this.height - 32, 210, 20, Text.literal("Msg"));
            inputField1.setPlaceholder(Text.literal("Message " + selectedFriendName + "..."));
            this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Send"), b -> {
                if (selectedFriendId != null) { JoinsterClientMod.SOCIAL.sendChatMessage(selectedFriendId, inputField1.getText()); inputField1.setText(""); }
            }).dimensions(cx + 216, this.height - 32, 55, 20).build());
        } else if ("VAULT".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, cx, 40, 150, 20, Text.literal("IP"));
            inputField1.setPlaceholder(Text.literal("play.server.net"));
            this.addDrawableChild(inputField1);
            inputField2 = new TextFieldWidget(this.textRenderer, cx, 68, 150, 20, Text.literal("Pass"));
            inputField2.setPlaceholder(Text.literal("/login password"));
            this.addDrawableChild(inputField2);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Save Encrypted"), b -> {
                try { JoinsterClientMod.VAULT.savePassword(inputField1.getText(), inputField2.getText(), true); inputField2.setText(""); } catch (Exception e) { e.printStackTrace(); }
            }).dimensions(cx, 96, 150, 20).build());
        } else if ("HOST".equals(activeTab)) {
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Allow Joining: " + (allowJoiningInWorld ? "ON" : "OFF")), b -> {
                allowJoiningInWorld = !allowJoiningInWorld;
                JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(allowJoiningInWorld, "Joinster World", "FRIENDS");
                this.clearAndInit();
            }).dimensions(cx, 40, 160, 20).build());
        }
    }

    private void joinFriendWorld(FriendEntry friend) {
        try {
            int port = JoinsterClientMod.TUNNEL.startGuestLocalProxy(friend.userId);
            String addr = "127.0.0.1:" + port;
            if (this.client != null) ConnectScreen.connect(this, this.client, ServerAddress.parse(addr), new ServerInfo(friend.username, addr, false), false);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void switchTab(String tab) { this.activeTab = tab; this.clearAndInit(); }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        this.renderBackground(ctx);
        ctx.fill(10, 10, 132, this.height - 10, 0xCC141418);
        ctx.fill(134, 10, this.width - 10, this.height - 10, 0xAA1E1E24);
        ctx.drawTextWithShadow(this.textRenderer, "§b§lJOINSTER", 22, 20, 0xFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "§e" + JoinsterClientMod.SOCIAL.lastStatusMessage, 144, 18, 0xFFFFFF);
        if (JoinsterClientMod.SOCIAL.loggedInUserId != null && "FRIENDS".equals(activeTab)) {
            int ry = 70;
            for (FriendEntry f : JoinsterClientMod.SOCIAL.friends) {
                String tag = "PENDING_INCOMING".equals(f.relationStatus) ? "§6[Req] " : ("IN_WORLD".equals(f.presenceStatus) ? "§a● " : ("ONLINE".equals(f.presenceStatus) ? "§2● " : "§7● "));
                ctx.drawTextWithShadow(this.textRenderer, tag + "§f" + f.username, 142, ry, 0xFFFFFF);
                ry += 22;
            }
        } else if ("CHAT".equals(activeTab)) {
            int cy = 42;
            for (String line : JoinsterClientMod.SOCIAL.chatHistory) { ctx.drawTextWithShadow(this.textRenderer, "§f" + line, 144, cy, 0xFFFFFF); cy += 12; }
        }
        super.render(ctx, mx, my, delta);
    }
}
