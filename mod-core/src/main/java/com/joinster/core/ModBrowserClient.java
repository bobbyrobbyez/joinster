package com.joinster.core;

import com.google.gson.*;
import java.io.InputStreamReader;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ModBrowserClient {
    public record CatalogItem(String slug, String title, String author, String projectType, String iconUrl, String downloadUrl, String fileName) {}
    public static volatile List<CatalogItem> results = List.of();
    public static volatile boolean loading = false;

    public static void search(String query, String type, String mcVersion) {
        loading = true;
        new Thread(() -> {
            try {
                String qRaw = (query == null || query.isBlank()) ? "" : query.trim();
                if ("skin".equals(type)) {
                    List<String> names = qRaw.isEmpty() ? List.of("Technoblade", "Dream", "ClownPierce", "Sapnap", "Grian", "MumboJumbo") : List.of(qRaw);
                    List<CatalogItem> skins = new ArrayList<>();
                    for (String n : names) skins.add(new CatalogItem(n, n + " Skin", "MC-Heads", "skin", "https://mc-heads.net" + n + "/32", "https://mc-heads.net" + n, n + ".png"));
                    results = skins; return;
                }
                String facets = URLEncoder.encode("[[\"project_type:" + type + "\"]]", StandardCharsets.UTF_8);
                URL url = URI.create("https://modrinth.com" + URLEncoder.encode(qRaw, StandardCharsets.UTF_8) + "&facets=" + facets).toURL();
                HttpURLConnection conn = (HttpURLConnection) url.openConnection(); conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
                JsonObject root = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
                List<CatalogItem> list = new ArrayList<>();
                for (var el : root.getAsJsonArray("hits")) {
                    JsonObject h = el.getAsJsonObject();
                    list.add(new CatalogItem(h.get("slug").getAsString(), h.get("title").getAsString(), h.has("author") ? h.get("author").getAsString() : "Creator", type, h.has("icon_url") && !h.get("icon_url").isJsonNull() ? h.get("icon_url").getAsString() : "", "", ""));
                }
                results = list;
            } catch (Exception ignored) {} finally { loading = false; }
        }, "Joinster-ModSearch").start();
    }
    public static CatalogItem resolveDownload(CatalogItem item, String mcVersion) throws Exception {
        if ("skin".equals(item.projectType())) return item;
        String verParam = mcVersion != null && !mcVersion.isEmpty() ? "?game_versions=" + URLEncoder.encode("[\"" + mcVersion + "\"]", StandardCharsets.UTF_8) : "";
        HttpURLConnection conn = (HttpURLConnection) URI.create("https://modrinth.com" + item.slug() + "/version" + verParam).toURL().openConnection();
        conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
        JsonArray arr = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
        if (arr.isEmpty()) {
            conn = (HttpURLConnection) URI.create("https://modrinth.com" + item.slug() + "/version").toURL().openConnection();
            conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
            arr = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
        }
        JsonObject file = arr.get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject();
        return new CatalogItem(item.slug(), item.title(), item.author(), item.projectType(), item.iconUrl(), file.get("url").getAsString(), file.get("filename").getAsString());
    }
}
    public static CatalogItem resolveDownload(CatalogItem item, String mcVersion) throws Exception {
        if ("skin".equals(item.projectType())) return item;
        String verParam = mcVersion != null && !mcVersion.isEmpty() ? "?game_versions=" + URLEncoder.encode("[\"" + mcVersion + "\"]", StandardCharsets.UTF_8) : "";
        HttpURLConnection conn = (HttpURLConnection) URI.create("https://modrinth.com" + item.slug() + "/version" + verParam).toURL().openConnection();
        conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
        JsonArray arr = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
        if (arr.isEmpty()) {
            conn = (HttpURLConnection) URI.create("https://modrinth.com" + item.slug() + "/version").toURL().openConnection();
            conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
            arr = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonArray();
        }
        JsonObject file = arr.get(0).getAsJsonObject().getAsJsonArray("files").get(0).getAsJsonObject();
        return new CatalogItem(item.slug(), item.title(), item.author(), item.projectType(), item.iconUrl(), file.get("url").getAsString(), file.get("filename").getAsString());
    }
}
