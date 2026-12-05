package com.joinster.fabric.mixin;

import com.joinster.fabric.skin.SkinManager;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {

    @Inject(method = "getSkinTexture", at = @At("HEAD"), cancellable = true)
    private void onGetSkinTexture(CallbackInfoReturnable<Identifier> cir) {
        String name = ((AbstractClientPlayerEntity) (Object) this).getGameProfile().getName();
        SkinManager.SkinEntry entry = SkinManager.getSkinFor(name);
        if (entry != null && entry.id() != null) {
            cir.setReturnValue(entry.id());
        }
    }

    @Inject(method = "getModel", at = @At("HEAD"), cancellable = true)
    private void onGetModel(CallbackInfoReturnable<String> cir) {
        String name = ((AbstractClientPlayerEntity) (Object) this).getGameProfile().getName();
        SkinManager.SkinEntry entry = SkinManager.getSkinFor(name);
        if (entry != null && entry.model() != null) {
            cir.setReturnValue(entry.model());
        }
    }
}
