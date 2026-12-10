package com.example.freeai;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Stores gateway and per-agent bearer tokens encrypted with Android Keystore keys. */
public final class SecureTokenStore {
    private static final String PREFS = "pyz_secure_tokens";
    private static final String VALUE = "gateway_token";
    private static final String ALIAS = "pyz_gateway_token_aes";
    private static final int IV_BYTES = 12;

    private SecureTokenStore() { }

    /** Backward-compatible default gateway token API. */
    public static synchronized void save(Context context, String token) throws Exception {
        save(context, "gateway", token);
    }

    public static synchronized String read(Context context) throws Exception {
        return read(context, "gateway");
    }

    public static synchronized void clear(Context context) throws Exception {
        clear(context, "gateway");
    }

    /** Saves a token under a separate Keystore alias and preference key. */
    public static synchronized void save(Context context, String tokenId, String token) throws Exception {
        String id = normalizeId(tokenId);
        if (token == null || token.trim().isEmpty()) {
            clear(context, id);
            return;
        }
        String alias = keyAlias(id);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey(alias));
        byte[] encrypted = cipher.doFinal(token.trim().getBytes(StandardCharsets.UTF_8));
        ByteBuffer payload = ByteBuffer.allocate(cipher.getIV().length + encrypted.length);
        payload.put(cipher.getIV()).put(encrypted);
        prefs(context).edit().putString(valueKey(id),
            Base64.encodeToString(payload.array(), Base64.NO_WRAP)).commit();
    }

    public static synchronized String read(Context context, String tokenId) throws Exception {
        String id = normalizeId(tokenId);
        String encoded = prefs(context).getString(valueKey(id), "");
        if (encoded.isEmpty()) return "";
        byte[] payload = Base64.decode(encoded, Base64.NO_WRAP);
        if (payload.length <= IV_BYTES) throw new IllegalStateException("Stored token is invalid");
        ByteBuffer buffer = ByteBuffer.wrap(payload);
        byte[] iv = new byte[IV_BYTES];
        buffer.get(iv);
        byte[] encrypted = new byte[buffer.remaining()];
        buffer.get(encrypted);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(keyAlias(id)), new GCMParameterSpec(128, iv));
        return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    }

    public static synchronized void clear(Context context, String tokenId) throws Exception {
        String id = normalizeId(tokenId);
        prefs(context).edit().remove(valueKey(id)).commit();
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        String alias = keyAlias(id);
        if (store.containsAlias(alias)) store.deleteEntry(alias);
    }

    private static String normalizeId(String tokenId) {
        if (tokenId == null || !tokenId.matches("[A-Za-z0-9._-]{1,40}")) {
            throw new IllegalArgumentException("Invalid token identifier");
        }
        return tokenId;
    }

    private static String valueKey(String id) {
        return "gateway".equals(id) ? VALUE : "agent_token_" + id;
    }

    private static String keyAlias(String id) {
        return "gateway".equals(id) ? ALIAS : "pyz_agent_token_" + id + "_aes";
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static SecretKey getOrCreateKey(String alias) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(alias)) {
            return (SecretKey) store.getKey(alias, null);
        }
        KeyGenerator generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build());
        return generator.generateKey();
    }
}
