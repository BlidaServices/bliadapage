package com.blida.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

/** Tiny preference layer shared by the IME and the setup screen. */
final class Prefs {
    private static final String FILE = "blida_prefs";
    private static final String KEY_THEME = "theme_mode"; // -1 system, 0 light, 1 dark
    private static final String KEY_LANG = "language";   // "en" or "ar"

    private Prefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean isDark(Context context) {
        int mode = prefs(context).getInt(KEY_THEME, -1);
        if (mode == 0) {
            return false;
        }
        if (mode == 1) {
            return true;
        }
        int uiMode = context.getResources().getConfiguration().uiMode;
        return (uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static void setDark(Context context, boolean dark) {
        prefs(context).edit().putInt(KEY_THEME, dark ? 1 : 0).apply();
    }

    static boolean isArabic(Context context) {
        return "ar".equals(prefs(context).getString(KEY_LANG, "en"));
    }

    static void setArabic(Context context, boolean arabic) {
        prefs(context).edit().putString(KEY_LANG, arabic ? "ar" : "en").apply();
    }
}
