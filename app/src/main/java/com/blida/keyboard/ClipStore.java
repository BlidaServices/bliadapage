package com.blida.keyboard;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Persistent clipboard history with pinned messages. Stored locally as JSON. */
final class ClipStore {
    static final class ClipItem {
        long id;
        String text;
        boolean pinned;
        long time;
    }

    private static final int MAX_UNPINNED = 40;
    private static final int MAX_TEXT = 4000;

    private final SharedPreferences prefs;
    private final List<ClipItem> items = new ArrayList<>();
    private long nextId;

    ClipStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences("blida_clips", Context.MODE_PRIVATE);
        nextId = prefs.getLong("next_id", 1L);
        load();
    }

    synchronized List<ClipItem> getAll() {
        return new ArrayList<>(items);
    }

    synchronized void add(String raw) {
        if (raw == null) {
            return;
        }
        String text = raw.trim();
        if (text.isEmpty()) {
            return;
        }
        if (text.length() > MAX_TEXT) {
            text = text.substring(0, MAX_TEXT);
        }
        long now = System.currentTimeMillis();
        ClipItem existing = null;
        for (ClipItem item : items) {
            if (item.text.equals(text)) {
                existing = item;
                break;
            }
        }
        if (existing != null) {
            existing.time = now;
        } else {
            ClipItem item = new ClipItem();
            item.id = nextId++;
            item.text = text;
            item.pinned = false;
            item.time = now;
            items.add(item);
        }
        normalize();
        save();
    }

    synchronized void togglePin(long id) {
        for (ClipItem item : items) {
            if (item.id == id) {
                item.pinned = !item.pinned;
                break;
            }
        }
        normalize();
        save();
    }

    synchronized void remove(long id) {
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id == id) {
                items.remove(i);
            }
        }
        normalize();
        save();
    }

    private void normalize() {
        Collections.sort(items, new Comparator<ClipItem>() {
            @Override
            public int compare(ClipItem a, ClipItem b) {
                if (a.pinned != b.pinned) {
                    return a.pinned ? -1 : 1;
                }
                return Long.compare(b.time, a.time);
            }
        });
        int unpinned = 0;
        for (int i = items.size() - 1; i >= 0; i--) {
            ClipItem item = items.get(i);
            if (!item.pinned) {
                unpinned++;
                if (unpinned > MAX_UNPINNED) {
                    items.remove(i);
                }
            }
        }
    }

    private void load() {
        items.clear();
        String raw = prefs.getString("items", "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String text = obj.optString("t", "");
                if (text.isEmpty()) {
                    continue;
                }
                ClipItem item = new ClipItem();
                item.id = obj.optLong("id", nextId++);
                item.text = text;
                item.pinned = obj.optBoolean("p", false);
                item.time = obj.optLong("ts", 0L);
                items.add(item);
                if (item.id >= nextId) {
                    nextId = item.id + 1;
                }
            }
        } catch (Exception ignored) {
            items.clear();
        }
        normalize();
    }

    private void save() {
        try {
            JSONArray array = new JSONArray();
            for (ClipItem item : items) {
                JSONObject obj = new JSONObject();
                obj.put("id", item.id);
                obj.put("t", item.text);
                obj.put("p", item.pinned);
                obj.put("ts", item.time);
                array.put(obj);
            }
            prefs.edit().putString("items", array.toString()).putLong("next_id", nextId).apply();
        } catch (Exception ignored) {
            // History is a convenience; never crash the keyboard over it.
        }
    }
}
