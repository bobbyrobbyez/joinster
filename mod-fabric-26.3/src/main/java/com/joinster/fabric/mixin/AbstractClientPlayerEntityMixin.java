package com.joinster.fabric.mixin;

import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void onGetSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        String name = ((AbstractClientPlayer) (Object) this).getGameProfile().getName();
        SkinManager.SkinEntry entry = SkinManager.getSkinFor(name);
        if (entry != null && entry.id() != null) {
            PlayerSkin orig = cir.getReturnValue();
            PlayerSkin.Model model = "slim".equals(entry.model()) ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
            cir.setReturnValue(new PlayerSkin(new ClientAsset.ResourceTexture(entry.id(), entry.id()), orig.cape(), orig.elytra(), model, orig.secure()));
        }
    }
}
