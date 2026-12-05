package com.joinster.fabric.skin;

import com.google.gson.JsonObject;
import com.joinster.fabric.JoinsterClientMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SkinManager {
    public record SkinEntry(ResourceLocation id, String model) {}
    private static final Map<String, SkinEntry> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> REQUESTED = ConcurrentHashMap.newKeySet();
    public static String localModel = "default";
    public static ResourceLocation localPreviewId = null;

    public static Path getSkinsDir() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("joinster_skins");
        try { Files.createDirectories(dir); } catch (Exception ignored) {}
        return dir;
    }

    public static List<File> listLocalSkins() {
        File[] files = getSkinsDir().toFile().listFiles((d, n) -> n.toLowerCase().endsWith(".png"));
        if (files == null) return List.of();
        Arrays.sort(files); return Arrays.asList(files);
    }

    public static void applyAndUploadLocalSkin(File pngFile, String model) {
        try {
            byte[] bytes = Files.readAllBytes(pngFile.toPath());
            if (bytes.length > 24576) { JoinsterClientMod.SOCIAL.lastStatusMessage = "Skin PNG too large (max 24KB)!"; return; }
            localModel = "slim".equals(model) ? "slim" : "default";
            String b64 = Base64.getEncoder().encodeToString(bytes);
            if (JoinsterClientMod.SOCIAL.loggedInUsername != null) {
                registerSkinTexture(JoinsterClientMod.SOCIAL.loggedInUsername, b64, localModel);
                JsonObject p = new JsonObject(); p.addProperty("skinData", b64); p.addProperty("skinModel", localModel);
                JoinsterClientMod.SOCIAL.sendPacket("UPLOAD_SKIN", p);
            }
            registerSkinTexture(Minecraft.getInstance().getUser().getName(), b64, localModel);
        } catch (Exception e) { JoinsterClientMod.SOCIAL.lastStatusMessage = "Failed to load skin: " + e.getMessage(); }
    }

    public static void registerSkinTexture(String username, String base64Png, String model) {
        Minecraft.getInstance().execute(() -> {
            try {
                NativeImage img = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(base64Png)));
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("joinster", "skins/" + username.toLowerCase().replaceAll("[^a-z0-9_]", "_") + "_" + System.currentTimeMillis());
                Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
                CACHE.put(username.toLowerCase(), new SkinEntry(id, model));
                if (username.equalsIgnoreCase(JoinsterClientMod.SOCIAL.loggedInUsername) || username.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) localPreviewId = id;
            } catch (Exception ignored) {}
        });
    }

    public static SkinEntry getSkinFor(String username) {
        if (username == null) return null;
        String key = username.toLowerCase();
        SkinEntry entry = CACHE.get(key);
        if (entry == null && REQUESTED.add(key) && JoinsterClientMod.SOCIAL.loggedInUserId != null) {
            JsonObject p = new JsonObject(); p.addProperty("username", username); JoinsterClientMod.SOCIAL.sendPacket("GET_SKIN", p);
        }
        return entry;
    }
}
