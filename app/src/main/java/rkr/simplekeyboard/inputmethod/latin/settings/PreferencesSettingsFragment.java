/*
 * Copyright (C) 2014 The Android Open Source Project
 * Copyright (C) 2025 Raimondas Rimkus
 * Copyright (C) 2021 wittmane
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

package rkr.simplekeyboard.inputmethod.latin.settings;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.preference.Preference;
import android.widget.Toast;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.keyboard.KeyDetector;

/**
 * "Preferences" settings sub screen.
 *
 * This settings sub screen handles the following input preferences.
 * - Auto-capitalization
 * - Show separate number row
 * - Show special characters
 * - Show language switch key
 * - Show on-screen keyboard
 * - Switch to other keyboards
 * - Space swipe cursor move
 * - Delete swipe
 */
public final class PreferencesSettingsFragment extends SubScreenFragment {
    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        addPreferencesFromResource(R.xml.prefs_screen_preferences);

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            removePreference(Settings.PREF_USE_ON_SCREEN);
        }

        final Preference resetCalibrationPref = findPreference("pref_reset_tap_calibration");
        if (resetCalibrationPref != null) {
            resetCalibrationPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(final Preference preference) {
                    KeyDetector.clearLearnedTapOffsets(getSharedPreferences());
                    Toast.makeText(getActivity(), R.string.prefs_reset_tap_calibration_summary,
                            Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
        }
        final Preference toolbarPref = findPreference("pref_toolbar_settings");
        if (toolbarPref != null) {
            toolbarPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(final Preference preference) {
                    final Intent intent = new Intent(getActivity(), ToolbarSettingsActivity.class);
                    startActivity(intent);
                    return true;
                }
            });
        }
        final Preference gmailPref = findPreference("pref_gmail_settings");
        if (gmailPref != null) {
            gmailPref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(final Preference preference) {
                    final Intent intent = new Intent(getActivity(), GmailSettingsActivity.class);
                    startActivity(intent);
                    return true;
                }
            });
        }
        final Preference translatePref = findPreference("pref_translation_settings");
        if (translatePref != null) {
            translatePref.setOnPreferenceClickListener(new Preference.OnPreferenceClickListener() {
                @Override
                public boolean onPreferenceClick(final Preference preference) {
                    final Intent intent = new Intent(getActivity(), TranslationSettingsActivity.class);
                    startActivity(intent);
                    return true;
                }
            });
        }
    }
}
