package com.joinster.fabric.skin;

import com.google.gson.JsonObject;
import com.joinster.fabric.JoinsterClientMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SkinManager {
    public record SkinEntry(Identifier id, String model) {}

    private static final Map<String, SkinEntry> CACHE = new ConcurrentHashMap<>();
    private static final Set<String> REQUESTED = ConcurrentHashMap.newKeySet();
    public static String localModel = "default";
    public static Identifier localPreviewId = null;

    public static Path getSkinsDir() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("joinster_skins");
        try { Files.createDirectories(dir); } catch (Exception ignored) {}
        return dir;
    }

    public static List<File> listLocalSkins() {
        File[] files = getSkinsDir().toFile().listFiles((d, name) -> name.toLowerCase().endsWith(".png"));
        if (files == null) return List.of();
        Arrays.sort(files);
        return Arrays.asList(files);
    }

    public static void applyAndUploadLocalSkin(File pngFile, String model) {
        try {
            byte[] bytes = Files.readAllBytes(pngFile.toPath());
            if (bytes.length > 24576) {
                JoinsterClientMod.SOCIAL.lastStatusMessage = "Skin PNG too large (max 24KB)!";
                return;
            }
            localModel = "slim".equals(model) ? "slim" : "default";
            String b64 = Base64.getEncoder().encodeToString(bytes);

            String myName = JoinsterClientMod.SOCIAL.loggedInUsername;
            if (myName != null) {
                registerSkinTexture(myName, b64, localModel);
                JsonObject p = new JsonObject();
                p.addProperty("skinData", b64);
                p.addProperty("skinModel", localModel);
                JoinsterClientMod.SOCIAL.sendPacket("UPLOAD_SKIN", p);
            }
            String mcName = MinecraftClient.getInstance().getSession().getUsername();
            if (mcName != null) registerSkinTexture(mcName, b64, localModel);
        } catch (Exception e) {
            JoinsterClientMod.SOCIAL.lastStatusMessage = "Failed to load skin: " + e.getMessage();
        }
    }

    public static void registerSkinTexture(String username, String base64Png, String model) {
        MinecraftClient.getInstance().execute(() -> {
            try {
                byte[] bytes = Base64.getDecoder().decode(base64Png);
                NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes));
                NativeImageBackedTexture tex = new NativeImageBackedTexture(img);
                String safe = username.toLowerCase().replaceAll("[^a-z0-9_]", "_");
                Identifier id = new Identifier("joinster", "skins/" + safe + "_" + System.currentTimeMillis());
                MinecraftClient.getInstance().getTextureManager().registerTexture(id, tex);
                CACHE.put(username.toLowerCase(), new SkinEntry(id, model));
                if (username.equalsIgnoreCase(JoinsterClientMod.SOCIAL.loggedInUsername)
                        || username.equalsIgnoreCase(MinecraftClient.getInstance().getSession().getUsername())) {
                    localPreviewId = id;
                }
            } catch (Exception ignored) {}
        });
    }

    public static SkinEntry getSkinFor(String username) {
        if (username == null) return null;
        String key = username.toLowerCase();
        SkinEntry entry = CACHE.get(key);
        if (entry == null && REQUESTED.add(key) && JoinsterClientMod.SOCIAL.loggedInUserId != null) {
            JsonObject p = new JsonObject();
            p.addProperty("username", username);
            JoinsterClientMod.SOCIAL.sendPacket("GET_SKIN", p);
        }
        return entry;
    }
}
