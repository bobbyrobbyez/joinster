package com.joinster.fabric.mixin;

import com.joinster.fabric.JoinsterClientMod;
import net.minecraft.server.integrated.IntegratedServer;
import net.minecraft.world.GameMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {

    @Inject(method = "openToLan", at = @At("HEAD"))
    private void onOpenToLanHead(GameMode gameMode, boolean cheatsAllowed, int port, CallbackInfoReturnable<Boolean> cir) {
        ((IntegratedServer) (Object) this).setOnlineMode(false);
    }

    @Inject(method = "openToLan", at = @At("RETURN"))
    private void onOpenToLanReturn(GameMode gameMode, boolean cheatsAllowed, int port, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            IntegratedServer server = (IntegratedServer) (Object) this;
            int actualPort = server.getServerPort() > 0 ? server.getServerPort() : port;
            JoinsterClientMod.SOCIAL.activeLanPort = actualPort;
            JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(true, server.getSaveProperties().getLevelName(), "FRIENDS");
        }
    }
}
