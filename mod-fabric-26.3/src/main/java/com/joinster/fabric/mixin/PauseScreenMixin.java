package com.joinster.fabric.mixin;

import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.gui.JoinsterHubScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
    protected PauseScreenMixin(Component title) { super(title); }
    @Inject(method = "init", at = @At("RETURN"))
    private void addPauseDock(CallbackInfo ci) {
        int rx = this.width - 106;
        this.addRenderableWidget(Button.builder(Component.literal("§c♦ §fJoinster Hub"), b -> openTab(0)).bounds(rx, 24, 98, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Chat & Party"), b -> openTab(1)).bounds(rx, 48, 98, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Wardrobe"), b -> openTab(2)).bounds(rx, 72, 98, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("World: " + JoinsterClientMod.SOCIAL.worldPrivacy), b -> {
            String next = "FRIENDS".equals(JoinsterClientMod.SOCIAL.worldPrivacy) ? "PUBLIC" : "FRIENDS";
            JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(JoinsterClientMod.SOCIAL.activeLanPort > 0, "Joinster World", next);
            b.setMessage(Component.literal("World: " + next));
        }).bounds(rx, 96, 98, 20).build());
    }
    private void openTab(int t) { if (this.minecraft != null) { JoinsterHubScreen s = new JoinsterHubScreen(this); s.setActiveTab(t); this.minecraft.gui.setScreen(s); } }
}
