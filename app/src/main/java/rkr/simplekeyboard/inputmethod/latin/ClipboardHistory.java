package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** Small, private, local clipboard history used by the keyboard toolbar. */
final class ClipboardHistory {
    private static final String PREFS = "blida_clipboard_history";
    private static final String KEY = "items";
    private static final int MAX_ITEMS = 25;

    private ClipboardHistory() {
    }

    static void add(final Context context, final String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        final List<String> items = load(context);
        items.remove(text);
        items.add(0, text);
        while (items.size() > MAX_ITEMS) {
            items.remove(items.size() - 1);
        }
        save(context, items);
    }

    static List<String> load(final Context context) {
        final List<String> result = new ArrayList<>();
        final SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        final String raw = prefs.getString(KEY, null);
        if (raw == null) {
            return result;
        }
        try {
            final JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                final String item = array.optString(i, "");
                if (!item.isEmpty()) {
                    result.add(item);
                }
            }
        } catch (JSONException ignored) {
            // Corrupted history is simply discarded.
        }
        return result;
    }

    static void clear(final Context context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply();
    }

    private static void save(final Context context, final List<String> items) {
        final JSONArray array = new JSONArray();
        for (final String item : items) {
            array.put(item);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY, array.toString()).apply();
    }
}
