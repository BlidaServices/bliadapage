package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class GmailStore {
    private static final String PREFS = "gmail_prefs";
    private static final String KEY_EMAIL = "gmail_email";
    private static final String KEY_PASSWORD_ENC = "gmail_password_enc";
    private static final String KEY_ALIAS = "gmail_alias";
    private static final String KEY_LAST_UID = "gmail_last_uid";
    private static final String KEY_FALLBACK_AES = "gmail_fallback_key_v1";
    private static final String KEYSTORE_ALIAS = "blida_gmail_aes_v1";

    private GmailStore() {}

    private static SharedPreferences prefs(final Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void save(final Context context, final String email, final String appPassword, final String alias) {
        final SharedPreferences.Editor e = prefs(context).edit();
        e.putString(KEY_EMAIL, safe(email));
        e.putString(KEY_ALIAS, safe(alias));
        try {
            e.putString(KEY_PASSWORD_ENC, encrypt(context, safe(appPassword)));
        } catch (final Exception ignored) {
            // don't store plaintext on failure
            e.remove(KEY_PASSWORD_ENC);
        }
        e.apply();
    }

    public static String getEmail(final Context context) {
        return prefs(context).getString(KEY_EMAIL, "").trim();
    }

    public static String getAlias(final Context context) {
        return prefs(context).getString(KEY_ALIAS, "").trim();
    }

    public static void setAlias(final Context context, final String alias) {
        prefs(context).edit().putString(KEY_ALIAS, safe(alias)).apply();
    }

    public static String getPassword(final Context context) {
        final String enc = prefs(context).getString(KEY_PASSWORD_ENC, null);
        if (enc == null || enc.isEmpty()) return "";
        try {
            final String v = decrypt(context, enc);
            return v == null ? "" : v;
        } catch (final Exception e) {
            return "";
        }
    }

    public static boolean isConfigured(final Context context) {
        return !getEmail(context).isEmpty() && !getPassword(context).isEmpty();
    }

    public static long getLastSeenUid(final Context context) {
        return prefs(context).getLong(KEY_LAST_UID, -1L);
    }

    public static void setLastSeenUid(final Context context, final long uid) {
        final long prev = getLastSeenUid(context);
        if (uid > prev) {
            prefs(context).edit().putLong(KEY_LAST_UID, uid).apply();
        }
    }

    public static void clearLastSeenUid(final Context context) {
        prefs(context).edit().remove(KEY_LAST_UID).apply();
    }

    private static String safe(final String s) {
        return s == null ? "" : s.trim();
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
