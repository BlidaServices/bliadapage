package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import rkr.simplekeyboard.inputmethod.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ToolbarConfig {
    public static final String ID_SELECT_ALL = "select_all";
    public static final String ID_COPY = "copy";
    public static final String ID_CUT = "cut";
    public static final String ID_SELECT_WORD = "select_word";
    public static final String ID_UNDO = "undo";
    public static final String ID_EMAIL = "email";
    public static final String ID_PASTE = "paste";
    public static final String ID_CLIPBOARD = "clipboard";
    public static final String ID_OTP = "otp";
    public static final String ID_GMAIL = "gmail";
    public static final String ID_TRANSLATE = "translate";
    public static final String ID_QURAN = "quran";
    public static final String ID_HADITH = "hadith";

    public static final String PREFS = "toolbar_prefs";
    public static final String KEY_ITEMS = "toolbar_items_v1";
    public static final String KEY_DDG_TOKEN = "ddg_token";
    public static final String KEY_LAST_DDG_ALIAS = "last_ddg_alias";
    public static final String KEY_TRANSLATE_PROVIDER = "translate_provider";
    public static final String KEY_TRANSLATE_KEY_GEMINI = "translate_key_gemini";
    public static final String KEY_TRANSLATE_KEY_DEEPL = "translate_key_deepl";
    public static final String KEY_TRANSLATE_KEY_GROQ = "translate_key_groq";
    public static final String KEY_TRANSLATE_TARGET = "translate_target_lang";

    public static final List<String> DEFAULT_ORDER = Arrays.asList(
            ID_SELECT_ALL, ID_COPY, ID_CUT, ID_SELECT_WORD, ID_TRANSLATE, ID_UNDO, ID_PASTE, ID_CLIPBOARD, ID_EMAIL, ID_OTP, ID_GMAIL, ID_QURAN, ID_HADITH
    );

    public static final class Item {
        public final String id;
        public boolean enabled;
        public Item(final String id, final boolean enabled) {
            this.id = id;
            this.enabled = enabled;
        }
    }

    private ToolbarConfig() {}

    public static SharedPreferences prefs(final Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String sCachedRaw;
    private static List<Item> sCachedItems;

    public static List<Item> getItems(final Context context) {
        final String raw = prefs(context).getString(KEY_ITEMS, null);
        if (raw != null && raw.equals(sCachedRaw) && sCachedItems != null) {
            return new ArrayList<>(sCachedItems);
        }
        final List<Item> result = new ArrayList<>();
        if (raw != null) {
            try {
                final JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    final JSONObject o = arr.getJSONObject(i);
                    final String id = o.optString("id", "");
                    if (DEFAULT_ORDER.contains(id)) {
                        result.add(new Item(id, o.optBoolean("enabled", true)));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        // Ensure all known items exist.
        for (final String id : DEFAULT_ORDER) {
            boolean found = false;
            for (final Item it : result) {
                if (it.id.equals(id)) { found = true; break; }
            }
            if (!found) {
                // Email defaults to enabled (user asked to add it) but needs token.
                result.add(new Item(id, true));
            }
        }
        // Remove unknown/duplicates
        final List<Item> dedup = new ArrayList<>();
        for (final Item it : result) {
            boolean seen = false;
            for (final Item d : dedup) if (d.id.equals(it.id)) { seen = true; break; }
            if (!seen && DEFAULT_ORDER.contains(it.id)) {
                // Paste/Undo/Translate must always be available.
                if ((ID_PASTE.equals(it.id) || ID_UNDO.equals(it.id) || ID_TRANSLATE.equals(it.id)) && !it.enabled) {
                    dedup.add(new Item(it.id, true));
                } else {
                    dedup.add(it);
                }
            }
        }
        // Ensure select-word/translate/undo are clustered after cut for existing saved configs.
        int cutIdx = -1, swIdx = -1, trIdx = -1, undoIdx = -1;
        for (int i = 0; i < dedup.size(); i++) {
            if (ID_CUT.equals(dedup.get(i).id)) cutIdx = i;
            if (ID_SELECT_WORD.equals(dedup.get(i).id)) swIdx = i;
            if (ID_TRANSLATE.equals(dedup.get(i).id)) trIdx = i;
            if (ID_UNDO.equals(dedup.get(i).id)) undoIdx = i;
        }
        if (swIdx >= 0) { final Item sw = dedup.remove(swIdx); cutIdx = -1; for (int i=0;i<dedup.size();i++) if (ID_CUT.equals(dedup.get(i).id)) {cutIdx=i; break;} dedup.add(cutIdx >= 0 ? cutIdx + 1 : 0, sw); }
        if (trIdx >= 0) { final Item tr = dedup.remove(trIdx); swIdx = -1; for (int i=0;i<dedup.size();i++) if (ID_SELECT_WORD.equals(dedup.get(i).id)) {swIdx=i; break;} if (swIdx < 0) { for (int i=0;i<dedup.size();i++) if (ID_CUT.equals(dedup.get(i).id)) {swIdx=i; break;} } dedup.add(swIdx >= 0 ? swIdx + 1 : 0, tr); }
        if (undoIdx >= 0) { undoIdx = -1; for (int i=0;i<dedup.size();i++) if (ID_UNDO.equals(dedup.get(i).id)) {undoIdx=i; break;} final Item un = dedup.remove(undoIdx); int tIdx = -1; for (int i=0;i<dedup.size();i++) if (ID_TRANSLATE.equals(dedup.get(i).id)) {tIdx=i; break;} if (tIdx < 0) { for (int i=0;i<dedup.size();i++) if (ID_SELECT_WORD.equals(dedup.get(i).id)) {tIdx=i; break;} } if (tIdx < 0) { for (int i=0;i<dedup.size();i++) if (ID_CUT.equals(dedup.get(i).id)) {tIdx=i; break;} } dedup.add(tIdx >= 0 ? tIdx + 1 : 0, un); }
        sCachedRaw = raw;
        sCachedItems = new ArrayList<>(dedup);
        return dedup;
    }

    public static void saveItems(final Context context, final List<Item> items) {
        final JSONArray arr = new JSONArray();
        try {
            for (final Item it : items) {
                final JSONObject o = new JSONObject();
                o.put("id", it.id);
                o.put("enabled", it.enabled);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(context).edit().putString(KEY_ITEMS, arr.toString()).apply();
    }

    public static String getDdgToken(final Context context) {
        return prefs(context).getString(KEY_DDG_TOKEN, "").trim();
    }

    public static void setDdgToken(final Context context, final String token) {
        prefs(context).edit().putString(KEY_DDG_TOKEN, token == null ? "" : token.trim()).apply();
    }

    public static String getLastDdgAlias(final Context context) {
        return prefs(context).getString(KEY_LAST_DDG_ALIAS, "").trim();
    }

    public static void setLastDdgAlias(final Context context, final String alias) {
        prefs(context).edit().putString(KEY_LAST_DDG_ALIAS, alias == null ? "" : alias.trim()).apply();
    }

    public static String getTranslateProvider(final Context context) {
        return prefs(context).getString(KEY_TRANSLATE_PROVIDER, "gemini");
    }
    public static void setTranslateProvider(final Context context, final String v) {
        prefs(context).edit().putString(KEY_TRANSLATE_PROVIDER, v).apply();
    }
    public static String getTranslateKey(final Context context, final String provider) {
        if ("deepl".equals(provider)) return prefs(context).getString(KEY_TRANSLATE_KEY_DEEPL, "").trim();
        if ("groq".equals(provider)) return prefs(context).getString(KEY_TRANSLATE_KEY_GROQ, "").trim();
        return prefs(context).getString(KEY_TRANSLATE_KEY_GEMINI, "").trim();
    }
    public static void setTranslateKey(final Context context, final String provider, final String key) {
        final String k = key == null ? "" : key.trim();
        final SharedPreferences.Editor e = prefs(context).edit();
        if ("deepl".equals(provider)) e.putString(KEY_TRANSLATE_KEY_DEEPL, k);
        else if ("groq".equals(provider)) e.putString(KEY_TRANSLATE_KEY_GROQ, k);
        else e.putString(KEY_TRANSLATE_KEY_GEMINI, k);
        e.apply();
    }
    public static final String KEY_TRANSLATE_MODE = "translate_action_mode";

    public static String getTranslateMode(final Context context) {
        return "correct".equals(prefs(context).getString(KEY_TRANSLATE_MODE, "translate")) ? "correct" : "translate";
    }

    public static void setTranslateMode(final Context context, final String mode) {
        prefs(context).edit().putString(KEY_TRANSLATE_MODE, "correct".equals(mode) ? "correct" : "translate").apply();
    }

    public static String getTranslateTarget(final Context context) {
        return prefs(context).getString(KEY_TRANSLATE_TARGET, "en");
    }
    public static void setTranslateTarget(final Context context, final String lang) {
        prefs(context).edit().putString(KEY_TRANSLATE_TARGET, lang == null ? "en" : lang.trim()).apply();
    }

    public static String labelFor(final Context context, final String id) {
        switch (id) {
            case ID_SELECT_ALL: return context.getString(R.string.toolbar_select_all);
            case ID_COPY: return context.getString(R.string.toolbar_copy);
            case ID_CUT: return context.getString(R.string.toolbar_cut);
            case ID_SELECT_WORD: return context.getString(R.string.toolbar_select_word);
            case ID_UNDO: return "Undo";
            case ID_EMAIL: return context.getString(R.string.toolbar_email);
            case ID_PASTE: return context.getString(R.string.toolbar_paste);
            case ID_CLIPBOARD: return context.getString(R.string.toolbar_history);
            case ID_OTP: return context.getString(R.string.toolbar_otp);
            case ID_GMAIL: return context.getString(R.string.toolbar_gmail);
            case ID_TRANSLATE: return context.getString(R.string.toolbar_translate);
            case ID_QURAN: return context.getString(R.string.toolbar_quran);
            case ID_HADITH: return context.getString(R.string.toolbar_hadith);
            default: return id;
        }
    }
}
