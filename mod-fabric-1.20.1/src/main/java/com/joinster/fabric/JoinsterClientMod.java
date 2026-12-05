package com.joinster.fabric;

import com.joinster.core.*;
import com.joinster.fabric.files.PackAndModManager;
import com.joinster.fabric.gui.JoinsterHubScreen;
import com.joinster.fabric.skin.SkinManager;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import java.util.stream.Collectors;

public class JoinsterClientMod implements ClientModInitializer {
    public static final SocialClient SOCIAL = new SocialClient();
    public static final LanTunnelManager TUNNEL = new LanTunnelManager(SOCIAL);
    public static final VoiceCallManager VOICE = new VoiceCallManager(SOCIAL);
    public static AutoLoginVault VAULT;
    public static KeyBinding openHubKey;
    public static String backendUrl = new String(java.util.Base64.getDecoder().decode("d3NzOi8vam9pbnN0ZXItYmFja2VuZC5vbnJlbmRlci5jb20v"));

    public static String detectModSetup() {
        String mcVer = MinecraftClient.getInstance().getGameVersion();
        String mods = FabricLoader.getInstance().getAllMods().stream()
            .map(m -> m.getMetadata().getId())
            .filter(id -> !id.startsWith("fabric-") && !id.equals("minecraft") && !id.equals("java") && !id.equals("fabricloader") && !id.equals("mixinextras"))
            .sorted().collect(Collectors.joining(", "));
        return "Fabric " + mcVer + " | Mods: " + (mods.isEmpty() ? "None" : mods);
    }
    public static void connectToBackend(String url) {
        SOCIAL.localModInfo = detectModSetup();
        SOCIAL.connect(url, packet -> {
            String type = packet.get("type").getAsString();
            var p = packet.has("payload") && packet.get("payload").isJsonObject() ? packet.getAsJsonObject("payload") : null;
            if ("TUNNEL_DATA".equals(type) && p != null) {
                String from = p.get("fromUserId").getAsString(), cid = p.get("connectionId").getAsString(), b64 = p.get("dataBase64").getAsString();
                if (SOCIAL.activeLanPort > 0) TUNNEL.handleIncomingTunnelData(from, cid, b64, SOCIAL.activeLanPort);
                else TUNNEL.handleGuestReceiveData(cid, b64);
            } else if ("SKIN_DATA".equals(type) && p != null) {
                SkinManager.registerSkinTexture(p.get("username").getAsString(), p.get("skinData").getAsString(), p.has("skinModel") ? p.get("skinModel").getAsString() : "default");
            } else if ("RECEIVE_FILE_SHARE".equals(type) && p != null) {
                PackAndModManager.handleIncomingFile(p.get("fromName").getAsString(), p.get("kind").getAsString(), p.get("fileName").getAsString(), p.get("fileBase64").getAsString());
            } else if ("VOICE_SIGNAL".equals(type) && p != null) {
                VOICE.handleSignal(p.get("fromId").getAsString(), p.get("fromName").getAsString(), p.get("signal").getAsString());
            } else if ("VOICE_AUDIO".equals(type) && p != null) {
                VOICE.handleIncomingAudio(p.get("fromId").getAsString(), p.get("audioBase64").getAsString());
            }
        });
    }

    @Override
    public void onInitializeClient() {
        SkinManager.getSkinsDir();
        SOCIAL.initSessionFile(FabricLoader.getInstance().getConfigDir().resolve("joinster_session.json"));
        try { VAULT = new AutoLoginVault(FabricLoader.getInstance().getConfigDir(), "joinster-local-seed"); } catch (Exception e) { e.printStackTrace(); }
        connectToBackend(backendUrl);
        openHubKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.joinster.open_hub", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.joinster"));
        ClientPlayConnectionEvents.JOIN.register((h, s, client) -> {
            ServerInfo info = client.getCurrentServerEntry();
            if (info != null && VAULT != null && VAULT.shouldAutoSend(info.address)) {
                new Thread(() -> {
                    try {
                        Thread.sleep(1500);
                        String pass = VAULT.getDecryptedPassword(info.address);
                        if (pass != null && !pass.isEmpty() && client.player != null) client.execute(() -> client.player.networkHandler.sendChatCommand("login " + pass));
                    } catch (Exception e) { e.printStackTrace(); }
                }, "Joinster-AutoLogin").start();
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> { if (SOCIAL.activeLanPort > 0) { SOCIAL.activeLanPort = -1; SOCIAL.setAllowJoiningInWorld(false, null, "FRIENDS"); } });
        ClientTickEvents.END_CLIENT_TICK.register(c -> { while (openHubKey.wasPressed()) c.setScreen(new JoinsterHubScreen(c.currentScreen)); });
    }
}
