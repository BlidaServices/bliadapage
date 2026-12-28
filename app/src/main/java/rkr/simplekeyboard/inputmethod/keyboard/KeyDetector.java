/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) 2020 wittmane
 * Copyright (C) 2020 Raimondas Rimkus
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package rkr.simplekeyboard.inputmethod.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.SparseArray;

import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;

/**
 * This class handles key detection.
 */
public class KeyDetector {
    private static final String PREF_TAP_OFFSET_PREFIX = "pref_key_tap_offset_";
    private static final float MAX_LEARNED_OFFSET = 0.4f;
    private static final float MAX_LEARNED_SAMPLE = 0.6f;

    private final int mKeyHysteresisDistanceSquared;
    private final int mKeyHysteresisDistanceForSlidingModifierSquared;
    private final SharedPreferences mPrefs;
    // Cached preference names, indexed by key code, to avoid allocations on every touch move.
    private final SparseArray<String[]> mOffsetPrefKeys = new SparseArray<>();

    private Keyboard mKeyboard;
    private int mCorrectionX;
    private int mCorrectionY;

    public KeyDetector() {
        this((SharedPreferences)null, 0.0f /* keyHysteresisDistance */,
                0.0f /* keyHysteresisDistanceForSlidingModifier */);
    }

    public KeyDetector(final Context context, final float keyHysteresisDistance,
            final float keyHysteresisDistanceForSlidingModifier) {
        this(PreferenceManagerCompat.getDeviceSharedPreferences(context),
                keyHysteresisDistance, keyHysteresisDistanceForSlidingModifier);
    }

    /**
     * Key detection object constructor with key hysteresis distances.
     *
     * @param keyHysteresisDistance if the pointer movement distance is smaller than this, the
     * movement will not be handled as meaningful movement. The unit is pixel.
     * @param keyHysteresisDistanceForSlidingModifier the same parameter for sliding input that
     * starts from a modifier key such as shift and symbols key.
     */
    public KeyDetector(final float keyHysteresisDistance,
            final float keyHysteresisDistanceForSlidingModifier) {
        this((SharedPreferences)null, keyHysteresisDistance,
                keyHysteresisDistanceForSlidingModifier);
    }

    private KeyDetector(final SharedPreferences prefs, final float keyHysteresisDistance,
            final float keyHysteresisDistanceForSlidingModifier) {
        mPrefs = prefs;
        mKeyHysteresisDistanceSquared = (int)(keyHysteresisDistance * keyHysteresisDistance);
        mKeyHysteresisDistanceForSlidingModifierSquared = (int)(
                keyHysteresisDistanceForSlidingModifier * keyHysteresisDistanceForSlidingModifier);
    }

    public void setKeyboard(final Keyboard keyboard, final float correctionX,
            final float correctionY) {
        if (keyboard == null) {
            throw new NullPointerException();
        }
        mCorrectionX = (int)correctionX;
        mCorrectionY = (int)correctionY;
        mKeyboard = keyboard;
    }

    public int getKeyHysteresisDistanceSquared(final boolean isSlidingFromModifier) {
        final int configured = isSlidingFromModifier
                ? mKeyHysteresisDistanceForSlidingModifierSquared
                : mKeyHysteresisDistanceSquared;
        if (mKeyboard == null || mKeyboard.mMostCommonKeyHeight <= 0) {
            return configured;
        }
        // Keep the highlighted candidate stable against finger jitter. A switch now needs a
        // meaningful move away from the pressed key (about half a key height), while the key
        // committed on ACTION_UP is still resolved from the actual lift point.
        final float dynamicHysteresis = mKeyboard.mMostCommonKeyHeight * 0.5f;
        final int dynamicSquared = Math.round(dynamicHysteresis * dynamicHysteresis);
        return Math.max(configured, dynamicSquared);
    }

    public int getTouchX(final int x) {
        return x + mCorrectionX;
    }

    // TODO: Remove vertical correction.
    public int getTouchY(final int y) {
        return y + mCorrectionY;
    }

    public Keyboard getKeyboard() {
        return mKeyboard;
    }

    public boolean alwaysAllowsKeySelectionByDraggingFinger() {
        return false;
    }

    private String[] getOffsetPrefKeys(final int code) {
        String[] names = mOffsetPrefKeys.get(code);
        if (names == null) {
            final String base = PREF_TAP_OFFSET_PREFIX + code;
            names = new String[] {base + "_x", base + "_y", base + "_n"};
            mOffsetPrefKeys.put(code, names);
        }
        return names;
    }

