package com.joinster.fabric.mixin;

import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayer.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void onGetSkin(CallbackInfoReturnable<PlayerSkin> cir) {
        String name = ((AbstractClientPlayer) (Object) this).getGameProfile().name();
        SkinManager.SkinEntry entry = SkinManager.getSkinFor(name);
        net.minecraft.resources.Identifier capeId = SkinManager.getCapeFor(name);
        if ((entry != null && entry.id() != null) || capeId != null) {
            PlayerSkin orig = cir.getReturnValue();
            net.minecraft.world.entity.player.PlayerModelType model = entry != null && "slim".equals(entry.model()) ? net.minecraft.world.entity.player.PlayerModelType.SLIM : net.minecraft.world.entity.player.PlayerModelType.WIDE;
            cir.setReturnValue(new PlayerSkin((entry != null && entry.id() != null ? new ClientAsset.ResourceTexture(entry.id(), entry.id()) : orig.body()), (SkinManager.getCapeFor(name) != null ? new ClientAsset.ResourceTexture(SkinManager.getCapeFor(name), SkinManager.getCapeFor(name)) : orig.cape()), orig.elytra(), model, orig.secure()));
        }
    }
}
