package com.joinster.fabric.files;

import com.google.gson.JsonObject;
import com.joinster.fabric.JoinsterClientMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import java.io.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;

public class PackAndModManager {
    public static volatile boolean restartRequired = false;
    public static volatile String lastDownloadedMod = "";
    public static final Map<String, net.minecraft.resources.Identifier> ICONS = new java.util.concurrent.ConcurrentHashMap<>();
    public static void installCatalogItem(com.joinster.core.ModBrowserClient.CatalogItem item) {
        new Thread(() -> {
            try {
                JoinsterClientMod.SOCIAL.showToast("Installing " + item.title() + "...");
                var resolved = com.joinster.core.ModBrowserClient.resolveDownload(item, MinecraftClient.getInstance().getGameVersion());
                java.nio.file.Path dir = "resourcepack".equals(resolved.projectType()) ? getPacksDir() : getModsDir();
                java.nio.file.Files.createDirectories(dir);
                String safeName = resolved.fileName().replaceAll("[^a-zA-Z0-9._-]", "_");
                try (InputStream in = URI.create(resolved.downloadUrl()).toURL().openStream()) { java.nio.file.Files.copy(in, dir.resolve(safeName), StandardCopyOption.REPLACE_EXISTING); }
                if ("resourcepack".equals(resolved.projectType())) {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    mc.execute(() -> { mc.getResourcePackManager().scanPacks(); mc.getResourcePackManager().enable("file/" + safeName); mc.reloadResourcePacks(); });
                    JoinsterClientMod.SOCIAL.showToast("Added pack: " + item.title());
                } else { lastDownloadedMod = safeName; restartRequired = true; JoinsterClientMod.SOCIAL.showToast("Installed " + item.title() + " (Restart!)"); }
            } catch (Exception e) { JoinsterClientMod.SOCIAL.showToast("Install error: " + e.getMessage()); }
        }, "Joinster-InstaAdd").start();
    }

    public static Path getPacksDir() { return FabricLoader.getInstance().getGameDir().resolve("resourcepacks"); }
    public static Path getModsDir() { return FabricLoader.getInstance().getGameDir().resolve("mods"); }

    public static List<File> listFiles(Path dir, String ext) {
        File[] arr = dir.toFile().listFiles((d, n) -> n.toLowerCase().endsWith(ext));
        if (arr == null) return List.of();
        Arrays.sort(arr);
        return Arrays.asList(arr);
    }

    public static void sendFileToFriend(String targetUserId, String kind, File file) {
        new Thread(() -> {
            try {
                byte[] data = Files.readAllBytes(file.toPath());
                if (data.length > 10 * 1024 * 1024) { JoinsterClientMod.SOCIAL.lastStatusMessage = "File too large (max 10MB)!"; return; }
                JsonObject p = new JsonObject();
                p.addProperty("targetUserId", targetUserId);
                p.addProperty("kind", kind);
                p.addProperty("fileName", file.getName());
                p.addProperty("fileBase64", Base64.getEncoder().encodeToString(data));
                JoinsterClientMod.SOCIAL.sendPacket("SEND_FILE_SHARE", p);
            } catch (Exception e) { JoinsterClientMod.SOCIAL.lastStatusMessage = "Failed to send: " + e.getMessage(); }
        }, "Joinster-FileSend").start();
    }
    public static void handleIncomingFile(String fromName, String kind, String rawName, String base64) {
        try {
            String safeName = new File(rawName).getName().replaceAll("[^a-zA-Z0-9._-]", "_");
            byte[] bytes = Base64.getDecoder().decode(base64);
            if ("PACK".equals(kind)) {
                Files.createDirectories(getPacksDir());
                Files.write(getPacksDir().resolve(safeName), bytes);
                MinecraftClient mc = MinecraftClient.getInstance();
                mc.execute(() -> {
                    mc.getResourcePackManager().scanPacks();
                    mc.getResourcePackManager().enable("file/" + safeName);
                    mc.reloadResources();
                });
                JoinsterClientMod.SOCIAL.lastStatusMessage = "Applied texture pack from " + fromName + ": " + safeName;
            } else if ("MOD".equals(kind) && safeName.endsWith(".jar")) {
                Files.createDirectories(getModsDir());
                Files.write(getModsDir().resolve(safeName), bytes);
                lastDownloadedMod = safeName;
                restartRequired = true;
                JoinsterClientMod.SOCIAL.lastStatusMessage = "Received mod " + safeName + " from " + fromName + " - RESTART GAME!";
            }
        } catch (Exception e) { JoinsterClientMod.SOCIAL.lastStatusMessage = "File save error: " + e.getMessage(); }
    }

    public static void downloadModFromUrl(String urlStr) {
        new Thread(() -> {
            try {
                JoinsterClientMod.SOCIAL.lastStatusMessage = "Downloading mod...";
                URI uri = URI.create(urlStr.trim());
                String pathName = new File(uri.getPath()).getName();
                String safeName = (pathName.endsWith(".jar") ? pathName : "joinster_mod_" + System.currentTimeMillis() + ".jar").replaceAll("[^a-zA-Z0-9._-]", "_");
                try (InputStream in = uri.toURL().openStream()) {
                    Files.createDirectories(getModsDir());
                    Files.copy(in, getModsDir().resolve(safeName), StandardCopyOption.REPLACE_EXISTING);
                }
                lastDownloadedMod = safeName;
                restartRequired = true;
                JoinsterClientMod.SOCIAL.lastStatusMessage = "Downloaded " + safeName + "! Restart Minecraft to load it.";
            } catch (Exception e) { JoinsterClientMod.SOCIAL.lastStatusMessage = "Download failed: " + e.getMessage(); }
        }, "Joinster-ModDownload").start();
    }
}