    private float normalizedSquaredDistance(final Key key, final int touchX, final int touchY) {
        // The key's drawn rect (background/drawable bounds) is the source of truth. The padded
        // hit box is only used to guarantee coverage and is validated separately; using the drawn
        // rect keeps the centre symmetric for keys such as SPACE that have asymmetric padding.
        final float width = Math.max(1f, key.getWidth());
        final float height = Math.max(1f, key.getHeight());
        final float centerX = key.getX() + width * 0.5f;
        final float centerY = key.getY() + height * 0.5f;
        float dx = (touchX - centerX) / (width * 0.5f);
        float dy = (touchY - centerY) / (height * 0.5f);
        if (mPrefs != null) {
            final String[] names = getOffsetPrefKeys(key.getCode());
            dx -= mPrefs.getFloat(names[0], 0f);
            dy -= mPrefs.getFloat(names[1], 0f);
        }
        return dx * dx + dy * dy;
    }

    private Key findNearestKey(final List<Key> keys, final int touchX, final int touchY,
            final int onlyRowY) {
        Key best = null;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < keys.size(); i++) {
            final Key key = keys.get(i);
            if (key.isSpacer()) {
                continue;
            }
            if (onlyRowY != Integer.MIN_VALUE && key.getY() != onlyRowY) {
                continue;
            }
            if (!key.isHitboxCoveringVisualRect()) {
                key.ensureHitboxCoversVisualRect();
            }
            final float score = normalizedSquaredDistance(key, touchX, touchY);
            if (score < bestScore) {
                bestScore = score;
                best = key;
            }
        }
        return best;
    }

    /**
     * Detect the nearest enabled key to the touch point using a normalized squared distance
     * from the touch to each key's hit-box centre. Never returns null while the keyboard has at
     * least one enabled key. For touches inside a row's visible vertical band, gaps between keys
     * and edge margins resolve to the closest key of that same row.
     *
     * @param x The x-coordinate of a touch point
     * @param y The y-coordinate of a touch point
     * @return the key that the touch point hits.
     */
    public Key detectHitKey(final int x, final int y) {
        if (mKeyboard == null) {
            return null;
        }
        final int touchX = getTouchX(x);
        final int touchY = getTouchY(y);
        final List<Key> keys = mKeyboard.getSortedKeys();

        int visibleRowY = Integer.MIN_VALUE;
        for (int i = 0; i < keys.size(); i++) {
            final Key key = keys.get(i);
            if (key.isSpacer()) {
                continue;
            }
            if (touchY >= key.getY() && touchY < key.getY() + key.getHeight()) {
                visibleRowY = key.getY();
                break;
            }
        }

        Key best = findNearestKey(keys, touchX, touchY, Integer.MIN_VALUE);
        if (best == null) {
            return null;
        }
        if (visibleRowY != Integer.MIN_VALUE && best.getY() != visibleRowY) {
            final Key rowBest = findNearestKey(keys, touchX, touchY, visibleRowY);
            if (rowBest != null) {
                best = rowBest;
            }
        }
        return best;
    }

    /**
     * Record the lift point relative to the committed key's centre as a running normalized
     * average. Detection subtracts this small learned offset before comparing distances.
     */
    public void recordTap(final Key key, final int rawX, final int rawY) {
        if (mPrefs == null || key == null || key.isSpacer() || key.isModifier()
                || key.isRepeatable()) {
            return;
        }
        final float width = key.getWidth();
        final float height = key.getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        final float centerX = key.getX() + width * 0.5f;
        final float centerY = key.getY() + height * 0.5f;
        final float nx = (getTouchX(rawX) - centerX) / (width * 0.5f);
        final float ny = (getTouchY(rawY) - centerY) / (height * 0.5f);
        if (Math.abs(nx) > MAX_LEARNED_SAMPLE || Math.abs(ny) > MAX_LEARNED_SAMPLE) {
            return;
        }
        final String[] names = getOffsetPrefKeys(key.getCode());
        final int count = mPrefs.getInt(names[2], 0);
        final float oldX = mPrefs.getFloat(names[0], 0f);
        final float oldY = mPrefs.getFloat(names[1], 0f);
        final int sampleCount = Math.min(count, 199);
        float newX = (oldX * sampleCount + nx) / (sampleCount + 1);
        float newY = (oldY * sampleCount + ny) / (sampleCount + 1);
        newX = Math.max(-MAX_LEARNED_OFFSET, Math.min(MAX_LEARNED_OFFSET, newX));
        newY = Math.max(-MAX_LEARNED_OFFSET, Math.min(MAX_LEARNED_OFFSET, newY));
        mPrefs.edit()
                .putFloat(names[0], newX)
                .putFloat(names[1], newY)
                .putInt(names[2], Math.min(count + 1, 200))
                .apply();
    }

    public static void clearLearnedTapOffsets(final SharedPreferences prefs) {
        if (prefs == null) {
            return;
        }
        final SharedPreferences.Editor editor = prefs.edit();
        for (final String name : new ArrayList<>(prefs.getAll().keySet())) {
            if (name.startsWith(PREF_TAP_OFFSET_PREFIX)) {
                editor.remove(name);
            }
        }
        editor.apply();
    }
}
