package rkr.simplekeyboard.inputmethod.latin;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.util.Locale;

public final class OtpUtils {
    private OtpUtils() {}

    public static String generateTotp(final String secretBase32, final long timeMillis) {
        return generateTotp(secretBase32, timeMillis, 30, 6);
    }

    public static String generateTotp(final String secretBase32, final long timeMillis,
            final int periodSeconds, final int digits) {
        try {
            final byte[] key = base32Decode(secretBase32);
            if (key == null || key.length == 0) return null;
            final long counter = timeMillis / 1000L / periodSeconds;
            final byte[] msg = ByteBuffer.allocate(8).putLong(counter).array();
            final Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            final byte[] hash = mac.doFinal(msg);
            final int offset = hash[hash.length - 1] & 0x0f;
            final int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            final int otp = binary % (int) Math.pow(10, digits);
            return String.format(Locale.US, "%0" + digits + "d", otp);
        } catch (final Exception e) {
            return null;
        }
    }

    /** Shows only the account identifier, hiding the platform/issuer prefix. */
    public static String displayName(final String fullName) {
        if (fullName == null) return "";
        String s = fullName.trim();
        // "google:bidjad" -> "bidjad"
        final int colon = s.lastIndexOf(':');
        if (colon > 0 && colon < s.length() - 1) {
            s = s.substring(colon + 1).trim();
        }
        // "Google (bidjad)" -> "bidjad"
        final int open = s.indexOf('(');
        if (open > 0 && s.endsWith(")")) {
            final String inner = s.substring(open + 1, s.length() - 1).trim();
            if (!inner.isEmpty()) return inner;
        }
        return s;
    }

    public static int secondsRemaining(final long timeMillis, final int periodSeconds) {
        final long sec = timeMillis / 1000L;
        return (int) (periodSeconds - (sec % periodSeconds));
    }

    public static byte[] base32Decode(final String input) {
        if (input == null) return null;
        final String s = input.trim().replace(" ", "").replace("-", "").toUpperCase(Locale.US);
        if (s.isEmpty()) return null;
        final int[] table = new int[256];
        for (int i = 0; i < table.length; i++) table[i] = -1;
        final String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        for (int i = 0; i < alphabet.length(); i++) table[alphabet.charAt(i)] = i;
        int bits = 0;
        int value = 0;
        final java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if (c == '=') break;
            if (c >= 256) return null;
            final int v = table[c];
            if (v < 0) continue; // skip unknown chars
            value = (value << 5) | v;
            bits += 5;
            if (bits >= 8) {
                out.write((value >>> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out.toByteArray();
    }
}
