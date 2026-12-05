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
                String q = URLEncoder.encode(query == null ? "" : query.trim(), StandardCharsets.UTF_8);
                String facets = URLEncoder.encode("[[\"project_type:" + type + "\"]]", StandardCharsets.UTF_8);
                URL url = URI.create("https://modrinth.com" + q + "&facets=" + facets).toURL();
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestProperty("User-Agent", "JoinsterMod/1.0");
                JsonObject root = JsonParser.parseReader(new InputStreamReader(conn.getInputStream())).getAsJsonObject();
                List<CatalogItem> list = new ArrayList<>();
                for (var el : root.getAsJsonArray("hits")) {
                    JsonObject h = el.getAsJsonObject();
                    String slug = h.get("slug").getAsString();
                    String title = h.get("title").getAsString();
                    String author = h.has("author") ? h.get("author").getAsString() : "Creator";
                    String icon = h.has("icon_url") && !h.get("icon_url").isJsonNull() ? h.get("icon_url").getAsString() : "";
                    list.add(new CatalogItem(slug, title, author, type, icon, "", ""));
                }
                results = list;
            } catch (Exception ignored) {} finally { loading = false; }
        }, "Joinster-ModSearch").start();
    }

    public static CatalogItem resolveDownload(CatalogItem item, String mcVersion) throws Exception {
        String verParam = mcVersion != null && !mcVersion.isEmpty() ? "?game_versions=" + URLEncoder.encode("[\"" + mcVersion + "\"]", StandardCharsets.UTF_8) : "";
        URL url = URI.create("https://modrinth.com" + item.slug() + "/version" + verParam).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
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
