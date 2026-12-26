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
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class BitwardenVaultStore {
    private static final String PREFS = "bitwarden_vault_prefs";
    private static final String KEY_VAULT = "vault_enc_v1";
    private static final String KEY_FALLBACK_AES = "vault_fallback_key_v1";
    private static final String KEY_COUNT = "vault_count";
    private static final String KEYSTORE_ALIAS = "blida_bw_aes_v1";

    private BitwardenVaultStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void saveLogins(Context context, List<BitwardenImport.Login> logins) throws Exception {
        JSONArray arr = new JSONArray();
        for (BitwardenImport.Login l : logins) {
            JSONObject o = new JSONObject();
            o.put("name", l.name);
            o.put("username", l.username);
            o.put("password", l.password);
            o.put("uri", l.uri);
            o.put("totp", l.totp);
            arr.put(o);
        }
        String enc = encrypt(context, arr.toString());
        prefs(context).edit().putString(KEY_VAULT, enc).putInt(KEY_COUNT, logins.size()).apply();
    }

    public static List<BitwardenImport.Login> getLogins(Context context) {
        String enc = prefs(context).getString(KEY_VAULT, null);
        if (enc == null || enc.isEmpty()) return Collections.emptyList();
        try {
            String json = decrypt(context, enc);
            if (json == null || json.isEmpty()) return Collections.emptyList();
            JSONArray arr = new JSONArray(json);
            List<BitwardenImport.Login> out = new ArrayList<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String totp = safe(o, "totp");
                out.add(new BitwardenImport.Login(
                        safe(o, "name"),
                        safe(o, "username"),
                        safe(o, "password"),
                        safe(o, "uri"),
                        totp));
            }
            return out;
        } catch (Throwable t) {
            return Collections.emptyList();
        }
    }

    public static int getCount(Context context) {
        return prefs(context).getInt(KEY_COUNT, 0);
    }

    private static String safe(JSONObject o, String key) {
        if (o == null || !o.has(key) || o.isNull(key)) return "";
        String v = o.optString(key, "");
        if (v == null) return "";
        v = v.trim();
        if ("null".equalsIgnoreCase(v)) return "";
        return v;
    }

    public static void upsertLogin(Context context, BitwardenImport.Login login) throws Exception {
        List<BitwardenImport.Login> all = new ArrayList<>(getLogins(context));
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            BitwardenImport.Login e = all.get(i);
            if (sameEntry(e, login)) { all.set(i, login); replaced = true; break; }
        }
        if (!replaced) all.add(0, login);
        saveLogins(context, all);
    }

    public static void deleteLogin(Context context, int index) throws Exception {
        List<BitwardenImport.Login> all = new ArrayList<>(getLogins(context));
        if (index < 0 || index >= all.size()) return;
        all.remove(index);
        saveLogins(context, all);
    }

    public static void updateLogin(Context context, int index, BitwardenImport.Login login) throws Exception {
        List<BitwardenImport.Login> all = new ArrayList<>(getLogins(context));
        if (index < 0 || index >= all.size()) return;
        all.set(index, login);
        saveLogins(context, all);
    }

    private static boolean sameEntry(BitwardenImport.Login a, BitwardenImport.Login b) {
        if (a == null || b == null) return false;
        String au = a.username == null ? "" : a.username.trim().toLowerCase(Locale.ROOT);
        String bu = b.username == null ? "" : b.username.trim().toLowerCase(Locale.ROOT);
        String ar = normalizeDomain(a.uri);
        String br = normalizeDomain(b.uri);
        return !au.isEmpty() && au.equals(bu) && !ar.isEmpty() && ar.equals(br);
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY_VAULT).putInt(KEY_COUNT, 0).apply();
    }

    public static List<BitwardenImport.Login> findMatches(Context context, String hint, String packageName) {
        List<BitwardenImport.Login> all = getLogins(context);
        if (all.isEmpty()) return all;
        String domain = normalizeDomain(hint);
        String pkg = packageName == null ? "" : packageName.toLowerCase(Locale.ROOT).trim();

        List<BitwardenImport.Login> out = new ArrayList<>();
        for (BitwardenImport.Login l : all) {
            String uri = l.uri == null ? "" : l.uri.toLowerCase(Locale.ROOT).trim();
            if (matchesUri(uri, domain, pkg)) out.add(l);
        }
        return out; // empty when no match (don't show unrelated accounts)
    }

    private static boolean matchesUri(String uri, String domain, String pkg) {
        if (uri.isEmpty()) return false;
        String u = uri.toLowerCase(Locale.ROOT);
        // android app URI
        if (!pkg.isEmpty() && (u.contains("androidapp://" + pkg) || u.equals(pkg) || u.contains(pkg))) {
            return true;
        }
        if (domain.isEmpty()) return false;
        String ud = normalizeDomain(u);
        if (ud.isEmpty()) {
            // maybe raw domain stored
            ud = u.replace("https://","").replace("http://","").replace("www.","");
            if (ud.contains("/")) ud = ud.substring(0, ud.indexOf('/'));
        }
        if (ud.isEmpty()) return false;
        // exact host or subdomain match
        if (ud.equals(domain)) return true;
        if (ud.endsWith("." + domain)) return true;
        if (domain.endsWith("." + ud)) return true;
        // same base domain (accounts.google.com <-> mail.google.com)
        String bd1 = baseDomain(domain);
        String bd2 = baseDomain(ud);
        if (!bd1.isEmpty() && bd1.equals(bd2)) return true;
        return false;
    }

    private static String baseDomain(String domain) {
        if (domain == null) return "";
        String d = domain.toLowerCase(Locale.ROOT).trim();
        if (d.isEmpty()) return "";
        String[] parts = d.split("\\.");
        if (parts.length < 2) return d;
        // simple heuristic: handle common 2-part public suffixes like co.uk, com.br
        if (parts.length >= 3) {
            String last2 = parts[parts.length - 2] + "." + parts[parts.length - 1];
            String last1 = parts[parts.length - 2];
            if ((last1.equals("co") || last1.equals("com") || last1.equals("org") || last1.equals("net") || last1.equals("gov") || last1.equals("ac") || last1.equals("edu")) && parts[parts.length - 1].length() == 2) {
                return parts[parts.length - 3] + "." + last2;
            }
        }
        return parts[parts.length - 2] + "." + parts[parts.length - 1];
    }

    private static String normalizeDomain(String value) {
        if (value == null) return "";
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.isEmpty()) return "";
        // strip scheme
        int scheme = v.indexOf("://");
        if (scheme >= 0) v = v.substring(scheme + 3);
        // strip www
        if (v.startsWith("www.")) v = v.substring(4);
        // strip path/query/fragment
        int slash = v.indexOf('/');
        if (slash >= 0) v = v.substring(0, slash);
        int q = v.indexOf('?');
        if (q >= 0) v = v.substring(0, q);
        int hash = v.indexOf('#');
        if (hash >= 0) v = v.substring(0, hash);
        // strip port
        int colon = v.indexOf(':');
        if (colon >= 0) v = v.substring(0, colon);
        // if it's not domain-like, ignore
        if (!v.contains(".") && !v.equals("localhost")) return "";
        return v;
    }

    // --- encryption (same pattern as Gmail/Otp stores) ---
    private static SecretKey getOrCreateKeystoreKey() throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null;
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEYSTORE_ALIAS)) {
            KeyStore.Entry e = ks.getEntry(KEYSTORE_ALIAS, null);
            if (e instanceof KeyStore.SecretKeyEntry) return ((KeyStore.SecretKeyEntry) e).getSecretKey();
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        KeyGenParameterSpec spec = new KeyGenParameterSpec.Builder(KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build();
        kg.init(spec);
        return kg.generateKey();
    }

    private static SecretKey getFallbackKey(Context context) throws Exception {
        SharedPreferences p = prefs(context);
        String b64 = p.getString(KEY_FALLBACK_AES, null);
        byte[] raw;
        if (b64 == null) {
            raw = new byte[32];
            new java.security.SecureRandom().nextBytes(raw);
            p.edit().putString(KEY_FALLBACK_AES, Base64.encodeToString(raw, Base64.NO_WRAP)).apply();
        } else {
            raw = Base64.decode(b64, Base64.DEFAULT);
        }
        return new SecretKeySpec(raw, "AES");
    }

    private static String encrypt(Context context, String plain) throws Exception {
        SecretKey key = getOrCreateKeystoreKey();
        boolean ks = key != null;
        if (!ks) key = getFallbackKey(context);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key);
        byte[] iv = c.getIV();
        byte[] ct = c.doFinal(plain.getBytes("UTF-8"));
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        baos.write(iv.length);
        baos.write(iv);
        baos.write(ct);
        return (ks ? "K:" : "F:") + Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
    }

    private static String decrypt(Context context, String enc) throws Exception {
        boolean ks = enc.startsWith("K:");
        String b64 = enc.substring(2);
        byte[] all = Base64.decode(b64, Base64.DEFAULT);
        int ivLen = all[0] & 0xff;
        byte[] iv = new byte[ivLen];
        byte[] ct = new byte[all.length - 1 - ivLen];
        System.arraycopy(all, 1, iv, 0, ivLen);
        System.arraycopy(all, 1 + ivLen, ct, 0, ct.length);
        SecretKey key = ks ? getOrCreateKeystoreKey() : getFallbackKey(context);
        if (key == null) key = getFallbackKey(context);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
        return new String(c.doFinal(ct), "UTF-8");
    }
}
