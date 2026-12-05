package com.joinster.fabric.skin;

import com.google.gson.JsonObject;
import com.joinster.fabric.JoinsterClientMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SkinManager {
    public record SkinEntry(Identifier id, String model) {}
    private static final Map<String, SkinEntry> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Identifier> CAPES = new ConcurrentHashMap<>(), BANNERS = new ConcurrentHashMap<>();
    private static final Set<String> REQUESTED = ConcurrentHashMap.newKeySet(), CAPE_REQ = ConcurrentHashMap.newKeySet();
    public static String localModel = "default";
    public static Identifier localPreviewId = null, localCapeId = null;

    public static void previewLocalFile(File f) { try { byte[] b = Files.readAllBytes(f.toPath()); NativeImage img = NativeImage.read(new ByteArrayInputStream(b)); Identifier id = Identifier.fromNamespaceAndPath("joinster", "preview/" + Math.abs(f.getName().hashCode())); Minecraft.getInstance().execute(() -> { Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img)); localPreviewId = id; }); } catch (Exception ignored) {} }
    public static Path getSkinsDir() { Path d = FabricLoader.getInstance().getGameDir().resolve("joinster_skins"); try { Files.createDirectories(d); } catch (Exception ignored) {} return d; }
    public static Path getCapesDir() { Path d = FabricLoader.getInstance().getGameDir().resolve("joinster_capes"); try { Files.createDirectories(d); } catch (Exception ignored) {} return d; }
    public static List<File> listLocalSkins() { File[] f = getSkinsDir().toFile().listFiles((d, n) -> n.toLowerCase().endsWith(".png")); if (f == null) return List.of(); Arrays.sort(f); return Arrays.asList(f); }
    public static List<File> listLocalCapes() { File[] f = getCapesDir().toFile().listFiles((d, n) -> n.toLowerCase().endsWith(".png")); if (f == null) return List.of(); Arrays.sort(f); return Arrays.asList(f); }
    public static void applyAndUploadLocalSkin(File pngFile, String model) {
        try {
            byte[] bytes = Files.readAllBytes(pngFile.toPath());
            if (bytes.length > 24576) { JoinsterClientMod.SOCIAL.showToast("Skin PNG max 24KB"); return; }
            localModel = "slim".equals(model) ? "slim" : "default";
            String b64 = Base64.getEncoder().encodeToString(bytes);
            if (JoinsterClientMod.SOCIAL.loggedInUsername != null) { registerSkinTexture(JoinsterClientMod.SOCIAL.loggedInUsername, b64, localModel); JsonObject p = new JsonObject(); p.addProperty("skinData", b64); p.addProperty("skinModel", localModel); JoinsterClientMod.SOCIAL.sendPacket("UPLOAD_SKIN", p); }
            registerSkinTexture(Minecraft.getInstance().getUser().getName(), b64, localModel);
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Skin error: " + e.getMessage()); }
    }
    public static void applyAndUploadLocalCape(File pngFile) {
        try {
            byte[] bytes = Files.readAllBytes(pngFile.toPath());
            if (bytes.length > 24576) { JoinsterClientMod.SOCIAL.showToast("Cape PNG max 24KB"); return; }
            String b64 = Base64.getEncoder().encodeToString(bytes);
            if (JoinsterClientMod.SOCIAL.loggedInUsername != null) { registerCapeTexture(JoinsterClientMod.SOCIAL.loggedInUsername, b64); JsonObject p = new JsonObject(); p.addProperty("capeData", b64); JoinsterClientMod.SOCIAL.sendPacket("UPLOAD_CAPE", p); }
            registerCapeTexture(Minecraft.getInstance().getUser().getName(), b64);
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Cape error: " + e.getMessage()); }
    }
    public static void registerSkinTexture(String user, String b64, String model) {
        Minecraft.getInstance().execute(() -> { try { NativeImage img = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(b64))); Identifier id = Identifier.fromNamespaceAndPath("joinster", "skins/" + user.toLowerCase().replaceAll("[^a-z0-9_]", "_") + "_" + System.currentTimeMillis()); Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img)); CACHE.put(user.toLowerCase(), new SkinEntry(id, model)); if (user.equalsIgnoreCase(JoinsterClientMod.SOCIAL.loggedInUsername) || user.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) localPreviewId = id; } catch (Exception ignored) {} });
    }
    public static void registerCapeTexture(String user, String b64) {
        Minecraft.getInstance().execute(() -> { try { NativeImage img = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(b64))); Identifier id = Identifier.fromNamespaceAndPath("joinster", "capes/" + user.toLowerCase().replaceAll("[^a-z0-9_]", "_") + "_" + System.currentTimeMillis()); Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img)); CAPES.put(user.toLowerCase(), id); if (user.equalsIgnoreCase(JoinsterClientMod.SOCIAL.loggedInUsername) || user.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) localCapeId = id; } catch (Exception ignored) {} });
    }
    public static Identifier getBannerTexture(String user, String b64) {
        if (b64 == null || b64.isEmpty()) return null;
        String k = user.toLowerCase() + "_" + b64.hashCode();
        if (!BANNERS.containsKey(k)) Minecraft.getInstance().execute(() -> { try { NativeImage img = NativeImage.read(new ByteArrayInputStream(Base64.getDecoder().decode(b64))); Identifier id = Identifier.fromNamespaceAndPath("joinster", "banners/" + Math.abs(k.hashCode())); Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img)); BANNERS.put(k, id); } catch (Exception ignored) {} });
        return BANNERS.get(k);
    }
    public static SkinEntry getSkinFor(String user) { if (user == null) return null; String k = user.toLowerCase(); SkinEntry e = CACHE.get(k); if (e == null && JoinsterClientMod.SOCIAL.loggedInUserId != null && REQUESTED.add(k)) { JsonObject p = new JsonObject(); p.addProperty("username", user); JoinsterClientMod.SOCIAL.sendPacket("GET_SKIN", p); } return e; }
    public static Identifier getCapeFor(String user) { if (user == null) return null; String k = user.toLowerCase(); Identifier id = CAPES.get(k); if (id == null && JoinsterClientMod.SOCIAL.loggedInUserId != null && CAPE_REQ.add(k)) { JsonObject p = new JsonObject(); p.addProperty("username", user); JoinsterClientMod.SOCIAL.sendPacket("GET_CAPE", p); } return id; }
}
