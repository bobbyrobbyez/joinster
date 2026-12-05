package com.joinster.fabric.mixin;

import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void onGetSkinTextures(CallbackInfoReturnable<SkinTextures> cir) {
        String name = ((AbstractClientPlayerEntity) (Object) this).getGameProfile().getName();
        SkinManager.SkinEntry entry = SkinManager.getSkinFor(name);
        if (entry != null && entry.id() != null) {
            SkinTextures orig = cir.getReturnValue();
            SkinTextures.Model model = "slim".equals(entry.model()) ? SkinTextures.Model.SLIM : SkinTextures.Model.WIDE;
            cir.setReturnValue(new SkinTextures(entry.id(), orig.textureUrl(), orig.capeTexture(), orig.elytraTexture(), model, orig.secure()));
        }
    }
}
