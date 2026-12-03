package com.joinster.fabric.gui;

import com.joinster.fabric.JoinsterClientMod;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class JoinsterHubScreen extends Screen {
    private final Screen parent;
    private String activeTab = "FRIENDS";
    private TextFieldWidget inputField1;
    private TextFieldWidget inputField2;
    private boolean allowJoiningInWorld = false;

    public JoinsterHubScreen(Screen parent) {
        super(Text.literal("Joinster Social Hub"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int sidebarX = 16;
        int contentX = 140;

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Friends & Worlds"), b -> switchTab("FRIENDS")).dimensions(sidebarX, 40, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Global Chat"), b -> switchTab("CHAT")).dimensions(sidebarX, 66, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Server /login"), b -> switchTab("VAULT")).dimensions(sidebarX, 92, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Host World"), b -> switchTab("HOST")).dimensions(sidebarX, 118, 110, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> {
            if (this.client != null) this.client.setScreen(parent);
        }).dimensions(sidebarX, this.height - 32, 110, 20).build());

        if ("FRIENDS".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, contentX, 40, 160, 20, Text.literal("Username"));
            inputField1.setPlaceholder(Text.literal("Enter friend username..."));
            this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Add Friend"), b -> {
                JoinsterClientMod.SOCIAL.friendAction("REQUEST", inputField1.getText(), true);
                inputField1.setText("");
            }).dimensions(contentX + 166, 40, 80, 20).build());
        } else if ("CHAT".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, contentX, this.height - 32, 220, 20, Text.literal("Message"));
            inputField1.setPlaceholder(Text.literal("Type a message..."));
            this.addDrawableChild(inputField1);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Send"), b -> {
                JoinsterClientMod.SOCIAL.sendChatMessage("selected-friend-id", inputField1.getText());
                inputField1.setText("");
            }).dimensions(contentX + 226, this.height - 32, 60, 20).build());
        } else if ("VAULT".equals(activeTab)) {
            inputField1 = new TextFieldWidget(this.textRenderer, contentX, 40, 150, 20, Text.literal("Server IP"));
            inputField1.setPlaceholder(Text.literal("play.server.net"));
            this.addDrawableChild(inputField1);
            inputField2 = new TextFieldWidget(this.textRenderer, contentX, 68, 150, 20, Text.literal("Password"));
            inputField2.setPlaceholder(Text.literal("Server /login password"));
            this.addDrawableChild(inputField2);
            this.addDrawableChild(ButtonWidget.builder(Text.literal("Save Encrypted"), b -> {
                try {
                    JoinsterClientMod.VAULT.savePassword(inputField1.getText(), inputField2.getText(), true);
                    inputField2.setText("");
                } catch (Exception e) { e.printStackTrace(); }
            }).dimensions(contentX, 96, 150, 20).build());
        } else if ("HOST".equals(activeTab)) {
            String label = allowJoiningInWorld ? "Allow Joining: ON" : "Allow Joining: OFF";
            this.addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> {
                allowJoiningInWorld = !allowJoiningInWorld;
                JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(allowJoiningInWorld, "My Survival World", "FRIENDS");
                this.clearAndInit();
            }).dimensions(contentX, 40, 160, 20).build());
        }
    }

    private void switchTab(String tab) {
        this.activeTab = tab;
        this.clearAndInit();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        context.fill(10, 10, 132, this.height - 10, 0xCC141418);
        context.fill(134, 10, this.width - 10, this.height - 10, 0xAA1E1E24);
        context.drawTextWithShadow(this.textRenderer, "§b§lJOINSTER", 22, 20, 0xFFFFFF);
        context.drawTextWithShadow(this.textRenderer, "§7Tab: §f" + activeTab, 144, 20, 0xFFFFFF);
        super.render(context, mouseX, mouseY, delta);
    }
}
