package com.joinster.fabric;

import com.joinster.core.AutoLoginVault;
import com.joinster.core.LanTunnelManager;
import com.joinster.core.SocialClient;
import com.joinster.fabric.gui.JoinsterHubScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class JoinsterClientMod implements ClientModInitializer {
    public static final SocialClient SOCIAL = new SocialClient();
    public static final LanTunnelManager TUNNEL = new LanTunnelManager(SOCIAL);
    public static AutoLoginVault VAULT;
    public static KeyBinding openHubKey;
    public static String backendUrl = "wss://joinster-backend.://onrender.com";

    public static void connectToBackend(String url) {
        SOCIAL.connect(url, packet -> {
            String type = packet.get("type").getAsString();
            if ("TUNNEL_DATA".equals(type)) {
                var p = packet.getAsJsonObject("payload");
                TUNNEL.handleGuestReceiveData(
                    p.get("connectionId").getAsString(),
                    p.get("dataBase64").getAsString()
                );
            }
        });
    }

    @Override
    public void onInitializeClient() {
        try {
            VAULT = new AutoLoginVault(FabricLoader.getInstance().getConfigDir(), "joinster-local-seed");
        } catch (Exception e) { e.printStackTrace(); }

        connectToBackend(JoinsterClientMod.backendUrl);

        openHubKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.joinster.open_hub", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, "category.joinster"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openHubKey.wasPressed()) {
                client.setScreen(new JoinsterHubScreen(client.currentScreen));
            }
        });
    }
}
