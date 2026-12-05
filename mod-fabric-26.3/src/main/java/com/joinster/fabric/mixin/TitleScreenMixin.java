package com.joinster.fabric.mixin;

import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.gui.JoinsterHubScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
    protected TitleScreenMixin(Component title) { super(title); }
    @Inject(method = "init", at = @At("RETURN"))
    private void addJoinsterSideDock(CallbackInfo ci) {
        int rx = this.width - 96;
        this.addRenderableWidget(Button.builder(Component.literal("§c♦ §fJoinster"), b -> openTab(0)).bounds(rx, 24, 88, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Host World"), b -> openTab(5)).bounds(rx, 48, 88, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Social & Party"), b -> openTab(0)).bounds(rx, 72, 88, 20).build());
        this.addRenderableWidget(Button.builder(Component.literal("Wardrobe"), b -> openTab(2)).bounds(12, this.height - 42, 78, 20).build());
    }
    private void openTab(int tab) {
        if (this.minecraft != null) { JoinsterHubScreen s = new JoinsterHubScreen(this); s.setActiveTab(tab); this.minecraft.gui.setScreen(s); }
    }
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void renderJoinsterToasts(GuiGraphicsExtractor ctx, int mx, int my, float delta, CallbackInfo ci) {
        if (System.currentTimeMillis() < JoinsterClientMod.SOCIAL.toastExpireMs && !JoinsterClientMod.SOCIAL.toastText.isEmpty()) {
            int tw = 190, tx = this.width - tw - 10, ty = this.height - 34;
            ctx.fill(tx, ty, tx + tw, ty + 24, 0xEE18181E);
            ctx.fill(tx, ty, tx + 3, ty + 24, 0xFFE53935);
            ctx.text(this.font, JoinsterClientMod.SOCIAL.toastText, tx + 8, ty + 8, 0xFFFFFFFF);
        }
    }
}
