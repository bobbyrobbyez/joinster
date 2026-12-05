package com.joinster.fabric.files;

import com.google.gson.JsonObject;
import com.joinster.core.ModBrowserClient;
import com.joinster.fabric.JoinsterClientMod;
import com.joinster.fabric.skin.SkinManager;
import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;

public class PackAndModManager {
    public static volatile boolean restartRequired = false;
    public static volatile String lastDownloadedMod = "";
    public static final Map<String, Identifier> ICONS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<String> ICON_REQ = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static Identifier getIcon(ModBrowserClient.CatalogItem item) {
        if (item.iconUrl() == null || item.iconUrl().isEmpty()) return null;
        if (ICONS.containsKey(item.slug())) return ICONS.get(item.slug());
        if (ICON_REQ.add(item.slug())) {
            new Thread(() -> {
                try (InputStream in = URI.create(item.iconUrl()).toURL().openStream()) {
                    byte[] bytes = in.readAllBytes();
                    Minecraft.getInstance().execute(() -> {
                        try {
                            NativeImage img = NativeImage.read(new ByteArrayInputStream(bytes));
                            Identifier id = Identifier.fromNamespaceAndPath("joinster", "icons/" + item.slug().toLowerCase().replaceAll("[^a-z0-9_]", "_"));
                            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
                            ICONS.put(item.slug(), id);
                        } catch (Exception ignored) {}
                    });
                } catch (Exception ignored) {}
            }, "Joinster-Icon").start();
        }
        return null;
    }

    public static void installCatalogItem(ModBrowserClient.CatalogItem item) {
        new Thread(() -> {
            try {
                JoinsterClientMod.SOCIAL.showToast("Installing " + item.title() + "...");
                var res = ModBrowserClient.resolveDownload(item, Minecraft.getInstance().getLaunchedVersion());
                if ("skin".equals(res.projectType())) {
                    Path out = SkinManager.getSkinsDir().resolve(res.fileName().replaceAll("[^a-zA-Z0-9._-]", "_"));
                    try (InputStream in = URI.create(res.downloadUrl()).toURL().openStream()) { Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING); }
                    SkinManager.applyAndUploadLocalSkin(out.toFile(), "default");
                    JoinsterClientMod.SOCIAL.showToast("Equipped skin: " + res.title());
                    return;
                }
                Path dir = "resourcepack".equals(res.projectType()) ? getPacksDir() : getModsDir();
                Files.createDirectories(dir);
                String safeName = res.fileName().replaceAll("[^a-zA-Z0-9._-]", "_");
                try (InputStream in = URI.create(res.downloadUrl()).toURL().openStream()) { Files.copy(in, dir.resolve(safeName), StandardCopyOption.REPLACE_EXISTING); }
                if ("resourcepack".equals(res.projectType())) {
                    Minecraft mc = Minecraft.getInstance();
                    mc.execute(() -> { mc.getResourcePackRepository().reload(); mc.getResourcePackRepository().addPack("file/" + safeName); mc.reloadResourcePacks(); });
                    JoinsterClientMod.SOCIAL.showToast("Added pack: " + res.title());
                } else { lastDownloadedMod = safeName; restartRequired = true; JoinsterClientMod.SOCIAL.showToast("Installed " + res.title() + " (Restart!)"); }
            } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Install error: " + e.getMessage()); }
        }, "Joinster-InstaAdd").start();
    }
    public static Path getPacksDir() { return FabricLoader.getInstance().getGameDir().resolve("resourcepacks"); }
    public static Path getModsDir() { return FabricLoader.getInstance().getGameDir().resolve("mods"); }
    public static List<File> listFiles(Path dir, String ext) { File[] arr = dir.toFile().listFiles((d, n) -> n.toLowerCase().endsWith(ext)); if (arr == null) return List.of(); Arrays.sort(arr); return Arrays.asList(arr); }

    public static void sendFileToFriend(String targetUserId, String kind, File file) {
        new Thread(() -> {
            try {
                byte[] data = Files.readAllBytes(file.toPath());
                if (data.length > 10 * 1024 * 1024) { JoinsterClientMod.SOCIAL.showToast("File too large (max 10MB)"); return; }
                JsonObject p = new JsonObject(); p.addProperty("targetUserId", targetUserId); p.addProperty("kind", kind); p.addProperty("fileName", file.getName()); p.addProperty("fileBase64", Base64.getEncoder().encodeToString(data));
                JoinsterClientMod.SOCIAL.sendPacket("SEND_FILE_SHARE", p);
            } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Send failed: " + e.getMessage()); }
        }, "Joinster-FileSend").start();
    }

    public static void handleIncomingFile(String fromName, String kind, String rawName, String base64) {
        try {
            String safeName = new File(rawName).getName().replaceAll("[^a-zA-Z0-9._-]", "_");
            byte[] bytes = Base64.getDecoder().decode(base64);
            if ("PACK".equals(kind)) {
                Files.createDirectories(getPacksDir()); Files.write(getPacksDir().resolve(safeName), bytes);
                Minecraft mc = Minecraft.getInstance(); mc.execute(() -> { mc.getResourcePackRepository().reload(); mc.getResourcePackRepository().addPack("file/" + safeName); mc.reloadResourcePacks(); });
                JoinsterClientMod.SOCIAL.showToast("Applied pack from " + fromName + ": " + safeName);
            } else if ("MOD".equals(kind) && safeName.endsWith(".jar")) {
                Files.createDirectories(getModsDir()); Files.write(getModsDir().resolve(safeName), bytes);
                lastDownloadedMod = safeName; restartRequired = true; JoinsterClientMod.SOCIAL.showToast("Received mod " + safeName + " (Restart!)");
            }
        } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("File error: " + e.getMessage()); }
    }
}
