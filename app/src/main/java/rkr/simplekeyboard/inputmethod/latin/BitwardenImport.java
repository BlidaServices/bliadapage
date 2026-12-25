package rkr.simplekeyboard.inputmethod.latin;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

public final class BitwardenImport {
    public static final class Login {
        public final String name;
        public final String username;
        public final String password;
        public final String uri;
        public final String totp;
        public Login(String name, String username, String password, String uri) {
            this(name, username, password, uri, "");
        }
        public Login(String name, String username, String password, String uri, String totp) {
            this.name = name == null ? "" : name;
            this.username = username == null ? "" : username;
            this.password = password == null ? "" : password;
            this.uri = uri == null ? "" : uri;
            this.totp = totp == null ? "" : totp;
        }
    }

    private BitwardenImport() {}

    public static List<Login> importFromFile(File file, String password) throws Exception {
        String json = readFile(file);
        JSONObject root = new JSONObject(json);
        if (!root.optBoolean("encrypted", false) || !root.optBoolean("passwordProtected", false)) {
            throw new IllegalArgumentException("Not a Bitwarden password-protected encrypted export");
        }
        int kdfType = root.optInt("kdfType", -1);
        if (kdfType != 0) {
            throw new IllegalArgumentException("Unsupported KDF type: " + kdfType + " (only PBKDF2 supported)");
        }
        String salt = root.optString("salt", "");
        int iterations = root.optInt("kdfIterations", 0);
        String encValidation = root.optString("encKeyValidation_DO_NOT_EDIT", "");
        String data = root.optString("data", "");
        if (salt.isEmpty() || iterations <= 0 || encValidation.isEmpty() || data.isEmpty()) {
            throw new IllegalArgumentException("Invalid Bitwarden export file");
        }

        byte[] masterKey = pbkdf2Sha256(password.getBytes(StandardCharsets.UTF_8), salt.getBytes(StandardCharsets.UTF_8), iterations, 32);
        byte[] stretched = stretchKey(masterKey); // 64 bytes
        byte[] encKey = slice(stretched, 0, 32);
        byte[] macKey = slice(stretched, 32, 32);

        // validate
        decryptCipherString(encValidation, encKey, macKey);

        byte[] plain = decryptCipherString(data, encKey, macKey);
        String vaultJson = new String(plain, StandardCharsets.UTF_8);
        return parseVault(vaultJson);
    }

    private static String safeStr(JSONObject obj, String key) {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return "";
        String v = obj.optString(key, "").trim();
        if ("null".equalsIgnoreCase(v)) return "";
        return v;
    }

    static List<Login> parseVault(String vaultJson) throws Exception {
        JSONObject root = new JSONObject(vaultJson);
        JSONArray items = root.optJSONArray("items");
        List<Login> out = new ArrayList<>();
        if (items == null) return out;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            // type 1 = login
            if (item.optInt("type", -1) != 1) continue;
            JSONObject login = item.optJSONObject("login");
            if (login == null) continue;
            String name = safeStr(item, "name");
            String username = safeStr(login, "username");
            String password = safeStr(login, "password");
            String totp = safeStr(login, "totp");
            if ((username == null || username.isEmpty()) && (password == null || password.isEmpty()) && (totp == null || totp.isEmpty())) continue;
            String uri = "";
            JSONArray uris = login.optJSONArray("uris");
            if (uris != null) {
                for (int j = 0; j < uris.length(); j++) {
                    JSONObject u = uris.optJSONObject(j);
                    if (u == null) continue;
                    String v = u.optString("uri", "");
                    if (v != null && !v.isEmpty()) { uri = v; break; }
                }
            }
            out.add(new Login(name, username, password, uri, totp));
        }
        return out;
    }

    private static byte[] decryptCipherString(String cipherString, byte[] encKey, byte[] macKey) throws Exception {
        int dot = cipherString.indexOf('.');
        if (dot < 0) throw new IllegalArgumentException("Bad cipher string");
        int encType = Integer.parseInt(cipherString.substring(0, dot).trim());
        String rest = cipherString.substring(dot + 1);
        String[] parts = rest.split("\\|");
        if (parts.length < 3) throw new IllegalArgumentException("Bad cipher string parts");
        byte[] iv = Base64.decode(parts[0], Base64.DEFAULT);
        byte[] ct = Base64.decode(parts[1], Base64.DEFAULT);
        byte[] mac = Base64.decode(parts[2], Base64.DEFAULT);

        if (encType != 2) {
            throw new IllegalArgumentException("Unsupported encType: " + encType);
        }

        // MAC over iv + ct
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(macKey, "HmacSHA256"));
        hmac.update(iv);
        hmac.update(ct);
        byte[] calc = hmac.doFinal();
        if (!MessageDigest.isEqual(calc, mac)) {
            throw new SecurityException("Wrong password or corrupted file (MAC mismatch)");
        }

        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(encKey, "AES"), new IvParameterSpec(iv));
        return cipher.doFinal(ct);
    }

    private static byte[] pbkdf2Sha256(byte[] password, byte[] salt, int iterations, int dkLenBytes) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(toCharArray(password), salt, iterations, dkLenBytes * 8);
        SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        return skf.generateSecret(spec).getEncoded();
    }

    private static char[] toCharArray(byte[] bytes) {
        // PBKDF2WithHmacSHA1/256 in Java takes char[]; using UTF-8 bytes mapped to chars 1:1 for ASCII/UTF8 is tricky.
        // Better to use password as chars directly from original string. But we have bytes here.
        // Bitwarden uses UTF-8 password bytes. Java PBEKeySpec takes chars; we'll reconstruct via UTF-8 string.
        String s = new String(bytes, StandardCharsets.UTF_8);
        return s.toCharArray();
    }

    private static byte[] stretchKey(byte[] prk) throws Exception {
        byte[] enc = hkdfExpand(prk, "enc".getBytes(StandardCharsets.UTF_8), 32);
        byte[] mac = hkdfExpand(prk, "mac".getBytes(StandardCharsets.UTF_8), 32);
        byte[] out = new byte[64];
        System.arraycopy(enc, 0, out, 0, 32);
        System.arraycopy(mac, 0, out, 32, 32);
        return out;
    }

    // HKDF-Expand (RFC 5869), no extract (matches Bitwarden export)
    private static byte[] hkdfExpand(byte[] prk, byte[] info, int size) throws Exception {
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(prk, "HmacSHA256"));
        int hashLen = 32;
        int n = (int) Math.ceil((double) size / hashLen);
        byte[] okm = new byte[size];
        byte[] t = new byte[0];
        int copied = 0;
        for (int i = 1; i <= n; i++) {
            hmac.reset();
            hmac.init(new SecretKeySpec(prk, "HmacSHA256"));
            hmac.update(t);
            hmac.update(info);
            hmac.update((byte) i);
            t = hmac.doFinal();
            int toCopy = Math.min(hashLen, size - copied);
            System.arraycopy(t, 0, okm, copied, toCopy);
            copied += toCopy;
        }
        return okm;
    }

    private static byte[] slice(byte[] src, int off, int len) {
        byte[] out = new byte[len];
        System.arraycopy(src, off, out, 0, len);
        return out;
    }

    private static String readFile(File file) throws Exception {
        FileInputStream fis = new FileInputStream(file);
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) baos.write(buf, 0, n);
            return baos.toString("UTF-8");
        } finally {
            fis.close();
        }
    }
}
