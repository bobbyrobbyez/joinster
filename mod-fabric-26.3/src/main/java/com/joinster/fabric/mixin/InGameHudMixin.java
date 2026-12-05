package com.joinster.fabric.mixin;

import com.joinster.fabric.JoinsterClientMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
public class InGameHudMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void renderHudToast(GuiGraphicsExtractor ctx, net.minecraft.client.DeltaTracker tracker, CallbackInfo ci) {
        if ("DND".equals(JoinsterClientMod.SOCIAL.presenceMode)) return;
        if (System.currentTimeMillis() < JoinsterClientMod.SOCIAL.toastExpireMs && !JoinsterClientMod.SOCIAL.toastText.isEmpty()) {
            Minecraft mc = Minecraft.getInstance();
            int w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
            int tw = 195, tx = w - tw - 10, ty = h - 42;
            ctx.fill(tx, ty, tx + tw, ty + 24, 0xEE18181E);
            ctx.fill(tx, ty, tx + 3, ty + 24, 0xFFE53935);
            ctx.text(mc.font, JoinsterClientMod.SOCIAL.toastText, tx + 8, ty + 8, 0xFFFFFFFF);
        }
    }
}
