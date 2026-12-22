package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class OtpStore {
    public static final class Account {
        public final String name;
        public final String secret;
        public Account(final String name, final String secret) {
            this.name = name;
            this.secret = secret;
        }
    }

    private static final String PREFS = "otp_prefs";
    private static final String KEY_ACCOUNTS = "otp_accounts_enc_v1";
    private static final String KEY_FALLBACK_AES = "otp_fallback_key_v1";
    private static final String KEYSTORE_ALIAS = "blida_otp_aes_v1";

    private OtpStore() {}

    private static SharedPreferences prefs(final Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<Account> getAccounts(final Context context) {
        final List<Account> out = new ArrayList<>();
        final String enc = prefs(context).getString(KEY_ACCOUNTS, null);
        if (enc == null || enc.isEmpty()) return out;
        try {
            final String json = decrypt(context, enc);
            if (json == null || json.isEmpty()) return out;
            final JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                final JSONObject o = arr.getJSONObject(i);
                final String name = o.optString("name", "").trim();
                final String secret = o.optString("secret", "").trim();
                if (!name.isEmpty() && !secret.isEmpty()) {
                    out.add(new Account(name, secret));
                }
            }
        } catch (final Exception ignored) {
        }
        return out;
    }

    public static void saveAccounts(final Context context, final List<Account> accounts) {
        final JSONArray arr = new JSONArray();
        try {
            for (final Account a : accounts) {
                final JSONObject o = new JSONObject();
                o.put("name", a.name);
                o.put("secret", a.secret);
                arr.put(o);
            }
            final String enc = encrypt(context, arr.toString());
            if (enc != null) {
                prefs(context).edit().putString(KEY_ACCOUNTS, enc).apply();
            }
        } catch (final Exception ignored) {
        }
    }

    public static void addAccount(final Context context, final String name, final String secret) {
        final List<Account> accounts = getAccounts(context);
        accounts.add(new Account(name.trim(), secret.trim().replace(" ", "")));
        saveAccounts(context, accounts);
    }

    public static void deleteAccount(final Context context, final int index) {
        final List<Account> accounts = getAccounts(context);
        if (index >= 0 && index < accounts.size()) {
            accounts.remove(index);
            saveAccounts(context, accounts);
        }
    }

    private static String encrypt(final Context context, final String plain) throws Exception {
        final byte[] plainBytes = plain.getBytes("UTF-8");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            final SecretKey key = getOrCreateKeystoreKey();
            final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            final byte[] iv = cipher.getIV();
            final byte[] cipherText = cipher.doFinal(plainBytes);
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(iv.length);
            out.write(iv);
            out.write(cipherText);
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } else {
            final SecretKeySpec key = getOrCreateFallbackKey(context);
            final Cipher cipher = Cipher.getInstance("AES");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            return "v0:" + Base64.encodeToString(cipher.doFinal(plainBytes), Base64.NO_WRAP);
        }
    }

    private static String decrypt(final Context context, final String enc) throws Exception {
        if (enc.startsWith("v0:")) {
            final byte[] data = Base64.decode(enc.substring(3), Base64.NO_WRAP);
            final SecretKeySpec key = getOrCreateFallbackKey(context);
            final Cipher cipher = Cipher.getInstance("AES");
            cipher.init(Cipher.DECRYPT_MODE, key);
            return new String(cipher.doFinal(data), "UTF-8");
        }
        final byte[] all = Base64.decode(enc, Base64.NO_WRAP);
        if (all.length < 2) return null;
        final int ivLen = all[0] & 0xff;
        if (all.length < 1 + ivLen + 1) return null;
        final byte[] iv = new byte[ivLen];
        System.arraycopy(all, 1, iv, 0, ivLen);
        final byte[] cipherText = new byte[all.length - 1 - ivLen];
        System.arraycopy(all, 1 + ivLen, cipherText, 0, cipherText.length);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            final SecretKey key = getOrCreateKeystoreKey();
            final Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(cipherText), "UTF-8");
        }
        return null;
    }

    private static SecretKey getOrCreateKeystoreKey() throws Exception {
        final KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEYSTORE_ALIAS)) {
            final KeyStore.Entry entry = ks.getEntry(KEYSTORE_ALIAS, null);
            if (entry instanceof KeyStore.SecretKeyEntry) {
                return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
            }
        }
        final KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        final KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(
                KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    private static SecretKeySpec getOrCreateFallbackKey(final Context context) throws Exception {
        final SharedPreferences p = prefs(context);
        String b64 = p.getString(KEY_FALLBACK_AES, null);
        final byte[] keyBytes;
        if (b64 == null) {
            keyBytes = new byte[16];
            new java.security.SecureRandom().nextBytes(keyBytes);
            p.edit().putString(KEY_FALLBACK_AES, Base64.encodeToString(keyBytes, Base64.NO_WRAP)).apply();
        } else {
            keyBytes = Base64.decode(b64, Base64.NO_WRAP);
        }
        return new SecretKeySpec(keyBytes, "AES");
    }
}
