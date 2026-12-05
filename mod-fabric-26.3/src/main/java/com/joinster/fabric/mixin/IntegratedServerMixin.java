package com.joinster.fabric.mixin;

import com.joinster.fabric.JoinsterClientMod;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(IntegratedServer.class)
public abstract class IntegratedServerMixin {
    @Inject(method = "publishServer", at = @At("HEAD"))
    private void onPublishHead(MinecraftServer.MultiplayerScope scope, boolean cheats, int port, CallbackInfoReturnable<Boolean> cir) {
        ((IntegratedServer) (Object) this).setUsesAuthentication(false);
    }
    @Inject(method = "publishServer", at = @At("RETURN"))
    private void onPublishReturn(MinecraftServer.MultiplayerScope scope, boolean cheats, int port, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            IntegratedServer s = (IntegratedServer) (Object) this;
            JoinsterClientMod.SOCIAL.activeLanPort = s.getPort() > 0 ? s.getPort() : port;
            JoinsterClientMod.SOCIAL.setAllowJoiningInWorld(true, s.getWorldData().getLevelName(), "FRIENDS");
        }
    }
}
