package com.joinster.core;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class AutoLoginVault {
    private static final Gson GSON = new Gson();
    private final Path storageFile;
    private final SecretKeySpec secretKey;
    private Map<String, ServerCredential> entries = new HashMap<>();

    public static class ServerCredential {
        public String encryptedPassword;
        public boolean autoSendOnJoin;
    }

    public AutoLoginVault(Path configDir, String userSecretSeed) throws Exception {
        this.storageFile = configDir.resolve("joinster_vault.json");
        byte[] key = MessageDigest.getInstance("SHA-256")
                .digest(userSecretSeed.getBytes(StandardCharsets.UTF_8));
        this.secretKey = new SecretKeySpec(Arrays.copyOf(key, 16), "AES");
        load();
    }

    public void savePassword(String serverIp, String rawPassword, boolean autoSend) throws Exception {
        ServerCredential cred = new ServerCredential();
        cred.encryptedPassword = encrypt(rawPassword);
        cred.autoSendOnJoin = autoSend;
        entries.put(serverIp.toLowerCase(), cred);
        Files.writeString(storageFile, GSON.toJson(entries));
    }

    public String getDecryptedPassword(String serverIp) throws Exception {
        ServerCredential cred = entries.get(serverIp.toLowerCase());
        return cred == null ? null : decrypt(cred.encryptedPassword);
    }

    public boolean shouldAutoSend(String serverIp) {
        ServerCredential cred = entries.get(serverIp.toLowerCase());
        return cred != null && cred.autoSendOnJoin;
    }

    private void load() throws Exception {
        if (Files.exists(storageFile)) {
            String json = Files.readString(storageFile);
            entries = GSON.fromJson(json, new TypeToken<Map<String, ServerCredential>>(){}.getType());
            if (entries == null) entries = new HashMap<>();
        }
    }

    private String encrypt(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES");
        cipher.init(Cipher.ENCRYPT_MODE, secretKey);
        return Base64.getEncoder().encodeToString(cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8)));
    }

    private String decrypt(String encoded) throws Exception {
        Cipher cipher = Cipher.getInstance("AES");
        cipher.init(Cipher.DECRYPT_MODE, secretKey);
        return new String(cipher.doFinal(Base64.getDecoder().decode(encoded)), StandardCharsets.UTF_8);
    }
}
