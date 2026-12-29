/*
 * Copyright (C) 2008 The Android Open Source Project
 * Copyright (C) 2025 Raimondas Rimkus
 * Copyright (C) 2021 wittmane
 * Copyright (C) 2021 Maarten Trompper
 * Copyright (C) 2019 Micha LaQua
 * Copyright (C) 2019 Emmanuel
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

package rkr.simplekeyboard.inputmethod.latin;

import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Build;
import android.os.Debug;
import android.os.IBinder;
import android.os.Message;
import android.text.InputType;
import android.text.TextUtils;
import android.util.Log;
import android.util.PrintWriterPrinter;
import android.util.Printer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup.LayoutParams;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.ImageButton;
import android.widget.Toast;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import rkr.simplekeyboard.inputmethod.compat.EditorInfoCompatUtils;
import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat;
import rkr.simplekeyboard.inputmethod.event.Event;
import rkr.simplekeyboard.inputmethod.event.InputTransaction;
import rkr.simplekeyboard.inputmethod.keyboard.Keyboard;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardActionListener;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardId;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardSwitcher;
import rkr.simplekeyboard.inputmethod.keyboard.KeyboardTheme;
import rkr.simplekeyboard.inputmethod.keyboard.MainKeyboardView;
import rkr.simplekeyboard.inputmethod.latin.common.Constants;
import rkr.simplekeyboard.inputmethod.latin.define.DebugFlags;
import rkr.simplekeyboard.inputmethod.latin.inputlogic.InputLogic;
import rkr.simplekeyboard.inputmethod.latin.settings.Settings;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsActivity;
import rkr.simplekeyboard.inputmethod.latin.settings.SettingsValues;
import rkr.simplekeyboard.inputmethod.latin.utils.ApplicationUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.LeakGuardHandlerWrapper;
import rkr.simplekeyboard.inputmethod.latin.utils.ResourceUtils;
import rkr.simplekeyboard.inputmethod.latin.utils.ViewLayoutUtils;

/**
 * Input method implementation for Qwerty'ish keyboard.
 */
public class LatinIME extends InputMethodService implements KeyboardActionListener,
        RichInputMethodManager.SubtypeChangedListener {
    static final String TAG = LatinIME.class.getSimpleName();
    private static final boolean TRACE = false;

    private static final int EXTENDED_TOUCHABLE_REGION_HEIGHT = 100;
    private static final int PERIOD_FOR_AUDIO_AND_HAPTIC_FEEDBACK_IN_KEY_REPEAT = 2;
    private static final int PENDING_IMS_CALLBACK_DURATION_MILLIS = 800;
    static final long DELAY_DEALLOCATE_MEMORY_MILLIS = TimeUnit.SECONDS.toMillis(10);

    final Settings mSettings;
    private Locale mLocale;
    final InputLogic mInputLogic = new InputLogic(this /* LatinIME */);

    // TODO: Move these {@link View}s to {@link KeyboardSwitcher}.
    private View mInputView;
    private EmojiPanelHelper mEmojiPanel;
    private long mEmojiSuppressHideUntil = 0;
    private View mEmojiPanelView;
    private SymbolsPanelHelper mSymbolsPanel;
    private View mSymbolsPanelView;
    private ClipboardPanelHelper mClipboardPanel;
    private View mClipboardPanelView;
    private AlertDialog mClipboardDialog;
    private int mClipboardDialogTab = 0;
    private int mToolbarPage = 0;
    private int mPendingPrefixKey = 0;
    private android.app.Dialog mFKeysDialog;
    private final java.util.ArrayDeque<String> mUndoStack = new java.util.ArrayDeque<>();
    private boolean mDeleteSwipeConsumed = false;
    private boolean mDeleteSwipeActive = false;
    private int mSpaceSwipeAnchor = -1;

    private RichInputMethodManager mRichImm;
    final KeyboardSwitcher mKeyboardSwitcher;

    private AlertDialog mOptionsDialog;

    private ClipboardManager mClipboardManager;
    private View mToolbar;
    private android.view.ViewGroup mAutofillInlineStrip;
    private boolean mHasSelection;
    private boolean mIsEmailField;
    private String mLastDdgAlias = "";
    private final ClipboardManager.OnPrimaryClipChangedListener mPrimaryClipListener =
            new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override
                public void onPrimaryClipChanged() {
                    recordCurrentClip();
                }
            };

    private static final int[] TOOLBAR_BUTTON_IDS = {
            R.id.toolbar_select_all, R.id.toolbar_copy, R.id.toolbar_cut, R.id.toolbar_select_word, R.id.toolbar_undo,
            R.id.toolbar_email, R.id.toolbar_paste, R.id.toolbar_history, R.id.toolbar_otp, R.id.toolbar_gmail, R.id.toolbar_translate, R.id.toolbar_quran,
            R.id.toolbar_esc, R.id.toolbar_ctrl, R.id.toolbar_tab, R.id.toolbar_f
    };
    private static final int[] TOOLBAR_PAGE1_IDS = {
            R.id.toolbar_select_all, R.id.toolbar_copy, R.id.toolbar_cut, R.id.toolbar_select_word, R.id.toolbar_translate, R.id.toolbar_undo, R.id.toolbar_paste, R.id.toolbar_history
    };
    private static final int[] TOOLBAR_PAGE2_IDS = {
            R.id.toolbar_email, R.id.toolbar_otp, R.id.toolbar_gmail, R.id.toolbar_quran
    };
    private static final int[] TOOLBAR_PAGE3_IDS = {
            R.id.toolbar_esc, R.id.toolbar_ctrl, R.id.toolbar_tab, R.id.toolbar_f
    };

    public final UIHandler mHandler = new UIHandler(this);

    public static final class UIHandler extends LeakGuardHandlerWrapper<LatinIME> {
        private static final int MSG_UPDATE_SHIFT_STATE = 0;
        private static final int MSG_PENDING_IMS_CALLBACK = 1;
        private static final int MSG_DEALLOCATE_MEMORY = 9;

        public UIHandler(final LatinIME ownerInstance) {
            super(ownerInstance);
        }

        @Override
        public void handleMessage(final Message msg) {
            final LatinIME latinIme = getOwnerInstance();
            if (latinIme == null) {
                return;
            }
            final KeyboardSwitcher switcher = latinIme.mKeyboardSwitcher;
            switch (msg.what) {
            case MSG_UPDATE_SHIFT_STATE:
                switcher.requestUpdatingShiftState(latinIme.getCurrentAutoCapsState(),
                        latinIme.getCurrentRecapitalizeState());
                break;
            case MSG_DEALLOCATE_MEMORY:
                latinIme.deallocateMemory();
                break;
            }
        }

        public void postUpdateShiftState() {
            removeMessages(MSG_UPDATE_SHIFT_STATE);
            sendMessage(obtainMessage(MSG_UPDATE_SHIFT_STATE));
        }

        public void postDeallocateMemory() {
            sendMessageDelayed(obtainMessage(MSG_DEALLOCATE_MEMORY),
                    DELAY_DEALLOCATE_MEMORY_MILLIS);
        }

        public void cancelDeallocateMemory() {
            removeMessages(MSG_DEALLOCATE_MEMORY);
        }

        public boolean hasPendingDeallocateMemory() {
            return hasMessages(MSG_DEALLOCATE_MEMORY);
        }

        // Working variables for the following methods.
        private boolean mIsOrientationChanging;
        private boolean mPendingSuccessiveImsCallback;
        private boolean mHasPendingStartInput;
        private boolean mHasPendingFinishInputView;
        private boolean mHasPendingFinishInput;
        private EditorInfo mAppliedEditorInfo;

        private void resetPendingImsCallback() {
            mHasPendingFinishInputView = false;
            mHasPendingFinishInput = false;
            mHasPendingStartInput = false;
        }

        private void executePendingImsCallback(final LatinIME latinIme, final EditorInfo editorInfo,
                boolean restarting) {
            if (mHasPendingFinishInputView) {
                latinIme.onFinishInputViewInternal(mHasPendingFinishInput);
            }
            if (mHasPendingFinishInput) {
                latinIme.onFinishInputInternal();
            }
            if (mHasPendingStartInput) {
                latinIme.onStartInputInternal(editorInfo, restarting);
            }
            resetPendingImsCallback();
        }

        public void onStartInput(final EditorInfo editorInfo, final boolean restarting) {
            if (hasMessages(MSG_PENDING_IMS_CALLBACK)) {
                // Typically this is the second onStartInput after orientation changed.
                mHasPendingStartInput = true;
            } else {
                if (mIsOrientationChanging && restarting) {
                    // This is the first onStartInput after orientation changed.
                    mIsOrientationChanging = false;
                    mPendingSuccessiveImsCallback = true;
                }
                final LatinIME latinIme = getOwnerInstance();
                if (latinIme != null) {
                    executePendingImsCallback(latinIme, editorInfo, restarting);
                    latinIme.onStartInputInternal(editorInfo, restarting);
                }
            }
        }

        public void onStartInputView(final EditorInfo editorInfo, final boolean restarting) {
            if (hasMessages(MSG_PENDING_IMS_CALLBACK)
                    && KeyboardId.equivalentEditorInfoForKeyboard(editorInfo, mAppliedEditorInfo)) {
                // Typically this is the second onStartInputView after orientation changed.
                resetPendingImsCallback();
            } else {
                if (mPendingSuccessiveImsCallback) {
                    // This is the first onStartInputView after orientation changed.
                    mPendingSuccessiveImsCallback = false;
                    resetPendingImsCallback();
                    sendMessageDelayed(obtainMessage(MSG_PENDING_IMS_CALLBACK),
                            PENDING_IMS_CALLBACK_DURATION_MILLIS);
                }
                final LatinIME latinIme = getOwnerInstance();
                if (latinIme != null) {
                    executePendingImsCallback(latinIme, editorInfo, restarting);
                    latinIme.onStartInputViewInternal(editorInfo, restarting);
                    mAppliedEditorInfo = editorInfo;
                }
                cancelDeallocateMemory();
            }
        }

        public void onFinishInputView(final boolean finishingInput) {
            if (hasMessages(MSG_PENDING_IMS_CALLBACK)) {
                // Typically this is the first onFinishInputView after orientation changed.
                mHasPendingFinishInputView = true;
            } else {
                final LatinIME latinIme = getOwnerInstance();
                if (latinIme != null) {
                    latinIme.onFinishInputViewInternal(finishingInput);
                    mAppliedEditorInfo = null;
                }
                if (!hasPendingDeallocateMemory()) {
                    postDeallocateMemory();
                }
            }
        }

        public void onFinishInput() {
            if (hasMessages(MSG_PENDING_IMS_CALLBACK)) {
                // Typically this is the first onFinishInput after orientation changed.
                mHasPendingFinishInput = true;
            } else {
                final LatinIME latinIme = getOwnerInstance();
                if (latinIme != null) {
                    executePendingImsCallback(latinIme, null, false);
                    latinIme.onFinishInputInternal();
                }
            }
        }
    }

    public LatinIME() {
        super();
        mSettings = Settings.getInstance();
        mKeyboardSwitcher = KeyboardSwitcher.getInstance();
    }

    @Override
    public void onCreate() {
        Settings.init(this);
        DebugFlags.init(PreferenceManagerCompat.getDeviceSharedPreferences(this));
        RichInputMethodManager.init(this);
        mRichImm = RichInputMethodManager.getInstance();
        mRichImm.setSubtypeChangeHandler(this);
        KeyboardSwitcher.init(this);
        AudioAndHapticFeedbackManager.init(this);
        super.onCreate();
        try {
            final Context appCtx = getApplicationContext();
            final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override public void uncaughtException(final Thread thread, final Throwable ex) {
                    try { writeCrashLog(appCtx, "UNCAUGHT:\n" + android.util.Log.getStackTraceString(ex)); } catch (Throwable ignored) {}
                    if (prev != null) prev.uncaughtException(thread, ex);
                }
            });
        } catch (Throwable ignored) {}

        // TODO: Resolve mutual dependencies of {@link #loadSettings()} and
        // {@link #resetDictionaryFacilitatorIfNecessary()}.
        loadSettings();

        // Register to receive ringer mode change.
        final IntentFilter filter = new IntentFilter();
        filter.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        registerReceiver(mRingerModeChangeReceiver, filter);

        try {
            mClipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (mClipboardManager != null) {
                mClipboardManager.addPrimaryClipChangedListener(mPrimaryClipListener);
            }
        } catch (final Throwable t) {
            Log.w(TAG, "Clipboard listener unavailable", t);
        }
    }

    private void loadSettings() {
        mLocale = mRichImm.getCurrentSubtype().getLocaleObject();
        final EditorInfo editorInfo = getCurrentInputEditorInfo();
        final InputAttributes inputAttributes = new InputAttributes(editorInfo, isFullscreenMode());
        mSettings.loadSettings(inputAttributes);
        final SettingsValues currentSettingsValues = mSettings.getCurrent();
        AudioAndHapticFeedbackManager.getInstance().onSettingsChanged(currentSettingsValues);
    }

    @Override
    public void onDestroy() {
        try {
            if (mClipboardManager != null) {
                mClipboardManager.removePrimaryClipChangedListener(mPrimaryClipListener);
            }
        } catch (final Throwable ignored) {
        }
        mSettings.onDestroy();
        unregisterReceiver(mRingerModeChangeReceiver);
        super.onDestroy();
    }

    private boolean isImeSuppressedByHardwareKeyboard() {
        final KeyboardSwitcher switcher = KeyboardSwitcher.getInstance();
        return !onEvaluateInputViewShown() && switcher.isImeSuppressedByHardwareKeyboard(
                mSettings.getCurrent(), switcher.getKeyboardSwitchState());
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        final boolean useOnScreen = super.onEvaluateInputViewShown();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
            return useOnScreen;
        } else {
            return useOnScreen || mSettings.getCurrent().mUseOnScreen;
        }
    }

    @Override
    public void onConfigurationChanged(final Configuration conf) {
        SettingsValues settingsValues = mSettings.getCurrent();
        if (settingsValues.mHasHardwareKeyboard != Settings.readHasHardwareKeyboard(conf)) {
            // If the state of having a hardware keyboard changed, then we want to reload the
            // settings to adjust for that.
            // TODO: we should probably do this unconditionally here, rather than only when we
            // have a change in hardware keyboard configuration.
            loadSettings();
        }

        mKeyboardSwitcher.onConfigurationChanged();

        super.onConfigurationChanged(conf);
    }

    @Override
    public View onCreateInputView() {
        return mKeyboardSwitcher.onCreateInputView();
    }

    @Override
    public void setInputView(final View view) {
        // The input view can be recreated (new hierarchy). Panels from the old hierarchy
        // must be dropped, otherwise they stay attached to a detached container and the
        // keyboard area collapses to just the toolbar on the next open.
        mEmojiPanelView = null;
        mEmojiPanel = null;
        mSymbolsPanelView = null;
        mSymbolsPanel = null;
        mClipboardPanelView = null;
        mClipboardPanel = null;
        super.setInputView(view);
        mInputView = view;
        updateSoftInputWindowLayoutParameters();
        view.requestApplyInsets();
        setupToolbar(view);
    }

    private void setupToolbar(final View view) {
        try {
            mAutofillInlineStrip = view.findViewById(R.id.autofill_inline_strip);
            if (mAutofillInlineStrip != null) setAutofillInlineStripVisible(false);
            final View toolbar = view.findViewById(R.id.keyboard_toolbar);
            if (toolbar == null) {
                return;
            }
            mToolbar = toolbar;
            if (mToolbar instanceof ToolbarPager) {
                ((ToolbarPager) mToolbar).configure(TOOLBAR_PAGE1_IDS, TOOLBAR_PAGE2_IDS, TOOLBAR_PAGE3_IDS, new ToolbarPager.PageListener() {
                    @Override public void onPageChanged(final int page) {
                        mToolbarPage = page;
                    }
                });
            }
            for (final int id : TOOLBAR_BUTTON_IDS) {
                final View button = view.findViewById(id);
                if (button != null) {
                    button.setOnClickListener(mToolbarClickListener);
                }
            }
            final View selectBtn = view.findViewById(R.id.toolbar_select_all);
            if (selectBtn != null) {
                selectBtn.setClickable(true);
                selectBtn.setLongClickable(true);
                selectBtn.setOnClickListener(null);
                selectBtn.setOnTouchListener(mSelectAllTouchListener);
            }
            final View trBtn = view.findViewById(R.id.toolbar_translate);
            if (trBtn != null) {
                trBtn.setClickable(true);
                trBtn.setLongClickable(true);
                trBtn.setOnClickListener(new android.view.View.OnClickListener() {
                    @Override public void onClick(final View v) {
                        if (!hasAnyInputText()) {
                            android.widget.Toast.makeText(LatinIME.this, R.string.toolbar_translate, android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if ("correct".equals(ToolbarConfig.getTranslateMode(LatinIME.this))) {
                            correctCurrentText();
                        } else {
                            translateCurrentText();
                        }
                    }
                });
                trBtn.setOnLongClickListener(new android.view.View.OnLongClickListener() {
                    @Override public boolean onLongClick(final View v) {
                        showTranslateModeDialog();
                        return true;
                    }
                });
            }
            final View pinnedBtn = view.findViewById(R.id.toolbar_history);
            if (pinnedBtn != null) {
                pinnedBtn.setLongClickable(true);
                pinnedBtn.setOnLongClickListener(new android.view.View.OnLongClickListener() {
                    @Override public boolean onLongClick(final View v) {
                        confirmClearPinnedClipboard();
                        return true;
                    }
                });
            }

            applyToolbarConfig();
            applyToolbarColors();
        } catch (final Throwable t) {
            Log.w(TAG, "Toolbar setup failed; keyboard will continue without toolbar actions", t);
        }
    }

    private int mSelectTapCount = 0;
    private boolean mSelectLongFired = false;
    private float mSelectDownX = 0f;
    private float mSelectDownY = 0f;

    private final Runnable mSelectTapResetRunnable = new Runnable() {
        @Override public void run() {
            mSelectTapCount = 0;
        }
    };

    private final Runnable mSelectLongPressRunnable = new Runnable() {
        @Override public void run() {
            mSelectLongFired = true;
            mSelectTapCount = 0;
            mHandler.removeCallbacks(mSelectTapResetRunnable);
            selectParagraphAtCursor();
        }
    };

    private final View.OnTouchListener mSelectAllTouchListener = new View.OnTouchListener() {
        @Override public boolean onTouch(final View v, final android.view.MotionEvent ev) {
            final int action = ev.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_DOWN) {
                mSelectLongFired = false;
                mSelectDownX = ev.getX();
                mSelectDownY = ev.getY();
                if (mSelectTapCount == 0) {
                    mHandler.postDelayed(mSelectLongPressRunnable, android.view.ViewConfiguration.getLongPressTimeout());
                }
                v.setPressed(true);
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_MOVE) {
                final int slop = android.view.ViewConfiguration.get(LatinIME.this).getScaledTouchSlop();
                if (Math.abs(ev.getX() - mSelectDownX) > slop || Math.abs(ev.getY() - mSelectDownY) > slop) {
                    mHandler.removeCallbacks(mSelectLongPressRunnable);
                    v.setPressed(false);
                }
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_CANCEL) {
                mHandler.removeCallbacks(mSelectLongPressRunnable);
                mHandler.removeCallbacks(mSelectTapResetRunnable);
                mSelectTapCount = 0;
                mSelectLongFired = false;
                v.setPressed(false);
                return true;
            }
            if (action == android.view.MotionEvent.ACTION_UP) {
                v.setPressed(false);
                mHandler.removeCallbacks(mSelectLongPressRunnable);
                if (mSelectLongFired) {
                    mSelectLongFired = false;
                    return true;
                }
                mSelectTapCount++;
                mHandler.removeCallbacks(mSelectTapResetRunnable);
                if (mSelectTapCount >= 2) {
                    mSelectTapCount = 0;
                    selectLineAtCursor();
                } else {
                    performContextAction(android.R.id.selectAll);
                    mHandler.postDelayed(mSelectTapResetRunnable, 300L);
                }
                return true;
            }
            return false;
        }
    };

    private android.view.inputmethod.ExtractedText getFullExtractedText(final InputConnection ic) {
        if (ic == null) return null;
        try {
            final android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
            req.hintMaxChars = 200000;
            req.hintMaxLines = 10000;
            return ic.getExtractedText(req, 0);
        } catch (final Throwable ignored) {
            return null;
        }
    }

    private void selectParagraphAtCursor() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final android.view.inputmethod.ExtractedText et = getFullExtractedText(ic);
        if (et == null || et.text == null || et.text.length() == 0) return;
        final CharSequence t = et.text;
        final int len = t.length();
        int cursor = Math.min(et.selectionStart, et.selectionEnd);
        if (cursor < 0) cursor = 0;
        if (cursor > len) cursor = len;
        final java.util.ArrayList<int[]> lines = new java.util.ArrayList<>();
        int s = 0;
        for (int i = 0; i < len; i++) {
            if (t.charAt(i) == '\n') { lines.add(new int[]{s, i}); s = i + 1; }
        }
        lines.add(new int[]{s, len});
        int cur = 0;
        for (int i = 0; i < lines.size(); i++) {
            final int[] l = lines.get(i);
            if (cursor <= l[1]) { cur = i; break; }
            if (i == lines.size() - 1) cur = i;
        }
        int base = cur;
        if (isBlankTextRange(t, lines.get(base)[0], lines.get(base)[1])) {
            int found = -1;
            for (int i = base - 1; i >= 0; i--) { if (!isBlankTextRange(t, lines.get(i)[0], lines.get(i)[1])) { found = i; break; } }
            if (found < 0) { for (int i = base + 1; i < lines.size(); i++) { if (!isBlankTextRange(t, lines.get(i)[0], lines.get(i)[1])) { found = i; break; } } }
            if (found < 0) return;
            base = found;
        }
        int first = base;
        while (first > 0 && !isBlankTextRange(t, lines.get(first - 1)[0], lines.get(first - 1)[1])) first--;
        int last = base;
        while (last < lines.size() - 1 && !isBlankTextRange(t, lines.get(last + 1)[0], lines.get(last + 1)[1])) last++;
        int start = lines.get(first)[0];
        int end = lines.get(last)[1];
        while (start < end && (t.charAt(start) == '\n' || t.charAt(start) == '\r')) start++;
        while (end > start && (t.charAt(end - 1) == '\n' || t.charAt(end - 1) == '\r')) end--;
        if (start < end) {
            try {
                ic.finishComposingText();
                ic.setSelection(start, end);
                mHasSelection = true;
                updateToolbarState();
            } catch (final Throwable ignored) {
            }
        }
    }

    private void selectWordAtCursor() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final android.view.inputmethod.ExtractedText et = getFullExtractedText(ic);
        if (et == null || et.text == null || et.text.length() == 0) return;
        final CharSequence t = et.text;
        final int len = t.length();
        int selStart = et.selectionStart;
        int selEnd = et.selectionEnd;
        if (selStart < 0 || selEnd < 0) return;
        if (selStart > selEnd) { final int tmp = selStart; selStart = selEnd; selEnd = tmp; }
        final boolean hasSelection = selEnd > selStart;

        int searchFrom;
        if (hasSelection) {
            // Repeated click: move to the previous word before current selection.
            searchFrom = selStart;
        } else {
            // First click: select word at/around cursor.
            searchFrom = selEnd;
        }

        int end = -1;
        int start = -1;
        if (hasSelection) {
            // Find previous word ending at or before searchFrom.
            int i = searchFrom;
            while (i > 0 && !isGestureWordChar(t.charAt(i - 1))) i--;
            if (i <= 0) return;
            end = i;
            start = i;
            while (start > 0 && isGestureWordChar(t.charAt(start - 1))) start--;
        } else {
            int anchor = searchFrom;
            // If cursor is not on/next to a word char, find nearest word char (prefer left, then right).
            boolean onWord = (anchor < len && isGestureWordChar(t.charAt(anchor))) || (anchor > 0 && isGestureWordChar(t.charAt(anchor - 1)));
            if (!onWord) {
                int l = anchor - 1;
                int r = anchor;
                boolean found = false;
                while (l >= 0 || r < len) {
                    if (l >= 0 && isGestureWordChar(t.charAt(l))) { anchor = l + 1; found = true; break; }
                    if (r < len && isGestureWordChar(t.charAt(r))) { anchor = r + 1; found = true; break; }
                    l--; r++;
                }
                if (!found) return;
            }
            start = anchor;
            end = anchor;
            while (start > 0 && isGestureWordChar(t.charAt(start - 1))) start--;
            while (end < len && isGestureWordChar(t.charAt(end))) end++;
        }

        if (start >= 0 && end > start) {
            try {
                ic.finishComposingText();
                ic.setSelection(start, end);
                mHasSelection = true;
                updateToolbarState();
            } catch (final Throwable ignored) {
            }
        }
    }

    private static boolean isBlankTextRange(final CharSequence t, final int start, final int end) {
        for (int i = start; i < end; i++) {
            if (!Character.isWhitespace(t.charAt(i))) return false;
        }
        return true;
    }

    private static boolean isGestureWordChar(final char c) {
        if (Character.isLetterOrDigit(c)) return true;
        if (c == '_' || c == '\'' || c == '\u2019' || c == '-') return true;
        final int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK;
    }

    private void selectLineAtCursor() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final android.view.inputmethod.ExtractedText et = getFullExtractedText(ic);
        if (et == null || et.text == null || et.text.length() == 0) return;
        final CharSequence t = et.text;
        final int len = t.length();
        int cursor = Math.min(et.selectionStart, et.selectionEnd);
        if (cursor < 0) cursor = 0;
        if (cursor > len) cursor = len;
        int lineStart = cursor;
        while (lineStart > 0 && t.charAt(lineStart - 1) != '\n') lineStart--;
        int lineEnd = cursor;
        while (lineEnd < len && t.charAt(lineEnd) != '\n') lineEnd++;
        if (lineStart == lineEnd && cursor > 0 && t.charAt(cursor - 1) == '\n') {
            lineEnd = cursor - 1;
            lineStart = lineEnd;
            while (lineStart > 0 && t.charAt(lineStart - 1) != '\n') lineStart--;
        }
        while (lineEnd > lineStart && t.charAt(lineEnd - 1) == '\r') lineEnd--;
        if (lineStart < lineEnd) {
            try {
                ic.finishComposingText();
                ic.setSelection(lineStart, lineEnd);
                mHasSelection = true;
                updateToolbarState();
            } catch (final Throwable ignored) {
            }
        }
    }

    private final View.OnClickListener mToolbarClickListener = new View.OnClickListener() {
        @Override
        public void onClick(final View v) {
            final int id = v.getId();
            if (id == R.id.toolbar_copy) {
                if (mInputLogic != null && mInputLogic.mConnection != null && mInputLogic.mConnection.hasSelection()) {
                    mDeleteSwipeConsumed = true;
                }
                performContextAction(android.R.id.copy);
                updateToolbarState();
            } else if (id == R.id.toolbar_paste) {
                if (!hasClipboardText()) {
                    return;
                }
                pasteFromClipboard();
            } else if (id == R.id.toolbar_cut) {
                if (mInputLogic != null && mInputLogic.mConnection != null && mInputLogic.mConnection.hasSelection()) {
                    mDeleteSwipeConsumed = true;
                }
                performContextAction(android.R.id.cut);
                updateToolbarState();
            } else if (id == R.id.toolbar_undo) {
                performUndo();
            } else if (id == R.id.toolbar_select_all) {
                performContextAction(android.R.id.selectAll);
            } else if (id == R.id.toolbar_select_word) {
                selectWordAtCursor();
            } else if (id == R.id.toolbar_history) {
                toggleClipboardPanel();
            } else if (id == R.id.toolbar_email) {
                generateDdgEmail();
            } else if (id == R.id.toolbar_otp) {
                showOtpDialog();
            } else if (id == R.id.toolbar_gmail) {
                openGmailInbox();
            } else if (id == R.id.toolbar_quran) {
                toggleQuranPanel();
            } else if (id == R.id.toolbar_esc) {
                togglePrefixKey(KeyEvent.KEYCODE_ESCAPE);
            } else if (id == R.id.toolbar_ctrl) {
                togglePrefixKey(KeyEvent.KEYCODE_CTRL_LEFT);
            } else if (id == R.id.toolbar_tab) {
                togglePrefixKey(KeyEvent.KEYCODE_TAB);
            } else if (id == R.id.toolbar_f) {
                showFKeysDialog();
            }
        }
    };

    private void applyToolbarConfig() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup)) {
            return;
        }
        if (isEmojiPanelVisible()) {
            return;
        }
        final android.view.ViewGroup group = (android.view.ViewGroup) mToolbar;
        final java.util.List<ToolbarConfig.Item> items = ToolbarConfig.getItems(this);
        final java.util.Map<String, Integer> idMap = new java.util.HashMap<>();
        idMap.put(ToolbarConfig.ID_SELECT_ALL, R.id.toolbar_select_all);
        idMap.put(ToolbarConfig.ID_COPY, R.id.toolbar_copy);
        idMap.put(ToolbarConfig.ID_CUT, R.id.toolbar_cut);
        idMap.put(ToolbarConfig.ID_SELECT_WORD, R.id.toolbar_select_word);
        idMap.put(ToolbarConfig.ID_UNDO, R.id.toolbar_undo);
        idMap.put(ToolbarConfig.ID_EMAIL, R.id.toolbar_email);
        idMap.put(ToolbarConfig.ID_PASTE, R.id.toolbar_paste);
        idMap.put(ToolbarConfig.ID_CLIPBOARD, R.id.toolbar_history);
        idMap.put(ToolbarConfig.ID_OTP, R.id.toolbar_otp);
        idMap.put(ToolbarConfig.ID_GMAIL, R.id.toolbar_gmail);
        idMap.put(ToolbarConfig.ID_QURAN, R.id.toolbar_quran);
        idMap.put(ToolbarConfig.ID_TRANSLATE, R.id.toolbar_translate);
        // hide all known
        for (final Integer vid : idMap.values()) {
            final View v = group.findViewById(vid);
            if (v != null) v.setVisibility(View.GONE);
        }
        // add enabled in order
        for (final ToolbarConfig.Item item : items) {
            final Integer vid = idMap.get(item.id);
            if (vid == null) continue;
            final View v = group.findViewById(vid);
            if (v == null) continue;
            final boolean forceShow = (mIsEmailField && ToolbarConfig.ID_EMAIL.equals(item.id))
                    || ToolbarConfig.ID_PASTE.equals(item.id)
                    || ToolbarConfig.ID_UNDO.equals(item.id);
            if (!item.enabled && !forceShow) {
                v.setVisibility(View.GONE);
                continue;
            }
            v.setVisibility(View.VISIBLE);
            group.removeView(v);
            group.addView(v);
        }
        // hard ensure undo exists
        final View undoBtn = group.findViewById(R.id.toolbar_undo);
        if (undoBtn != null && undoBtn.getVisibility() != View.VISIBLE && mToolbarPage == 0) {
            undoBtn.setVisibility(View.VISIBLE);
        }
    }

    private void applyToolbarColors() {
        if (mToolbar == null) {
            return;
        }
        final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
        final int backgroundRes;
        final int foregroundRes;
        if (themeId == KeyboardTheme.THEME_ID_DARK || themeId == KeyboardTheme.THEME_ID_DARK_BORDER) {
            backgroundRes = R.color.background_lxx_dark;
            foregroundRes = R.color.key_text_color_lxx_dark;
        } else if (themeId == KeyboardTheme.THEME_ID_LIGHT
                || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
            backgroundRes = R.color.background_lxx_light;
            foregroundRes = R.color.key_text_color_lxx_light;
        } else {
            backgroundRes = R.color.background_lxx_system;
            foregroundRes = R.color.key_text_color_lxx_system;
        }
        mToolbar.setBackgroundColor(getResources().getColor(backgroundRes));
        updateToolbarState();
    }

    private boolean isEmojiPanelVisible() {
        return mEmojiPanelView != null && mEmojiPanelView.getVisibility() == View.VISIBLE;
    }

    private boolean isSymbolsPanelVisible() {
        return mSymbolsPanelView != null && mSymbolsPanelView.getVisibility() == View.VISIBLE;
    }

    private void updateToolbarState() {
        if (mToolbar == null) {
            return;
        }
        if (isEmojiPanelVisible()) {
            // keep emoji toolbar stable
            refreshEmojiToolbarIcons();
            return;
        }
        if (isSymbolsPanelVisible()) {
            refreshSymbolsToolbarIcons();
            return;
        }
        applyToolbarConfig();
        final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
        final int foregroundRes;
        if (themeId == KeyboardTheme.THEME_ID_DARK || themeId == KeyboardTheme.THEME_ID_DARK_BORDER) {
            foregroundRes = R.color.key_text_color_lxx_dark;
        } else if (themeId == KeyboardTheme.THEME_ID_LIGHT
                || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
            foregroundRes = R.color.key_text_color_lxx_light;
        } else {
            foregroundRes = R.color.key_text_color_lxx_system;
        }
        final int foreground = getResources().getColor(foregroundRes);
        final boolean hasClipboard = hasClipboardText();
        boolean hasSelection = mHasSelection;
        if (!hasSelection) {
            try {
                final InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    final CharSequence sel = ic.getSelectedText(0);
                    hasSelection = sel != null && sel.length() > 0;
                }
            } catch (Throwable ignored) {}
        }
        final boolean hasText = hasAnyInputText();
        setToolbarButtonState(R.id.toolbar_select_all, hasText, foreground);
        setToolbarButtonState(R.id.toolbar_select_word, hasText, foreground);
        setToolbarButtonState(R.id.toolbar_copy, hasSelection, foreground);
        setToolbarButtonState(R.id.toolbar_cut, hasSelection, foreground);
        setToolbarButtonState(R.id.toolbar_undo, !mUndoStack.isEmpty(), foreground);
        setToolbarButtonState(R.id.toolbar_paste, true, foreground);
        final View pasteBtn = mToolbar.findViewById(R.id.toolbar_paste);
        if (pasteBtn != null) {
            pasteBtn.setEnabled(true);
            pasteBtn.setClickable(true);
            pasteBtn.setAlpha(hasClipboard ? 1.0f : 0.35f);
        }
        setToolbarButtonState(R.id.toolbar_history, true, foreground);
        setToolbarButtonState(R.id.toolbar_otp, true, foreground);
        setToolbarButtonState(R.id.toolbar_gmail, true, foreground);
        final View quranBtn = mToolbar != null ? mToolbar.findViewById(R.id.toolbar_quran) : null;
        if (quranBtn != null) {
            quranBtn.setEnabled(true);
            quranBtn.setClickable(true);
            quranBtn.setAlpha(mQuranModeEnabled ? 1.0f : 0.35f);
            if (quranBtn instanceof android.widget.ImageButton) {
                ((android.widget.ImageButton) quranBtn).setColorFilter(mQuranModeEnabled ? 0xFF4CAF50 : foreground);
            }
        }
        setToolbarButtonState(R.id.toolbar_translate, hasText, foreground);
        final View trBtnState = mToolbar.findViewById(R.id.toolbar_translate);
        if (trBtnState instanceof ImageButton) {
            final boolean correctMode = "correct".equals(ToolbarConfig.getTranslateMode(this));
            ((ImageButton) trBtnState).setImageResource(correctMode ? R.drawable.ic_material_edit : R.drawable.ic_material_translate);
            trBtnState.setContentDescription(correctMode ? "AI Correct" : getString(R.string.toolbar_translate));
        }
        if (trBtnState != null) {
            trBtnState.setEnabled(true);
            trBtnState.setClickable(true);
            trBtnState.setAlpha(hasText ? 1.0f : 0.35f);
        }
        final boolean hasDdgToken = !ToolbarConfig.getDdgToken(this).isEmpty();
        setToolbarButtonState(R.id.toolbar_email, hasDdgToken, foreground);
        // keep email clickable even without token to show message
        final View emailBtn = mToolbar.findViewById(R.id.toolbar_email);
        if (emailBtn != null) {
            emailBtn.setEnabled(true);
            emailBtn.setClickable(true);
            emailBtn.setAlpha(hasDdgToken ? 1.0f : 0.35f);
        }
        // keep undo between cut and paste, and always available on page 1
        final View undo = mToolbar.findViewById(R.id.toolbar_undo);
        if (undo != null) {
            undo.setVisibility(View.VISIBLE);
            final android.view.ViewGroup g = (android.view.ViewGroup) mToolbar;
            final View cut = mToolbar.findViewById(R.id.toolbar_cut);
            final View paste = mToolbar.findViewById(R.id.toolbar_paste);
            if (cut != null && paste != null) {
                final int cutIdx = g.indexOfChild(cut);
                final int pasteIdx = g.indexOfChild(paste);
                final int undoIdx = g.indexOfChild(undo);
                if (cutIdx >= 0 && pasteIdx >= 0 && undoIdx >= 0 && (undoIdx < cutIdx || undoIdx > pasteIdx)) {
                    g.removeView(undo);
                    int newPasteIdx = g.indexOfChild(paste);
                    if (newPasteIdx >= 0) g.addView(undo, newPasteIdx);
                    else g.addView(undo);
                }
            }
        }
        final View trAlways = mToolbar.findViewById(R.id.toolbar_translate);
        if (trAlways != null) trAlways.setVisibility(View.VISIBLE);
        final int activePrefixColor = 0xFF4CAF50;
        setToolbarTextKeyColor(R.id.toolbar_esc,
                mPendingPrefixKey == KeyEvent.KEYCODE_ESCAPE ? activePrefixColor : foreground);
        setToolbarTextKeyColor(R.id.toolbar_tab,
                mPendingPrefixKey == KeyEvent.KEYCODE_TAB ? activePrefixColor : foreground);
        setToolbarTextKeyColor(R.id.toolbar_ctrl,
                mPendingPrefixKey == KeyEvent.KEYCODE_CTRL_LEFT ? activePrefixColor : foreground);
        setToolbarTextKeyColor(R.id.toolbar_f, foreground);
    }

    private void setToolbarTextKeyColor(final int id, final int color) {
        final View button = mToolbar.findViewById(id);
        if (button instanceof android.widget.TextView) {
            ((android.widget.TextView) button).setTextColor(color);
            button.setAlpha(1.0f);
        }
    }

    private void setToolbarButtonState(final int id, final boolean enabled, final int foreground) {
        final View button = mToolbar.findViewById(id);
        if (button instanceof ImageButton) {
            button.setEnabled(enabled);
            button.setClickable(enabled);
            ((ImageButton) button).setColorFilter(foreground);
            button.setAlpha(enabled ? 1.0f : 0.35f);
        }
    }

    private boolean hasAnyInputText() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        try {
            final CharSequence before = ic.getTextBeforeCursor(1, 0);
            if (before != null && before.length() > 0) return true;
            final CharSequence after = ic.getTextAfterCursor(1, 0);
            if (after != null && after.length() > 0) return true;
            final CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) return true;
            // Fallback: some editors return null; try extracted text
            final android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
            req.hintMaxChars = 1;
            req.hintMaxLines = 1;
            final android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
            if (et != null && et.text != null && et.text.length() > 0) return true;
        } catch (final Throwable ignored) {
        }
        return false;
    }

    private boolean hasClipboardText() {
        if (mClipboardManager == null) {
            return false;
        }
        try {
            if (!mClipboardManager.hasPrimaryClip()) return false;
            final ClipData clip = mClipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return false;
            final CharSequence text = clip.getItemAt(0).coerceToText(this);
            return text != null && text.length() > 0;
        } catch (final Throwable ignored) {
            // If we cannot read clipboard state (platform restriction), keep paste enabled.
            return true;
        }
    }

    private boolean isDarkThemeActive() {
        final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
        if (themeId == KeyboardTheme.THEME_ID_DARK || themeId == KeyboardTheme.THEME_ID_DARK_BORDER) {
            return true;
        }
        if (themeId == KeyboardTheme.THEME_ID_LIGHT
                || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
            return false;
        }
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void performContextAction(final int actionId) {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        if (actionId == android.R.id.selectAll) {
            selectAllText(ic);
            mHasSelection = true;
            updateToolbarState();
            return;
        }

        if (actionId == android.R.id.copy) {
            copySelection(ic);
            return;
        }

        if (actionId == android.R.id.cut) {
            cutSelection(ic);
            return;
        }

        ic.performContextMenuAction(actionId);
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isInputViewShown()) {
                    mInputLogic.reloadTextCache();
                }
                updateToolbarState();
            }
        }, 150);
    }

    private void selectAllText(final InputConnection ic) {
        try {
            final android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
            req.hintMaxChars = 200000;
            req.hintMaxLines = 10000;
            final android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
            if (et != null && et.text != null) {
                final int len = et.text.length();
                if (len > 0) {
                    ic.finishComposingText();
                    ic.setSelection(0, 0);
                    ic.setSelection(0, len);
                    mHasSelection = true;
                    updateToolbarState();
                    return;
                }
                mHasSelection = false;
                updateToolbarState();
                return;
            }
        } catch (final Throwable ignored) {
        }
        try {
            final CharSequence before = ic.getTextBeforeCursor(100000, 0);
            final CharSequence selected = ic.getSelectedText(0);
            final CharSequence after = ic.getTextAfterCursor(100000, 0);
            final int beforeLen = before == null ? 0 : before.length();
            final int selectedLen = selected == null ? 0 : selected.length();
            final int afterLen = after == null ? 0 : after.length();
            final int total = beforeLen + selectedLen + afterLen;
            if (total > 0) {
                ic.finishComposingText();
                ic.setSelection(0, total);
                final CharSequence sel = ic.getSelectedText(0);
                mHasSelection = sel != null && sel.length() > 0;
                updateToolbarState();
                return;
            }
        } catch (final Throwable t) {
            Log.w(TAG, "Select all fallback failed", t);
        }
        mHasSelection = false;
        updateToolbarState();
    }

    private void copySelection(final InputConnection ic) {
        try {
            final CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                if (mClipboardManager != null) {
                    mClipboardManager.setPrimaryClip(ClipData.newPlainText("text", selected));
                }
                recordCurrentClip();
                ic.performContextMenuAction(android.R.id.copy);
                try {
                    final android.view.inputmethod.ExtractedTextRequest req = new android.view.inputmethod.ExtractedTextRequest();
                    req.hintMaxChars = 0;
                    final android.view.inputmethod.ExtractedText et = ic.getExtractedText(req, 0);
                    if (et != null) {
                        final int end = Math.max(et.selectionStart, et.selectionEnd);
                        ic.setSelection(end, end);
                    } else {
                        // Fallback: collapse selection by moving to selection end.
                        ic.finishComposingText();
                    }
                } catch (final Throwable ignored) {
                }
                mHasSelection = false;
                updateToolbarState();
                return;
            }
        } catch (final Throwable ignored) {
        }
        try {
            ic.performContextMenuAction(android.R.id.copy);
        } catch (final Throwable ignored) {
        }
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                recordCurrentClip();
                mHasSelection = false;
                updateToolbarState();
            }
        }, 150);
    }

    private void cutSelection(final InputConnection ic) {
        try {
            final CharSequence selected = ic.getSelectedText(0);
            if (selected != null && selected.length() > 0) {
                if (mClipboardManager != null) {
                    mClipboardManager.setPrimaryClip(ClipData.newPlainText("text", selected));
                }
                recordCurrentClip();
                ic.performContextMenuAction(android.R.id.cut);
                if (ic.getSelectedText(0) != null && ic.getSelectedText(0).length() > 0) {
                    ic.commitText("", 1);
                }
            } else {
                ic.performContextMenuAction(android.R.id.cut);
            }
        } catch (final Throwable ignored) {
            try { ic.performContextMenuAction(android.R.id.cut); } catch (final Throwable ignored2) {}
        }
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                recordCurrentClip();
                if (isInputViewShown()) {
                    mInputLogic.reloadTextCache();
                }
                mHasSelection = false;
                updateToolbarState();
            }
        }, 150);
    }

    private void generateDdgEmail() {
        final String token = ToolbarConfig.getDdgToken(this);
        if (token.isEmpty()) {
            Toast.makeText(this, R.string.toolbar_ddg_not_set, Toast.LENGTH_SHORT).show();
            return;
        }
        if (mLastDdgAlias == null || mLastDdgAlias.isEmpty()) {
            mLastDdgAlias = ToolbarConfig.getLastDdgAlias(this);
        }
        final InputConnection ic = getCurrentInputConnection();
        boolean replaceSelection = false;
        int deleteBefore = 0;
        int deleteAfter = 0;
        boolean replaceAll = false;
        if (ic != null) {
            try {
                final CharSequence selected = ic.getSelectedText(0);
                if (selected != null && selected.length() > 0) {
                    // replace selection
                    replaceSelection = true;
                } else if (mLastDdgAlias != null && !mLastDdgAlias.isEmpty()) {
                    final CharSequence before = ic.getTextBeforeCursor(mLastDdgAlias.length() + 8, 0);
                    if (before != null && before.toString().endsWith(mLastDdgAlias)) {
                        deleteBefore = mLastDdgAlias.length();
                    }
                }
                // if in email field and whole content looks like a single email, replace it
                if (!replaceSelection && deleteBefore == 0) {
                    final android.view.inputmethod.EditorInfo ei = getCurrentInputEditorInfo();
                    if (isEmailInputType(ei)) {
                        final CharSequence beforeFull = ic.getTextBeforeCursor(200, 0);
                        final CharSequence afterFull = ic.getTextAfterCursor(200, 0);
                        final String cur = ((beforeFull == null ? "" : beforeFull.toString()) + (afterFull == null ? "" : afterFull.toString())).trim();
                        if (!cur.isEmpty() && !cur.contains(" ") && !cur.contains("\n") && cur.contains("@") && cur.length() <= 120) {
                            deleteBefore = beforeFull == null ? 0 : beforeFull.length();
                            deleteAfter = afterFull == null ? 0 : afterFull.length();
                            replaceAll = true;
                        }
                    }
                }
            } catch (final Throwable ignored) {
            }
        }
        final boolean doReplaceSelection = replaceSelection;
        final int doDeleteBefore = deleteBefore;
        final int doDeleteAfter = deleteAfter;
        final boolean doReplaceAll = replaceAll;
        Toast.makeText(this, R.string.toolbar_ddg_generating, Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String resultEmail = null;
                String error = null;
                java.net.HttpURLConnection conn = null;
                try {
                    final java.net.URL url = new java.net.URL("https://quack.duckduckgo.com/api/email/addresses");
                    conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(15000);
                    conn.setRequestProperty("Authorization", "Bearer " + token);
                    conn.setRequestProperty("Accept", "application/json");
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
                    conn.setDoOutput(true);
                    conn.setFixedLengthStreamingMode(0);
                    conn.getOutputStream().close();
                    final int code = conn.getResponseCode();
                    final java.io.InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                    final java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
                    if (is != null) {
                        final byte[] buf = new byte[1024];
                        int n;
                        while ((n = is.read(buf)) > 0) baos.write(buf, 0, n);
                        is.close();
                    }
                    final String body = baos.toString("UTF-8");
                    if (code >= 200 && code < 300) {
                        final org.json.JSONObject obj = new org.json.JSONObject(body);
                        final String addr = obj.optString("address", "");
                        if (!addr.isEmpty()) {
                            resultEmail = addr.contains("@") ? addr : (addr + "@duck.com");
                        } else {
                            error = body;
                        }
                    } else {
                        error = "HTTP " + code;
                    }
                } catch (final Exception e) {
                    error = e.getClass().getSimpleName();
                } finally {
                    if (conn != null) conn.disconnect();
                }
                final String finalEmail = resultEmail;
                final String finalError = error;
                mHandler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (finalEmail != null) {
                            onDdgEmailGenerated(finalEmail, doReplaceSelection, doDeleteBefore, doDeleteAfter, doReplaceAll);
                        } else {
                            Toast.makeText(LatinIME.this, getString(R.string.toolbar_ddg_failed)
                                    + (finalError != null ? (": " + finalError) : ""), Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void onDdgEmailGenerated(final String email, final boolean replaceSelection, final int deleteBefore, final int deleteAfter, final boolean replaceAll) {
        final InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            try {
                if (replaceAll) {
                    ic.beginBatchEdit();
                    ic.deleteSurroundingText(deleteBefore, deleteAfter);
                    ic.commitText(email, 1);
                    ic.endBatchEdit();
                } else if (replaceSelection) {
                    // Selection will be replaced by commitText.
                    ic.commitText(email, 1);
                } else if (deleteBefore > 0) {
                    ic.beginBatchEdit();
                    ic.deleteSurroundingText(deleteBefore, 0);
                    ic.commitText(email, 1);
                    ic.endBatchEdit();
                } else {
                    ic.commitText(email, 1);
                }
            } catch (final Throwable ignored) {
            }
        }
        mLastDdgAlias = email;
        ToolbarConfig.setLastDdgAlias(this, email);
        GmailStore.setAlias(this, email);
        Toast.makeText(this, R.string.toolbar_ddg_generated, Toast.LENGTH_SHORT).show();
        updateToolbarState();
    }

    private void pasteFromClipboard() {
        if (!hasClipboardText()) {
            updateToolbarState();
            return;
        }
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            mInputLogic.mConnection.pasteClipboard();
            return;
        }
        try {
            final ClipData clip = mClipboardManager != null ? mClipboardManager.getPrimaryClip() : null;
            if (clip != null && clip.getItemCount() > 0) {
                final CharSequence text = clip.getItemAt(0).coerceToText(this);
                if (text != null && text.length() > 0) {
                    // Prefer direct commit for reliability across apps.
                    ic.commitText(text, 1);
                    mInputLogic.reloadTextCache();
                    updateToolbarState();
                    return;
                }
            }
        } catch (final Throwable ignored) {
        }
        try {
            ic.performContextMenuAction(android.R.id.paste);
        } catch (final Throwable ignored) {
            try { mInputLogic.mConnection.pasteClipboard(); } catch (final Throwable ignored2) {}
        }
        mHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isInputViewShown()) {
                    mInputLogic.reloadTextCache();
                }
                updateToolbarState();
            }
        }, 150);
    }

    private void pushUndoForDelete() {
        try {
            final InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            final CharSequence sel = ic.getSelectedText(0);
            if (sel != null && sel.length() > 0) {
                pushUndoText(sel.toString());
                return;
            }
            final CharSequence before = ic.getTextBeforeCursor(64, 0);
            if (before == null || before.length() == 0) return;
            final int len = lastGraphemeLength(before);
            if (len <= 0) return;
            final CharSequence deleted = before.subSequence(before.length() - len, before.length());
            if (deleted != null && deleted.length() > 0) pushUndoText(deleted.toString());
        } catch (final Throwable ignored) {}
    }

    private void pushUndoText(final String text) {
        if (text == null || text.isEmpty()) return;
        // merge simple single-char backspaces into one chunk for smoother undo
        if (mUndoStack.size() < 200) {
            mUndoStack.push(text);
        }
    }

    private static final String UNDO_FULL_MARK = "\u0000FULL\u0000";
    private static final String UNDO_SEL_MARK = "\u0000SEL\u0000";

    private void performUndo() {
        if (mUndoStack.isEmpty()) return;
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        final String text = mUndoStack.pop();
        try {
            if (text.startsWith(UNDO_FULL_MARK)) {
                // Undo a whole-field replacement (translation): restore the previous text.
                final String old = text.substring(UNDO_FULL_MARK.length());
                ic.beginBatchEdit();
                try {
                    final CharSequence before = ic.getTextBeforeCursor(100000, 0);
                    final CharSequence after = ic.getTextAfterCursor(100000, 0);
                    ic.deleteSurroundingText(before == null ? 0 : before.length(), after == null ? 0 : after.length());
                    if (!old.isEmpty()) ic.commitText(old, 1);
                } finally {
                    ic.endBatchEdit();
                }
            } else if (text.startsWith(UNDO_SEL_MARK)) {
                // Undo a selection translation: remove the translated text and restore original.
                final int sep = text.indexOf('\u0000', UNDO_SEL_MARK.length());
                if (sep > 0) {
                    final int transLen = Integer.parseInt(text.substring(UNDO_SEL_MARK.length(), sep));
                    final String old = text.substring(sep + 1);
                    final CharSequence before = ic.getTextBeforeCursor(transLen + 64, 0);
                    final int del = before == null ? 0 : Math.min(transLen, before.length());
                    if (del > 0) ic.deleteSurroundingText(del, 0);
                    if (!old.isEmpty()) ic.commitText(old, 1);
                }
            } else {
                ic.commitText(text, 1);
            }
        } catch (final Throwable ignored) {}
        updateToolbarState();
    }

    private int dialogTextColor() {
        try {
            final android.util.TypedValue tv = new android.util.TypedValue();
            if (getTheme().resolveAttribute(android.R.attr.textColorPrimary, tv, true)) {
                if (tv.resourceId != 0) return getResources().getColor(tv.resourceId);
                return tv.data;
            }
        } catch (Throwable ignored) {}
        return 0xFF888888;
    }

    private void showTranslateModeDialog() {
        try {
            final int fg = dialogTextColor();
            final android.widget.LinearLayout root = new android.widget.LinearLayout(this);
            root.setOrientation(android.widget.LinearLayout.VERTICAL);
            root.setPadding(dp(8), dp(8), dp(8), dp(8));
            final String targetLabel = translateTargetLabel(ToolbarConfig.getTranslateTarget(this));

            final android.widget.TextView translateRowText = new android.widget.TextView(this);
            final android.widget.TextView targetRowText = new android.widget.TextView(this);
            final AlertDialog[] dlgRef = new AlertDialog[1];

            final android.widget.LinearLayout translateRow = new android.widget.LinearLayout(this);
            translateRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            translateRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            translateRow.setPadding(dp(12), dp(12), dp(12), dp(12));
            translateRow.setClickable(true);
            final android.widget.ImageView trIcon = new android.widget.ImageView(this);
            trIcon.setImageResource(R.drawable.ic_material_translate);
            trIcon.setColorFilter(fg);
            translateRow.addView(trIcon, new android.widget.LinearLayout.LayoutParams(dp(24), dp(24)));
            translateRowText.setText("Translate  →  " + targetLabel);
            translateRowText.setTextColor(fg);
            translateRowText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            translateRowText.setPadding(dp(14), 0, 0, 0);
            translateRow.addView(translateRowText, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            translateRow.setOnClickListener(v -> {
                ToolbarConfig.setTranslateMode(this, "translate");
                updateToolbarState();
                if (dlgRef[0] != null) dlgRef[0].dismiss();
            });
            root.addView(translateRow, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

            final android.widget.LinearLayout correctRow = new android.widget.LinearLayout(this);
            correctRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            correctRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            correctRow.setPadding(dp(12), dp(12), dp(12), dp(12));
            correctRow.setClickable(true);
            final android.widget.ImageView corIcon = new android.widget.ImageView(this);
            corIcon.setImageResource(R.drawable.ic_material_edit);
            corIcon.setColorFilter(fg);
            correctRow.addView(corIcon, new android.widget.LinearLayout.LayoutParams(dp(24), dp(24)));
            final android.widget.TextView corText = new android.widget.TextView(this);
            corText.setText("AI Correct — تصحيح النص (جزائري / فصحى)");
            corText.setTextColor(fg);
            corText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            corText.setPadding(dp(14), 0, 0, 0);
            correctRow.addView(corText, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            correctRow.setOnClickListener(v -> {
                ToolbarConfig.setTranslateMode(this, "correct");
                updateToolbarState();
                if (dlgRef[0] != null) dlgRef[0].dismiss();
            });
            root.addView(correctRow, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

            targetRowText.setText("Target language: " + targetLabel + "  (tap to change)");
            targetRowText.setTextColor(fg);
            targetRowText.setAlpha(0.7f);
            targetRowText.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
            targetRowText.setPadding(dp(12), dp(8), dp(12), dp(12));
            targetRowText.setClickable(true);
            targetRowText.setOnClickListener(v -> {
                cycleTranslateTarget();
                final String nl = translateTargetLabel(ToolbarConfig.getTranslateTarget(this));
                targetRowText.setText("Target language: " + nl + "  (tap to change)");
                translateRowText.setText("Translate  →  " + nl);
            });
            root.addView(targetRowText, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

            final AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Translation / Correction")
                    .setView(root)
                    .setNegativeButton(android.R.string.cancel, null)
                    .create();
            dlgRef[0] = dialog;
            final android.view.Window window = dialog.getWindow();
            final android.view.Window windowTokenSource = getWindow().getWindow();
            final android.view.View tokenView = mInputView != null ? mInputView : windowTokenSource != null ? windowTokenSource.getDecorView() : null;
            if (window != null && tokenView != null && tokenView.getWindowToken() != null) {
                final android.view.WindowManager.LayoutParams lp = window.getAttributes();
                lp.token = tokenView.getWindowToken();
                lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
                window.setAttributes(lp);
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            }
            dialog.show();
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to show translate mode dialog", t);
        }
    }

    private String translateTargetLabel(final String code) {
        if ("fr".equalsIgnoreCase(code)) return "Français";
        if ("ar".equalsIgnoreCase(code)) return "العربية";
        return "English";
    }

    private void correctCurrentText() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence selected = null;
        try { selected = ic.getSelectedText(0); } catch (Throwable ignored) {}
        final boolean hadSelection = selected != null && selected.length() > 0;
        String text = hadSelection ? selected.toString() : "";
        if (!hadSelection) {
            try {
                final CharSequence before = ic.getTextBeforeCursor(10000, 0);
                final CharSequence after = ic.getTextAfterCursor(10000, 0);
                final StringBuilder sb = new StringBuilder();
                if (before != null) sb.append(before);
                if (after != null) sb.append(after);
                text = sb.toString();
            } catch (Throwable ignored) {}
        }
        final String inputText = text;
        if (inputText.trim().isEmpty()) return;
        String provider = ToolbarConfig.getTranslateProvider(this);
        String apiKey = ToolbarConfig.getTranslateKey(this, provider);
        if ("deepl".equals(provider) || apiKey.isEmpty()) {
            final String gk = ToolbarConfig.getTranslateKey(this, "groq");
            if (!gk.isEmpty()) { provider = "groq"; apiKey = gk; }
            else {
                final String gem = ToolbarConfig.getTranslateKey(this, "gemini");
                if (!gem.isEmpty()) { provider = "gemini"; apiKey = gem; }
            }
        }
        if (apiKey.isEmpty() || "deepl".equals(provider)) {
            android.widget.Toast.makeText(this, "Set API key in settings", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        final String useProvider = provider;
        final String useKey = apiKey;
        android.widget.Toast.makeText(this, "Correcting...", android.widget.Toast.LENGTH_SHORT).show();
        final boolean replaceAll = !hadSelection;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final String corrected = callCorrectApi(useProvider, useKey, inputText);
                    final String out = corrected == null ? "" : corrected.trim();
                    mHandler.post(new Runnable() {
                        @Override public void run() {
                            applyTranslation(replaceAll, out, inputText);
                        }
                    });
                } catch (final Exception e) {
                    mHandler.post(new Runnable() {
                        @Override public void run() {
                            android.widget.Toast.makeText(LatinIME.this, "Correct error: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private String correctionPrompt() {
        return "صحّح الأخطاء الإملائية وأخطاء الحروف والكتابة في النص العربي التالي. "
                + "النص قد يكون مكتوبًا باللهجة الجزائرية أو بالعربية الفصحى: "
                + "إن كان باللهجة الجزائرية فحافظ عليها تمامًا ولا تحوّله إلى الفصحى، "
                + "وإن كان بالفصحى فحافظ على الفصحى. "
                + "لا تغيّر الكلمات الصحيحة ولا المعنى ولا الأسلوب، وأصلح فقط الأخطاء الواضحة. "
                + "أخرج النص المصحّح فقط دون أي شرح أو تعليق أو علامات اقتباس.";
    }

    private String callCorrectApi(final String provider, final String apiKey, final String text) throws Exception {
        if ("groq".equals(provider)) return correctGroq(apiKey, text);
        return correctGemini(apiKey, text);
    }

    private String correctGemini(final String apiKey, final String text) throws Exception {
        final String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=" + java.net.URLEncoder.encode(apiKey, "UTF-8");
        final String prompt = correctionPrompt() + "\n\n" + text;
        final String body = "{\"contents\":[{\"parts\":[{\"text\":" + jsonString(prompt) + "}]}]}";
        final String resp = httpPostJson(url, body, null);
        return extractJsonString(resp, "text");
    }

    private String correctGroq(final String apiKey, final String text) throws Exception {
        final String url = "https://api.groq.com/openai/v1/chat/completions";
        final String prompt = correctionPrompt();
        final String body = "{\"model\":\"openai/gpt-oss-120b\",\"messages\":[{\"role\":\"system\",\"content\":" + jsonString(prompt) + "},{\"role\":\"user\",\"content\":" + jsonString(text) + "}],\"temperature\":0.1}";
        final String resp = httpPostJson(url, body, "Bearer " + apiKey);
        return extractJsonString(resp, "content");
    }

    private void cycleTranslateTarget() {
        final String cur = ToolbarConfig.getTranslateTarget(this);
        final String next;
        if ("en".equalsIgnoreCase(cur)) next = "fr";
        else if ("fr".equalsIgnoreCase(cur)) next = "ar";
        else next = "en";
        ToolbarConfig.setTranslateTarget(this, next);
        final String label = "en".equals(next) ? "English" : ("fr".equals(next) ? "Français" : "العربية");
        android.widget.Toast.makeText(this, label, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void translateCurrentText() {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence selected = null;
        try { selected = ic.getSelectedText(0); } catch (Throwable ignored) {}
        final boolean hadSelection = selected != null && selected.length() > 0;
        String text = hadSelection ? selected.toString() : "";
        if (!hadSelection) {
            try {
                final CharSequence before = ic.getTextBeforeCursor(10000, 0);
                final CharSequence after = ic.getTextAfterCursor(10000, 0);
                final StringBuilder sb = new StringBuilder();
                if (before != null) sb.append(before);
                if (after != null) sb.append(after);
                text = sb.toString();
            } catch (Throwable ignored) {}
        }
        final String inputText = text;
        if (inputText.trim().isEmpty()) return;
        final String provider = ToolbarConfig.getTranslateProvider(this);
        final String apiKey = ToolbarConfig.getTranslateKey(this, provider);
        final String target = ToolbarConfig.getTranslateTarget(this);
        if (apiKey.isEmpty()) {
            android.widget.Toast.makeText(this, "Set API key in settings", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        android.widget.Toast.makeText(this, "Translating...", android.widget.Toast.LENGTH_SHORT).show();
        final boolean replaceAll = !hadSelection;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final String translated = callTranslateApi(provider, apiKey, target, inputText);
                    final String out = translated == null ? "" : translated.trim();
                    mHandler.post(new Runnable() {
                        @Override public void run() {
                            applyTranslation(replaceAll, out, inputText);
                        }
                    });
                } catch (final Exception e) {
                    mHandler.post(new Runnable() {
                        @Override public void run() {
                            android.widget.Toast.makeText(LatinIME.this, "Translate error: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void applyTranslation(final boolean replaceAll, final String translated, final String original) {
        final InputConnection ic = getCurrentInputConnection();
        if (ic == null || translated == null) return;
        if (replaceAll) {
            ic.beginBatchEdit();
            try {
                final CharSequence before = ic.getTextBeforeCursor(100000, 0);
                final CharSequence after = ic.getTextAfterCursor(100000, 0);
                final int beforeLen = before == null ? 0 : before.length();
                final int afterLen = after == null ? 0 : after.length();
                final String oldText = (before == null ? "" : before.toString()) + (after == null ? "" : after.toString());
                pushUndoText(UNDO_FULL_MARK + oldText);
                ic.deleteSurroundingText(beforeLen, afterLen);
                ic.commitText(translated, 1);
            } finally {
                ic.endBatchEdit();
            }
        } else {
            pushUndoText(UNDO_SEL_MARK + translated.length() + "\u0000" + (original == null ? "" : original));
            ic.commitText(translated, 1);
        }
        // Translation succeeded: drop any swipe-delete selection so releasing the delete
        // finger does not delete the translated text.
        if (mDeleteSwipeActive) {
            mDeleteSwipeConsumed = true;
        }
        try {
            final int end = mInputLogic.mConnection.getExpectedSelectionEnd();
            mInputLogic.mConnection.setSelection(end, end);
            mInputLogic.reloadTextCache();
            mHasSelection = false;
        } catch (final Throwable ignored) {}
        updateToolbarState();
    }

    private String callTranslateApi(final String provider, final String apiKey, final String target, final String text) throws Exception {
        if ("deepl".equals(provider)) return translateDeepL(apiKey, target, text);
        if ("groq".equals(provider)) return translateGroq(apiKey, target, text);
        return translateGemini(apiKey, target, text);
    }

    private String translationPrompt(final String target) {
        final String lang;
        if ("ar".equalsIgnoreCase(target) || "arabic".equalsIgnoreCase(target)) lang = "Arabic";
        else if ("fr".equalsIgnoreCase(target) || "french".equalsIgnoreCase(target)) lang = "French";
        else if ("en".equalsIgnoreCase(target) || "english".equalsIgnoreCase(target)) lang = "English";
        else lang = target;
        return "Translate the following text to " + lang + ". Output only the translation. No introductions, no explanations, no notes, no quotes.";
    }

    private String translateGemini(final String apiKey, final String target, final String text) throws Exception {
        final String url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=" + java.net.URLEncoder.encode(apiKey, "UTF-8");
        final String prompt = translationPrompt(target) + "\n\n" + text;
        final String body = "{\"contents\":[{\"parts\":[{\"text\":" + jsonString(prompt) + "}]}]}";
        final String resp = httpPostJson(url, body, null);
        return extractJsonString(resp, "text");
    }

    private String translateGroq(final String apiKey, final String target, final String text) throws Exception {
        final String url = "https://api.groq.com/openai/v1/chat/completions";
        final String prompt = translationPrompt(target);
        final String body = "{\"model\":\"openai/gpt-oss-120b\",\"messages\":[{\"role\":\"system\",\"content\":" + jsonString(prompt) + "},{\"role\":\"user\",\"content\":" + jsonString(text) + "}],\"temperature\":0.2}";
        final String resp = httpPostJson(url, body, "Bearer " + apiKey);
        return extractJsonString(resp, "content");
    }

    private String translateDeepL(final String apiKey, final String target, final String text) throws Exception {
        final String endpoint = apiKey.toLowerCase().endsWith(":fx") ? "https://api-free.deepl.com/v2/translate" : "https://api.deepl.com/v2/translate";
        final String body = "text=" + java.net.URLEncoder.encode(text, "UTF-8") + "&target_lang=" + java.net.URLEncoder.encode(target.toUpperCase(java.util.Locale.ROOT), "UTF-8");
        final java.net.URL u = new java.net.URL(endpoint);
        final java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Authorization", "DeepL-Auth-Key " + apiKey);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        final byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        c.getOutputStream().write(bytes);
        final int code = c.getResponseCode();
        final java.io.InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        final String resp = readAll(is);
        if (code < 200 || code >= 300) throw new Exception("DeepL " + code + ": " + resp);
        return extractJsonString(resp, "text");
    }

    private String httpGetJson(final String url) throws Exception {
        final java.net.URL u = new java.net.URL(url);
        final java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
        c.setRequestMethod("GET");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "BlidaKeyboard/1.0");
        final int code = c.getResponseCode();
        final java.io.InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        final String resp = readAll(is);
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + resp);
        return resp;
    }

    private String httpPostJson(final String url, final String body, final String auth) throws Exception {
        final java.net.URL u = new java.net.URL(url);
        final java.net.HttpURLConnection c = (java.net.HttpURLConnection) u.openConnection();
        c.setRequestMethod("POST");
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        if (auth != null && !auth.isEmpty()) c.setRequestProperty("Authorization", auth);
        final byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        c.setFixedLengthStreamingMode(bytes.length);
        c.getOutputStream().write(bytes);
        final int code = c.getResponseCode();
        final java.io.InputStream is = (code >= 200 && code < 300) ? c.getInputStream() : c.getErrorStream();
        final String resp = readAll(is);
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code + ": " + resp);
        return resp;
    }

    private String readAll(final java.io.InputStream is) throws Exception {
        if (is == null) return "";
        final java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(is, java.nio.charset.StandardCharsets.UTF_8));
        final StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) { sb.append(line); }
        br.close();
        return sb.toString();
    }

    private String jsonString(final String s) {
        if (s == null) return "\"\"";
        String out = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
        return "\"" + out + "\"";
    }

    private String extractJsonString(final String json, final String key) throws Exception {
        if (json == null) throw new Exception("Empty response");
        final String needle = "\"" + key + "\"";
        String last = null;
        int idx = 0;
        while (true) {
            idx = json.indexOf(needle, idx);
            if (idx < 0) break;
            int colon = json.indexOf(':', idx + needle.length());
            if (colon < 0) break;
            int i = colon + 1;
            while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
            if (i < json.length() && json.charAt(i) == '"') {
                i++;
                final StringBuilder sb = new StringBuilder();
                boolean closed = false;
                while (i < json.length()) {
                    char c = json.charAt(i);
                    if (c == '\\') {
                        if (i + 1 >= json.length()) break;
                        char n = json.charAt(i + 1);
                        if (n == 'n') sb.append('\n');
                        else if (n == 'r') sb.append('\r');
                        else if (n == 't') sb.append('\t');
                        else if (n == '"') sb.append('"');
                        else if (n == '\\') sb.append('\\');
                        else if (n == 'u' && i + 5 < json.length()) {
                            try {
                                final int cp = Integer.parseInt(json.substring(i + 2, i + 6), 16);
                                sb.append((char) cp);
                                i += 6;
                                continue;
                            } catch (Exception ex) { sb.append('u'); i += 2; continue; }
                        } else sb.append(n);
                        i += 2;
                        continue;
                    }
                    if (c == '"') { closed = true; i++; break; }
                    sb.append(c);
                    i++;
                }
                if (closed) {
                    final String val = sb.toString();
                    if (val != null && !val.trim().isEmpty()) last = val;
                }
                idx = i;
                continue;
            }
            idx = colon + 1;
        }
        if (last != null) return last;
        throw new Exception("Could not parse response: " + (json.length() > 300 ? json.substring(0, 300) : json));
    }

    private void recordCurrentClip() {
        if (mClipboardManager == null) {
            updateToolbarState();
            return;
        }
        try {
            if (!mClipboardManager.hasPrimaryClip()) {
                updateToolbarState();
                return;
            }
            final ClipData clip = mClipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                updateToolbarState();
                return;
            }
            CharSequence text = clip.getItemAt(0).getText();
            if (text == null) {
                text = clip.getItemAt(0).coerceToText(this);
            }
            if (text != null && text.length() > 0) {
                ClipboardHistory.add(this, text.toString());
            }
        } catch (final Exception ignored) {
            // Clipboard access can be denied while the IME is not focused.
        }
        updateToolbarState();
    }

    private AlertDialog showImeDialog(final AlertDialog.Builder builder) {
        final AlertDialog dialog = builder.create();
        final android.view.Window window = dialog.getWindow();
        final android.view.Window windowTokenSource = getWindow().getWindow();
        final android.view.View tokenView = mInputView != null ? mInputView : windowTokenSource != null ? windowTokenSource.getDecorView() : null;
        if (window != null && tokenView != null && tokenView.getWindowToken() != null) {
            final android.view.WindowManager.LayoutParams lp = window.getAttributes();
            lp.token = tokenView.getWindowToken();
            lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
            window.setAttributes(lp);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
        try {
            dialog.show();
        } catch (final RuntimeException e) {
            Log.w(TAG, "Unable to show IME dialog", e);
        }
        return dialog;
    }

    private static android.graphics.drawable.GradientDrawable roundedBg(final int color, final int radiusDp, final float density) {
        final android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        gd.setColor(color);
        gd.setCornerRadius(radiusDp * density);
        return gd;
    }

    private void openGmailInbox() {
        try {
            if (GmailStore.isConfigured(this)) {
                showGmailInboxDialog();
            } else {
                final Intent intent = new Intent(this, rkr.simplekeyboard.inputmethod.latin.settings.GmailSettingsActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            }
        } catch (final Exception e) {
            Toast.makeText(this, R.string.gmail_not_configured, Toast.LENGTH_SHORT).show();
        }
    }



    // ===== Quran suggestions mode =====
    private boolean mQuranModeEnabled = false;
    private android.app.Dialog mQuranSuggestDialog;
    private android.widget.LinearLayout mQuranResultsList;
    private android.widget.TextView mQuranCountView;
    private String mQuranQuery = "";
    // Position in the field (length of text before cursor) at the moment Quran mode
    // was enabled. Suggestions only use text typed after this point.
    private int mQuranBaseLen = 0;
    private String mQuranTypedRaw = "";
    private final Runnable mQuranSearchRunnable = new Runnable() {
        @Override public void run() { performQuranSearch(); }
    };
    private final java.util.concurrent.atomic.AtomicInteger mQuranReqSeq = new java.util.concurrent.atomic.AtomicInteger(0);

    private void toggleQuranPanel() {
        mQuranModeEnabled = !mQuranModeEnabled;
        updateToolbarState();
        if (!mQuranModeEnabled) {
            mQuranBaseLen = 0;
            mQuranTypedRaw = "";
            hideQuranSuggestions();
            Toast.makeText(this, "وضع القرآن: إيقاف", Toast.LENGTH_SHORT).show();
        } else {
            // Ignore whatever was already in the field: start from the current cursor position.
            mQuranBaseLen = getQuranBeforeCursorLength();
            mQuranTypedRaw = "";
            mQuranQuery = "";
            hideQuranSuggestions();
            Toast.makeText(this, "وضع القرآن: اكتب للبحث عن آية", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isQuranModeEnabled() { return mQuranModeEnabled; }

    private void hideQuranSuggestions() {
        mHandler.removeCallbacks(mQuranSearchRunnable);
        try { if (mQuranSuggestDialog != null && mQuranSuggestDialog.isShowing()) mQuranSuggestDialog.dismiss(); } catch (Throwable ignored) {}
        mQuranSuggestDialog = null;
    }

    private void triggerQuranSuggestFromInput() {
        if (!mQuranModeEnabled) return;
        final String q = getQuranQueryFromInput();
        mQuranQuery = q;
        mHandler.removeCallbacks(mQuranSearchRunnable);
        if (q == null || q.trim().length() < 2) {
            hideQuranSuggestions();
            return;
        }
        mHandler.postDelayed(mQuranSearchRunnable, 80);
    }

    private int getQuranBeforeCursorLength() {
        try {
            final InputConnection ic = getCurrentInputConnection();
            if (ic == null) return 0;
            final CharSequence before = ic.getTextBeforeCursor(200000, 0);
            return before == null ? 0 : before.length();
        } catch (Throwable t) { return 0; }
    }

    private String getQuranTypedRaw() {
        try {
            final InputConnection ic = getCurrentInputConnection();
            if (ic == null) return "";
            final CharSequence before = ic.getTextBeforeCursor(200000, 0);
            if (before == null) return "";
            final String s = before.toString();
            if (mQuranBaseLen <= 0) return s;
            if (s.length() < mQuranBaseLen) return "";
            return s.substring(mQuranBaseLen);
        } catch (Throwable t) { return ""; }
    }

    private String getQuranQueryFromInput() {
        mQuranTypedRaw = getQuranTypedRaw();
        return mQuranTypedRaw.trim();
    }

    private void ensureQuranSuggestDialog() {
        if (mQuranSuggestDialog != null && mQuranSuggestDialog.isShowing() && mQuranResultsList != null) return;
        final android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        final int fg = themeTextColor(themed);
        final android.widget.LinearLayout root = new android.widget.LinearLayout(themed);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(6), dp(10), dp(6));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        mQuranCountView = new android.widget.TextView(themed);
        mQuranCountView.setTextColor(fg);
        mQuranCountView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        root.addView(mQuranCountView, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final android.widget.ScrollView sv = new android.widget.ScrollView(themed);
        mQuranResultsList = new android.widget.LinearLayout(themed);
        mQuranResultsList.setOrientation(android.widget.LinearLayout.VERTICAL);
        mQuranResultsList.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sv.addView(mQuranResultsList, new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));

        final android.app.Dialog dialog = new android.app.Dialog(themed);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        final android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setType(android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG);
            final IBinder token = mInputView != null ? mInputView.getWindowToken() : (mKeyboardSwitcher.getMainKeyboardView() != null ? mKeyboardSwitcher.getMainKeyboardView().getWindowToken() : null);
            if (token != null) window.getAttributes().token = token;
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0f);
            window.setGravity(android.view.Gravity.BOTTOM);
            final android.view.WindowManager.LayoutParams lp = window.getAttributes();
            final View kv = (mKeyboardSwitcher != null) ? mKeyboardSwitcher.getMainKeyboardView() : null;
            final int kbHeight = (kv != null && kv.getHeight() > 0) ? kv.getHeight() : dp(260);
            final int toolbarHeight = (mToolbar != null && mToolbar.getVisibility() == View.VISIBLE && mToolbar.getHeight() > 0) ? mToolbar.getHeight() : 0;
            lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = dp(220);
            lp.y = kbHeight + toolbarHeight; // place above keyboard
            window.setAttributes(lp);
        }
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        mQuranSuggestDialog = dialog;
    }

    private void performQuranSearch() {
        final String q = mQuranQuery == null ? "" : mQuranQuery.trim();
        if (!mQuranModeEnabled || q.length() < 2) { hideQuranSuggestions(); return; }
        final int seq = mQuranReqSeq.incrementAndGet();
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                final java.util.ArrayList<String[]> rows = new java.util.ArrayList<>();
                int count = 0;
                try {
                    final String encoded = java.net.URLEncoder.encode(q, "UTF-8");
                    final String json = httpGetJson("https://api.alquran.cloud/v1/search/" + encoded + "/all/quran-uthmani");
                    final org.json.JSONObject root = new org.json.JSONObject(json);
                    final org.json.JSONObject data = root.optJSONObject("data");
                    if (data != null) {
                        count = data.optInt("count", 0);
                        final org.json.JSONArray matches = data.optJSONArray("matches");
                        if (matches != null) {
                            for (int i = 0; i < matches.length() && i < 20; i++) {
                                final org.json.JSONObject m = matches.optJSONObject(i);
                                if (m == null) continue;
                                final String text = m.optString("text", "");
                                final org.json.JSONObject sObj = m.optJSONObject("surah");
                                final String sName = sObj != null ? sObj.optString("name", "") : "";
                                final int nInSurah = m.optInt("numberInSurah", 0);
                                rows.add(new String[]{sName + " : " + nInSurah, text});
                            }
                        }
                    } else {
                        err = "لا توجد نتائج";
                    }
                } catch (Throwable t) { err = "فشل البحث (إنترنت)"; }
                final String ferr = err;
                final int fcount = count;
                mHandler.post(new Runnable() {
                    @Override public void run() {
                        if (seq != mQuranReqSeq.get() || !mQuranModeEnabled) return;
                        if (rows.isEmpty()) {
                            hideQuranSuggestions();
                            return;
                        }
                        ensureQuranSuggestDialog();
                        if (mQuranResultsList == null || mQuranCountView == null) return;
                        mQuranResultsList.removeAllViews();
                        mQuranCountView.setText("آيات مقترحة: " + fcount);
                        final android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(LatinIME.this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
                        final int fg = themeTextColor(themed);
                        for (final String[] rowData : rows) {
                            final android.widget.LinearLayout row = new android.widget.LinearLayout(themed);
                            row.setOrientation(android.widget.LinearLayout.VERTICAL);
                            row.setPadding(dp(8), dp(10), dp(8), dp(10));
                            row.setClickable(true);
                            row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                            final android.widget.TextView meta = new android.widget.TextView(themed);
                            meta.setText(rowData[0]);
                            meta.setTextColor(fg);
                            meta.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                            meta.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                            row.addView(meta, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                            final android.widget.TextView body = new android.widget.TextView(themed);
                            body.setText(rowData[1]);
                            body.setTextColor(fg);
                            body.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
                            body.setLineSpacing(0, 1.25f);
                            body.setPadding(0, dp(4), 0, 0);
                            row.addView(body, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                            row.setOnClickListener(v -> onQuranSuggestionPicked(rowData[0], rowData[1]));
                            mQuranResultsList.addView(row, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
                            final View sep = new View(themed);
                            sep.setBackgroundColor(0x33888888);
                            mQuranResultsList.addView(sep, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
                        }
                    }
                });
            }
        }).start();
    }

    private void onQuranSuggestionPicked(final String ref, final String text) {
        try {
            final String full = text + " ﴿" + ref + "﴾";
            final InputConnection ic = getCurrentInputConnection();
            if (ic != null) {
                // Remove only the text typed since Quran mode was enabled (never previous text).
                final String raw = getQuranTypedRaw();
                if (raw.length() > 0) ic.deleteSurroundingText(raw.length(), 0);
                ic.commitText(full, 1);
            }
            hideQuranSuggestions();
            mQuranModeEnabled = false;
            mQuranBaseLen = 0;
            mQuranTypedRaw = "";
            updateToolbarState();
            if (mToolbar instanceof ToolbarPager) {
                ((ToolbarPager) mToolbar).setPage(0, true);
            }
            Toast.makeText(this, "تم إدراج الآية", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            hideQuranSuggestions();
            mQuranModeEnabled = false;
            updateToolbarState();
        }
    }

    private android.graphics.drawable.Drawable rippleBg(final int baseColor, final int rippleColor, final int radiusDp, final float density) {
        final android.graphics.drawable.GradientDrawable content = roundedBg(baseColor, radiusDp, density);
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(rippleColor), content, null);
    }

    private String callGroqMailExtract(final String apiKey, final String subject, final String body) throws Exception {
        final String url = "https://api.groq.com/openai/v1/chat/completions";
        final String prompt = "أنت محلل رسائل بريد إلكتروني. اقرأ موضوع الرسالة ونصها وحدد إن كانت رسالة تأكيد/تحقق/تفعيل حساب أو عملية (مثل رمز OTP أو رابط تأكيد/تفعيل/إعادة تعيين كلمة المرور). "
                + "إن لم تكن رسالة تأكيد أو لم تحتوِ على رمز تحقق أو رابط تأكيد، أعد فقط: {\"type\":\"none\"}\n"
                + "إن كانت تحتوي على رمز تحقق/OTP، أعد فقط: {\"type\":\"code\",\"value\":\"الرمز\"}\n"
                + "إن كانت تحتوي على رابط تأكيد/تفعيل، أعد فقط: {\"type\":\"link\",\"value\":\"https://...\"}\n"
                + "أعد JSON فقط دون أي شرح أو نص إضافي. إن وُجد رمز ورابط معًا فاختر رمز التحقق. لا تخترع أي رمز أو رابط غير موجود في الرسالة.";
        final String userText = "Subject: " + subject + "\n\n" + body;
        final String reqBody = "{\"model\":\"openai/gpt-oss-120b\",\"messages\":[{\"role\":\"system\",\"content\":" + jsonString(prompt) + "},{\"role\":\"user\",\"content\":" + jsonString(userText) + "}],\"temperature\":0}";
        final String resp = httpPostJson(url, reqBody, "Bearer " + apiKey);
        return extractJsonString(resp, "content");
    }

    private static org.json.JSONObject parseAiExtractJson(final String content) {
        if (content == null) return null;
        try {
            final int start = content.indexOf('{');
            final int end = content.lastIndexOf('}');
            if (start >= 0 && end > start) {
                return new org.json.JSONObject(content.substring(start, end + 1));
            }
        } catch (final Exception ignored) {
        }
        return null;
    }

    private static String findConfirmUrl(final String text) {
        if (text == null) return null;
        try {
            final java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://[^\\s<>\"')\\]]+").matcher(text);
            String first = null;
            while (m.find()) {
                String u = m.group();
                while (u.endsWith(".") || u.endsWith(",") || u.endsWith(";") || u.endsWith(")")) {
                    u = u.substring(0, u.length() - 1);
                }
                if (first == null) first = u;
                final String low = u.toLowerCase(java.util.Locale.ROOT);
                if (low.contains("confirm") || low.contains("verify") || low.contains("activat")
                        || low.contains("valid") || low.contains("token") || low.contains("auth")
                        || low.contains("reset") || low.contains("signup") || low.contains("register")
                        || low.contains("magic") || low.contains("login") || low.contains("callback")) {
                    return u;
                }
            }
            return first;
        } catch (final Exception ignored) {
            return null;
        }
    }

    private void showGmailInboxDialog() {
        final int colSurface = 0xFF1D1B20;
        final int colCard = 0xFF2B2930;
        final int colSurfaceVar = 0xFF49454F;
        final int colOnSurface = 0xFFE6E0E9;
        final int colOnSurfaceVar = 0xFFCAC4D0;
        final int colPrimary = 0xFFD0BCFF;
        final int colOnPrimaryContainer = 0xFFEADDFF;
        final int colPrimaryContainer = 0xFF4F378B;
        final int colSecondaryContainer = 0xFF4A4458;
        final int colOnSecondaryContainer = 0xFFE8DEF8;
        final int ripple = 0x40FFFFFF;
        final float density = getResources().getDisplayMetrics().density;

        final android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(dp(14), 0, dp(14), dp(16));
        final android.graphics.drawable.GradientDrawable sheetBg = new android.graphics.drawable.GradientDrawable();
        sheetBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        sheetBg.setColor(colSurface);
        final float r = 28 * density;
        sheetBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(sheetBg);

        // Drag handle
        final android.view.View handle = new android.view.View(this);
        final android.graphics.drawable.GradientDrawable handleBg = new android.graphics.drawable.GradientDrawable();
        handleBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        handleBg.setColor(0x66CAC4D0);
        handleBg.setCornerRadius(2 * density);
        handle.setBackground(handleBg);
        final android.widget.LinearLayout.LayoutParams hlp = new android.widget.LinearLayout.LayoutParams(dp(30), dp(4));
        hlp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = dp(10);
        hlp.bottomMargin = dp(8);
        root.addView(handle, hlp);

        // Compact header: generated alias email + status + refresh
        final android.widget.LinearLayout toolbar = new android.widget.LinearLayout(this);
        toolbar.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final android.widget.LinearLayout headerCol = new android.widget.LinearLayout(this);
        headerCol.setOrientation(android.widget.LinearLayout.VERTICAL);
        final android.widget.TextView aliasView = new android.widget.TextView(this);
        aliasView.setTextColor(colPrimary);
        aliasView.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        aliasView.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        aliasView.setSingleLine(true);
        aliasView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        aliasView.setPadding(dp(2), 0, dp(6), 0);
        aliasView.setClickable(true);
        headerCol.addView(aliasView, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final android.widget.TextView status = new android.widget.TextView(this);
        status.setTextColor(colOnSurfaceVar);
        status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        status.setSingleLine(true);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setPadding(dp(2), 0, dp(6), 0);
        headerCol.addView(status, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        toolbar.addView(headerCol, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final android.widget.ImageView refreshBtn = new android.widget.ImageView(this);
        refreshBtn.setImageResource(R.drawable.ic_material_refresh);
        refreshBtn.setColorFilter(colPrimary);
        refreshBtn.setPadding(dp(6), dp(6), dp(6), dp(6));
        refreshBtn.setBackground(rippleBg(colSurfaceVar, ripple, 16, density));
        refreshBtn.setClickable(true);
        toolbar.addView(refreshBtn, new android.widget.LinearLayout.LayoutParams(dp(32), dp(32)));
        root.addView(toolbar, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        // Messages list
        final android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setClipToPadding(false);
        sv.setPadding(0, dp(6), 0, dp(2));
        final android.widget.LinearLayout list = new android.widget.LinearLayout(this);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        sv.addView(list, new android.widget.ScrollView.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final android.widget.LinearLayout.LayoutParams svlp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(sv, svlp);

        // Compact message detail panel at the bottom
        final android.widget.LinearLayout detailPanel = new android.widget.LinearLayout(this);
        detailPanel.setOrientation(android.widget.LinearLayout.VERTICAL);
        detailPanel.setPadding(dp(14), dp(10), dp(14), dp(12));
        detailPanel.setBackground(roundedBg(colCard, 14, density));
        detailPanel.setVisibility(android.view.View.GONE);
        final android.widget.LinearLayout.LayoutParams detLp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        detLp.topMargin = dp(8);
        root.addView(detailPanel, detLp);

        final android.widget.LinearLayout detailHeader = new android.widget.LinearLayout(this);
        detailHeader.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        detailHeader.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final android.widget.TextView detailLabel = new android.widget.TextView(this);
        detailLabel.setText("Message");
        detailLabel.setTextColor(colPrimary);
        detailLabel.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        detailLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        detailHeader.addView(detailLabel, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final android.widget.TextView collapseBtn = new android.widget.TextView(this);
        collapseBtn.setText("\u2715");
        collapseBtn.setTextColor(colOnSurfaceVar);
        collapseBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        collapseBtn.setGravity(android.view.Gravity.CENTER);
        collapseBtn.setPadding(dp(6), 0, dp(6), 0);
        collapseBtn.setBackground(rippleBg(0x00000000, ripple, 12, density));
        collapseBtn.setClickable(true);
        detailHeader.addView(collapseBtn, new android.widget.LinearLayout.LayoutParams(dp(24), dp(24)));
        detailPanel.addView(detailHeader, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        final android.widget.TextView detailSubject = new android.widget.TextView(this);
        detailSubject.setTextColor(colOnSurface);
        detailSubject.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        detailSubject.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        detailSubject.setPadding(0, dp(2), 0, 0);
        detailPanel.addView(detailSubject);

        final android.widget.TextView detailFrom = new android.widget.TextView(this);
        detailFrom.setTextColor(colOnSurfaceVar);
        detailFrom.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
        detailFrom.setPadding(0, dp(1), 0, dp(4));
        detailPanel.addView(detailFrom);

        final android.widget.ScrollView detailBodyScroll = new android.widget.ScrollView(this);
        final android.widget.LinearLayout.LayoutParams dbslp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(90));
        detailPanel.addView(detailBodyScroll, dbslp);
        final android.widget.TextView detailBody = new android.widget.TextView(this);
        detailBody.setTextColor(colOnSurface);
        detailBody.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
        detailBody.setLineSpacing(0, 1.15f);
        detailBody.setTextIsSelectable(true);
        detailBodyScroll.addView(detailBody, new android.widget.ScrollView.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        final android.widget.LinearLayout[] selectedCard = {null};
        final android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());

        root.setLayoutParams(new android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        final android.app.Dialog dialog = new android.app.Dialog(new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert));
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);

        final Runnable collapseDetail = new Runnable() {
            @Override public void run() {
                detailPanel.setVisibility(android.view.View.GONE);
                if (selectedCard[0] != null) {
                    selectedCard[0].setBackground(roundedBg(colCard, 14, density));
                    selectedCard[0] = null;
                }
                root.requestLayout();
            }
        };
        collapseBtn.setOnClickListener(v -> collapseDetail.run());

        // Drag-to-dismiss from handle (and toolbar area)
        final android.view.View.OnTouchListener dragListener = new android.view.View.OnTouchListener() {
            private float mStartY;
            private boolean mDragging;
            @Override public boolean onTouch(final android.view.View v, final android.view.MotionEvent ev) {
                switch (ev.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        mStartY = ev.getRawY();
                        mDragging = true;
                        return true;
                    case android.view.MotionEvent.ACTION_MOVE:
                        if (mDragging) {
                            final float dy = Math.max(0f, ev.getRawY() - mStartY);
                            root.setTranslationY(dy);
                            root.setAlpha(1f - Math.min(0.2f, dy / Math.max(1f, (float) dp(600))));
                        }
                        return true;
                    case android.view.MotionEvent.ACTION_UP:
                    case android.view.MotionEvent.ACTION_CANCEL:
                        if (mDragging) {
                            mDragging = false;
                            final float dy = root.getTranslationY();
                            if (dy > dp(80)) {
                                root.animate().translationY(dp(700)).alpha(0.7f).setDuration(180).withEndAction(dialog::dismiss).start();
                            } else {
                                root.animate().translationY(0f).alpha(1f).setDuration(180).start();
                            }
                        }
                        return true;
                }
                return false;
            }
        };
        handle.setOnTouchListener(dragListener);
        status.setOnTouchListener(dragListener);

        final Runnable load = new Runnable() {
            @Override public void run() {
                collapseDetail.run();
                final String aliasNow = ToolbarConfig.getLastDdgAlias(LatinIME.this);
                final String cfgAlias = GmailStore.getAlias(LatinIME.this);
                final String shownAlias = (aliasNow != null && !aliasNow.isEmpty()) ? aliasNow : cfgAlias;
                aliasView.setText((shownAlias == null || shownAlias.isEmpty()) ? "No generated email" : shownAlias);
                status.setText(R.string.gmail_loading);
                list.removeAllViews();
                new Thread(new Runnable() {
                    @Override public void run() {
                        final ImapMailReader.Result res = ImapMailReader.fetchRecent(LatinIME.this);
                        mainHandler.post(new Runnable() {
                            @Override public void run() {
                                if (!dialog.isShowing()) return;
                                if (res.error != null) {
                                    status.setText(res.error);
                                    return;
                                }
                                final List<MailItem> items = res.items;
                                if (items == null || items.isEmpty()) {
                                    status.setText(R.string.gmail_empty);
                                    return;
                                }
                                status.setText(items.size() + (items.size() == 1 ? " message" : " messages"));
                                final java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault());
                                int estimatedH = 0;
                                for (final MailItem item : items) {
                                    final android.widget.LinearLayout card = new android.widget.LinearLayout(LatinIME.this);
                                    card.setOrientation(android.widget.LinearLayout.VERTICAL);
                                    card.setPadding(dp(12), dp(10), dp(12), dp(8));
                                    card.setBackground(rippleBg(colCard, 0x22FFFFFF, 14, density));
                                    card.setClickable(true);
                                    estimatedH += dp(76);

                                    final String subjectStr = item.subject == null ? "" : item.subject;
                                    final String fromStr = item.from == null ? "" : item.from;
                                    final String bodyText = item.bodyPreview == null ? "" : item.bodyPreview;
                                    final String timeStr = item.receivedAt > 0 ? fmt.format(new java.util.Date(item.receivedAt)) : "";

                                    final android.widget.TextView subject = new android.widget.TextView(LatinIME.this);
                                    subject.setText(subjectStr.trim().isEmpty() ? "(No subject)" : subjectStr);
                                    subject.setTextColor(colOnSurface);
                                    subject.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
                                    subject.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                                    subject.setMaxLines(1);
                                    subject.setEllipsize(android.text.TextUtils.TruncateAt.END);
                                    card.addView(subject);

                                    final android.widget.LinearLayout fromRow = new android.widget.LinearLayout(LatinIME.this);
                                    fromRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                                    fromRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
                                    final android.widget.LinearLayout.LayoutParams flp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                                    flp.topMargin = dp(2);
                                    final android.widget.TextView from = new android.widget.TextView(LatinIME.this);
                                    from.setText(fromStr);
                                    from.setTextColor(colOnSurfaceVar);
                                    from.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
                                    from.setSingleLine(true);
                                    from.setEllipsize(android.text.TextUtils.TruncateAt.END);
                                    fromRow.addView(from, new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                                    if (!timeStr.isEmpty()) {
                                        final android.widget.TextView meta = new android.widget.TextView(LatinIME.this);
                                        meta.setText(timeStr);
                                        meta.setTextColor(0xFF938F99);
                                        meta.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10);
                                        final android.widget.LinearLayout.LayoutParams mlp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                                        mlp.setMarginStart(dp(6));
                                        fromRow.addView(meta, mlp);
                                    }
                                    card.addView(fromRow, flp);

                                    final android.widget.TextView body = new android.widget.TextView(LatinIME.this);
                                    body.setText(bodyText);
                                    body.setTextColor(colOnSurfaceVar);
                                    body.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                                    body.setMaxLines(2);
                                    body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                                    body.setLineSpacing(0, 1.12f);
                                    final android.widget.LinearLayout.LayoutParams blp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                                    blp.topMargin = dp(5);
                                    card.addView(body, blp);
                                    estimatedH += Math.min(2, Math.max(1, bodyText.length() / 42 + 1)) * dp(16);

                                    final android.widget.LinearLayout footerRow = new android.widget.LinearLayout(LatinIME.this);
                                    footerRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                                    footerRow.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                                    final android.widget.LinearLayout.LayoutParams frlp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                                    frlp.topMargin = dp(5);

                                    final android.widget.TextView aiBtn = new android.widget.TextView(LatinIME.this);
                                    aiBtn.setText("Extract");
                                    aiBtn.setTextColor(colOnPrimaryContainer);
                                    aiBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
                                    aiBtn.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                                    aiBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
                                    aiBtn.setBackground(rippleBg(colPrimaryContainer, ripple, 14, density));
                                    aiBtn.setClickable(true);
                                    footerRow.addView(aiBtn, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
                                    card.addView(footerRow, frlp);

                                    card.setOnClickListener(v -> {
                                        if (selectedCard[0] == card) {
                                            collapseDetail.run();
                                            return;
                                        }
                                        if (selectedCard[0] != null) selectedCard[0].setBackground(roundedBg(colCard, 14, density));
                                        selectedCard[0] = card;
                                        card.setBackground(rippleBg(colSurfaceVar, ripple, 14, density));
                                        detailSubject.setText(subjectStr.trim().isEmpty() ? "(No subject)" : subjectStr);
                                        detailFrom.setText(fromStr + (timeStr.isEmpty() ? "" : "  \u00b7  " + timeStr));
                                        detailBody.setText(bodyText);
                                        final int lines = Math.max(1, bodyText.length() / 38 + bodyText.split("\n").length);
                                        final int maxDetailBody = Math.min((int) (getResources().getDisplayMetrics().heightPixels * 0.22f), dp(150));
                                        dbslp.height = Math.max(dp(90), Math.min(maxDetailBody, lines * dp(18) + dp(10)));
                                        detailBodyScroll.scrollTo(0, 0);
                                        detailBodyScroll.requestLayout();
                                        detailPanel.setVisibility(android.view.View.VISIBLE);
                                        root.requestLayout();
                                    });

                                    aiBtn.setOnClickListener(v -> {
                                        final String groqKey = ToolbarConfig.getTranslateKey(LatinIME.this, "groq");
                                        if (groqKey == null || groqKey.isEmpty()) {
                                            Toast.makeText(LatinIME.this, "Set Groq API key in settings", Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        aiBtn.setEnabled(false);
                                        aiBtn.setAlpha(0.6f);
                                        aiBtn.setText("...");
                                        new Thread(new Runnable() {
                                            @Override public void run() {
                                                String type = "none";
                                                String value = "";
                                                String error = null;
                                                try {
                                                    final String content = callGroqMailExtract(groqKey, subjectStr, bodyText);
                                                    final org.json.JSONObject parsed = parseAiExtractJson(content);
                                                    if (parsed != null) {
                                                        type = parsed.optString("type", "none").trim().toLowerCase(java.util.Locale.ROOT);
                                                        value = parsed.optString("value", "").trim();
                                                    }
                                                } catch (final Exception e) {
                                                    error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                                                }
                                                final String fType = type;
                                                final String fValue = value;
                                                final String fError = error;
                                                mainHandler.post(new Runnable() {
                                                    @Override public void run() {
                                                        if (!dialog.isShowing()) return;
                                                        aiBtn.setEnabled(true);
                                                        aiBtn.setAlpha(1f);
                                                        aiBtn.setText("Extract");
                                                        if (fError != null) {
                                                            Toast.makeText(LatinIME.this, "AI error: " + fError, Toast.LENGTH_LONG).show();
                                                            return;
                                                        }
                                                        if ("code".equals(fType) && !fValue.isEmpty()) {
                                                            aiBtn.setVisibility(android.view.View.GONE);
                                                            final android.widget.TextView chip = new android.widget.TextView(LatinIME.this);
                                                            chip.setText(fValue);
                                                            chip.setTextColor(colOnSecondaryContainer);
                                                            chip.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 13);
                                                            chip.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                                                            chip.setLetterSpacing(0.06f);
                                                            chip.setGravity(android.view.Gravity.CENTER);
                                                            chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                                                            chip.setBackground(rippleBg(colSecondaryContainer, 0x66FFFFFF, 8, density));
                                                            chip.setClickable(true);
                                                            chip.setOnClickListener(v2 -> {
                                                                copyMailText(fValue);
                                                                Toast.makeText(LatinIME.this, "Code copied", Toast.LENGTH_SHORT).show();
                                                            });
                                                            footerRow.addView(chip, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
                                                        } else if ("link".equals(fType) && !fValue.isEmpty()) {
                                                            String url = fValue.trim();
                                                            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://" + url;
                                                            final String allText = subjectStr + "\n" + bodyText;
                                                            if (!allText.contains(url) && !allText.contains(url.replaceFirst("^https?://", ""))) {
                                                                final String local = findConfirmUrl(allText);
                                                                if (local != null) url = local;
                                                            }
                                                            final String finalUrl = url;
                                                            aiBtn.setVisibility(android.view.View.GONE);
                                                            final android.widget.TextView linkBtn = new android.widget.TextView(LatinIME.this);
                                                            linkBtn.setText("Open link");
                                                            linkBtn.setTextColor(colPrimary);
                                                            linkBtn.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
                                                            linkBtn.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                                                            linkBtn.setPadding(dp(10), dp(4), dp(10), dp(4));
                                                            linkBtn.setBackground(rippleBg(colSurfaceVar, ripple, 8, density));
                                                            linkBtn.setClickable(true);
                                                            linkBtn.setOnClickListener(v2 -> {
                                                                try {
                                                                    final Intent bi = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(finalUrl));
                                                                    bi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                                                    startActivity(bi);
                                                                    dialog.dismiss();
                                                                } catch (final Throwable t) {
                                                                    Toast.makeText(LatinIME.this, "Cannot open link", Toast.LENGTH_SHORT).show();
                                                                }
                                                            });
                                                            footerRow.addView(linkBtn, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));
                                                        } else {
                                                            Toast.makeText(LatinIME.this, "No confirmation code found", Toast.LENGTH_SHORT).show();
                                                        }
                                                    }
                                                });
                                            }
                                        }).start();
                                    });

                                    final android.widget.LinearLayout.LayoutParams cardLp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                                    cardLp.bottomMargin = dp(8);
                                    list.addView(card, cardLp);
                                    estimatedH += dp(8);
                                }
                                root.requestLayout();
                            }
                        });
                    }
                }).start();
            }
        };

        final View.OnClickListener copyAlias = v -> {
            final String a = ToolbarConfig.getLastDdgAlias(LatinIME.this);
            final String c = GmailStore.getAlias(LatinIME.this);
            final String shown = (a != null && !a.isEmpty()) ? a : c;
            if (shown != null && !shown.isEmpty()) {
                copyMailText(shown);
                Toast.makeText(LatinIME.this, "Email copied", Toast.LENGTH_SHORT).show();
            }
        };
        aliasView.setOnClickListener(copyAlias);
        headerCol.setOnClickListener(copyAlias);
        headerCol.setClickable(true);
        refreshBtn.setOnClickListener(v -> load.run());

        final android.view.Window window = dialog.getWindow();
        final android.view.Window windowTokenSource = getWindow().getWindow();
        final android.view.View tokenView = mInputView != null ? mInputView : windowTokenSource != null ? windowTokenSource.getDecorView() : null;
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            window.setGravity(android.view.Gravity.BOTTOM);
            window.setWindowAnimations(R.style.BottomSheetAnimation);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            final android.view.WindowManager.LayoutParams lp = window.getAttributes();
            final android.view.View kv = (mKeyboardSwitcher != null) ? mKeyboardSwitcher.getMainKeyboardView() : null;
            final int kbHeight = (kv != null && kv.getHeight() > 0) ? kv.getHeight() : dp(260);
            final int toolbarHeight = (mToolbar != null && mToolbar.getVisibility() == View.VISIBLE && mToolbar.getHeight() > 0) ? mToolbar.getHeight() : 0;
            lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = kbHeight + toolbarHeight;
            lp.y = 0;
            lp.dimAmount = 0.32f;
            if (tokenView != null && tokenView.getWindowToken() != null) {
                lp.token = tokenView.getWindowToken();
                lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            }
            window.setAttributes(lp);
        }
        try {
            dialog.show();
            load.run();
        } catch (final RuntimeException e) {
            Log.w(TAG, "Unable to show mail sheet", e);
        }
    }

    private java.util.List<String> extractMailCodes(final String subject, final String body) {
        final java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        final String text = ((subject == null ? "" : subject) + "\n" + (body == null ? "" : body));
        final java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<!\\d)(\\d{4,8})(?!\\d)").matcher(text);
        while (m.find() && out.size() < 6) {
            final String code = m.group(1);
            if (code.length() >= 4 && code.length() <= 8) out.add(code);
        }
        final java.util.regex.Matcher m2 = java.util.regex.Pattern.compile("(?<![A-Z0-9])([A-Z0-9]{4,6}-[A-Z0-9]{3,6})(?![A-Z0-9])").matcher(text.toUpperCase(java.util.Locale.US));
        while (m2.find() && out.size() < 8) {
            out.add(m2.group(1));
        }
        return new java.util.ArrayList<>(out);
    }

    private void copyMailText(final String text) {
        try {
            final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("mail", text));
        } catch (Throwable ignored) {}
    }

    private static android.graphics.drawable.GradientDrawable otpIconBadge() {
        final android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable();
        gd.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        gd.setColor(0x22888888);
        return gd;
    }

    private static int themeTextColor(final android.content.Context ctx) {
        try {
            final android.util.TypedValue tv = new android.util.TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.textColorPrimary, tv, true)) {
                if (tv.resourceId != 0) return ctx.getResources().getColor(tv.resourceId);
                return tv.data;
            }
        } catch (Throwable ignored) {}
        return 0xFFEEEEEE;
    }

    private void showOtpDialog() {
        final List<BitwardenImport.Login> bwTotp = new java.util.ArrayList<>();
        try {
            for (BitwardenImport.Login l : BitwardenVaultStore.getLogins(this)) {
                if (l.totp != null && !l.totp.trim().isEmpty()) bwTotp.add(l);
            }
        } catch (Throwable ignored) {}
        final android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        final int fg = themeTextColor(themed);
        final android.widget.LinearLayout root = new android.widget.LinearLayout(themed);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(dp(8), dp(4), dp(8), dp(4));
        final AlertDialog[] dlgRef = new AlertDialog[1];

        if (bwTotp.isEmpty()) {
            final android.widget.TextView empty = new android.widget.TextView(themed);
            empty.setText("لا توجد رموز TOTP. استورد ملف Bitwarden من الإعدادات.");
            empty.setTextColor(fg);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(dp(16), dp(20), dp(16), dp(20));
            root.addView(empty, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            for (final BitwardenImport.Login l : bwTotp) {
                final android.widget.LinearLayout row = new android.widget.LinearLayout(themed);
                row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(56));
                row.setPadding(dp(10), dp(8), dp(10), dp(8));
                row.setClickable(true);

                final android.widget.ImageView icon = new android.widget.ImageView(themed);
                icon.setImageResource(OtpIcons.resolve(this, l.name + " " + l.uri));
                icon.setBackground(otpIconBadge());
                icon.setPadding(dp(8), dp(8), dp(8), dp(8));
                icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                row.addView(icon, new android.widget.LinearLayout.LayoutParams(dp(42), dp(42)));

                final android.widget.TextView name = new android.widget.TextView(themed);
                final String itemName = (l.name == null || "null".equalsIgnoreCase(l.name.trim())) ? "" : l.name.trim();
                final String itemUser = (l.username == null || "null".equalsIgnoreCase(l.username.trim())) ? "" : l.username.trim();
                final String itemUri = (l.uri == null || "null".equalsIgnoreCase(l.uri.trim())) ? "" : l.uri.trim();
                String label = itemName;
                if (label.isEmpty()) label = itemUser;
                if (label.isEmpty()) {
                    String dom = itemUri.replace("https://","").replace("http://","").replace("www.","");
                    if (dom.contains("/")) dom = dom.substring(0, dom.indexOf('/'));
                    label = dom;
                }
                if (label.isEmpty()) label = "Account";
                if (!itemName.isEmpty() && !itemUser.isEmpty()) label = itemName + " (" + itemUser + ")";
                String codePreview = "";
                try {
                    final String t = l.totp == null ? "" : l.totp.trim();
                    if (t.toLowerCase(java.util.Locale.ROOT).startsWith("otpauth://")) {
                        final android.net.Uri uri = android.net.Uri.parse(t);
                        final String secret = uri.getQueryParameter("secret");
                        final String digitsStr = uri.getQueryParameter("digits");
                        final String periodStr = uri.getQueryParameter("period");
                        final int digits = digitsStr == null ? 6 : Integer.parseInt(digitsStr);
                        final int period = periodStr == null ? 30 : Integer.parseInt(periodStr);
                        if (secret != null) codePreview = OtpUtils.generateTotp(secret, System.currentTimeMillis(), period, digits);
                    } else if (!t.isEmpty()) {
                        codePreview = OtpUtils.generateTotp(t, System.currentTimeMillis());
                    }
                } catch (Throwable ignored) {}
                name.setText(label + (codePreview != null && !codePreview.isEmpty() ? " : " + codePreview : ""));
                name.setTextColor(fg);
                name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
                name.setSingleLine(true);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);
                final android.widget.LinearLayout.LayoutParams nlp = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                nlp.setMarginStart(dp(14));
                row.addView(name, nlp);

                row.setOnClickListener(v -> {
                    String code = null;
                    try {
                        final String t = l.totp == null ? "" : l.totp.trim();
                        if (t.toLowerCase(java.util.Locale.ROOT).startsWith("otpauth://")) {
                            final android.net.Uri uri = android.net.Uri.parse(t);
                            final String secret = uri.getQueryParameter("secret");
                            final String digitsStr = uri.getQueryParameter("digits");
                            final String periodStr = uri.getQueryParameter("period");
                            final int digits = digitsStr == null ? 6 : Integer.parseInt(digitsStr);
                            final int period = periodStr == null ? 30 : Integer.parseInt(periodStr);
                            if (secret != null) code = OtpUtils.generateTotp(secret, System.currentTimeMillis(), period, digits);
                        } else {
                            code = OtpUtils.generateTotp(t, System.currentTimeMillis());
                        }
                    } catch (Throwable ignored) {}
                    if (code == null) {
                        Toast.makeText(LatinIME.this, R.string.toolbar_otp_invalid, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    final InputConnection ic = getCurrentInputConnection();
                    if (ic != null) ic.commitText(code, 1);
                    Toast.makeText(LatinIME.this, "Code copied", Toast.LENGTH_SHORT).show();
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    if (mToolbar instanceof ToolbarPager) ((ToolbarPager) mToolbar).setPage(0, true);
                });
                root.addView(row, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            }
        }

        final AlertDialog.Builder builder = new AlertDialog.Builder(themed);
        final android.widget.ScrollView sv = new android.widget.ScrollView(themed);
        sv.setFillViewport(false);
        sv.addView(root, new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        builder.setTitle("Bitwarden TOTP");
        builder.setView(sv);
        builder.setNegativeButton(android.R.string.cancel, null);
        dlgRef[0] = showImeDialog(builder);
    }

    private void showClipboardHistory() {
        final java.util.List<String> items = ClipboardHistory.load(this);
        if (items.isEmpty()) {
            Toast.makeText(this, R.string.clipboard_history_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        final android.widget.ScrollView sv = new android.widget.ScrollView(this);
        final android.widget.LinearLayout list = new android.widget.LinearLayout(this);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = dp(8);
        list.setPadding(pad, pad, pad, pad);
        sv.addView(list);

        final AlertDialog[] dlgRef = new AlertDialog[1];
        for (final String text : items) {
            final android.widget.LinearLayout card = new android.widget.LinearLayout(this);
            card.setOrientation(android.widget.LinearLayout.VERTICAL);
            card.setPadding(dp(10), dp(8), dp(10), dp(8));

            final android.widget.TextView tv = new android.widget.TextView(this);
            final String preview = text.length() > 140 ? text.substring(0, 140) + "..." : text;
            final boolean longText = text.length() > 140 || text.split("\n").length > 3;
            tv.setText(longText ? preview : text);
            tv.setMaxLines(longText ? 4 : 10);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            card.addView(tv);

            if (longText) {
                final android.widget.TextView more = new android.widget.TextView(this);
                more.setText("Read more");
                more.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12);
                more.setPadding(0, dp(4), 0, 0);
                final boolean[] expanded = {false};
                more.setOnClickListener(v -> {
                    expanded[0] = !expanded[0];
                    tv.setText(expanded[0] ? text : preview);
                    tv.setMaxLines(expanded[0] ? 1000 : 4);
                    more.setText(expanded[0] ? "Show less" : "Read more");
                });
                card.addView(more);
            }

            final android.widget.LinearLayout actions = new android.widget.LinearLayout(this);
            actions.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            actions.setGravity(android.view.Gravity.END);
            actions.setPadding(0, dp(6), 0, 0);

            final android.widget.ImageButton copyBtn = new android.widget.ImageButton(this);
            copyBtn.setImageResource(R.drawable.ic_material_content_copy);
            copyBtn.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            copyBtn.setOnClickListener(v -> {
                try {
                    final android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("text", text));
                    Toast.makeText(this, R.string.toolbar_copy, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {}
            });
            actions.addView(copyBtn, new android.widget.LinearLayout.LayoutParams(dp(40), dp(40)));

            final android.widget.ImageButton pinBtn = new android.widget.ImageButton(this);
            pinBtn.setImageResource(R.drawable.ic_material_push_pin);
            pinBtn.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            pinBtn.setOnClickListener(v -> {
                ClipboardHistory.togglePin(this, text);
                Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show();
                if (mClipboardPanel != null) mClipboardPanel.refresh();
            });
            actions.addView(pinBtn, new android.widget.LinearLayout.LayoutParams(dp(40), dp(40)));

            card.addView(actions);

            card.setOnClickListener(v -> {
                onTextInput(text);
                if (dlgRef[0] != null) dlgRef[0].dismiss();
            });

            final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(8));
            card.setLayoutParams(lp);
            list.addView(card);
        }

        final AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.clipboard_history_title)
                .setView(sv)
                .setNegativeButton(android.R.string.cancel, null);
        final AlertDialog dialog = builder.create();
        dlgRef[0] = dialog;
        final android.view.Window window = dialog.getWindow();
        final android.view.Window windowTokenSource = getWindow().getWindow();
        final android.view.View tokenView = mInputView != null ? mInputView : windowTokenSource != null ? windowTokenSource.getDecorView() : null;
        if (window != null && tokenView != null && tokenView.getWindowToken() != null) {
            final android.view.WindowManager.LayoutParams lp = window.getAttributes();
            lp.token = tokenView.getWindowToken();
            lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
            window.setAttributes(lp);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        }
        try {
            dialog.show();
        } catch (final RuntimeException e) {
            Log.w(TAG, "Unable to show clipboard history dialog", e);
        }
    }

    @Override
    public void setCandidatesView(final View view) {
        // To ensure that CandidatesView will never be set.
    }


    @Override
    public void onStartInput(final EditorInfo editorInfo, final boolean restarting) {
        mHandler.onStartInput(editorInfo, restarting);
    }

    @Override
    public void onStartInputView(final EditorInfo editorInfo, final boolean restarting) {
        hideEmojiPanel();
        hideSymbolsPanel();
        hideClipboardPanel();
        mHandler.onStartInputView(editorInfo, restarting);
    }

    @Override
    public void onFinishInputView(final boolean finishingInput) {
        hideEmojiPanel();
        hideSymbolsPanel();
        hideClipboardPanel();
        mInputLogic.clearCaches();
        mRichImm.resetSubtypeCycleOrder();
        mHandler.onFinishInputView(finishingInput);
    }

    @Override
    public void onFinishInput() {
        mHandler.onFinishInput();
    }

    @Override
    public void onCurrentSubtypeChanged() {
        mInputLogic.onSubtypeChanged();
        loadKeyboard();
    }

    private static boolean isEmailInputType(final EditorInfo editorInfo) {
        if (editorInfo == null) return false;
        final int inputType = editorInfo.inputType;
        final int klass = inputType & InputType.TYPE_MASK_CLASS;
        if (klass != InputType.TYPE_CLASS_TEXT) return false;
        final int variation = inputType & InputType.TYPE_MASK_VARIATION;
        return variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    }

    void onStartInputInternal(final EditorInfo editorInfo, final boolean restarting) {
        super.onStartInput(editorInfo, restarting);
        mHasSelection = false;
        mIsEmailField = isEmailInputType(editorInfo);
        mLastDdgAlias = "";

        // If the primary hint language does not match the current subtype language, then try
        // to switch to the primary hint language.
        // TODO: Support all the locales in EditorInfo#hintLocales.
        final Locale primaryHintLocale = EditorInfoCompatUtils.getPrimaryHintLocale(editorInfo);
        if (primaryHintLocale == null) {
            return;
        }
        mRichImm.setCurrentSubtype(primaryHintLocale);
    }

    void onStartInputViewInternal(final EditorInfo editorInfo, final boolean restarting) {
        updateSmartFieldActions(editorInfo);
        super.onStartInputView(editorInfo, restarting);
        TextStyle.sCurrentStyle = rkr.simplekeyboard.inputmethod.latin.settings.Settings.readTextStyle(
                rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat.getDeviceSharedPreferences(this));
        final boolean suppress = (android.os.SystemClock.uptimeMillis() < mEmojiSuppressHideUntil);
        if (!suppress) {
            hideEmojiPanel();
        }
        if (mToolbar != null) {
            try { applyToolbarConfig(); updateToolbarState(); } catch (final Throwable ignored) {}
        }

        // Switch to the null consumer to handle cases leading to early exit below, for which we
        // also wouldn't be consuming gesture data.
        final KeyboardSwitcher switcher = mKeyboardSwitcher;
        switcher.updateKeyboardTheme();
        final MainKeyboardView mainKeyboardView = switcher.getMainKeyboardView();
        // If we are starting input in a different text field from before, we'll have to reload
        // settings, so currentSettingsValues can't be final.
        SettingsValues currentSettingsValues = mSettings.getCurrent();

        if (editorInfo == null) {
            Log.e(TAG, "Null EditorInfo in onStartInputView()");
            if (DebugFlags.DEBUG_ENABLED) {
                throw new NullPointerException("Null EditorInfo in onStartInputView()");
            }
            return;
        }
        if (DebugFlags.DEBUG_ENABLED) {
            Log.d(TAG, "onStartInputView: editorInfo:"
                    + String.format("inputType=0x%08x imeOptions=0x%08x",
                            editorInfo.inputType, editorInfo.imeOptions));
            Log.d(TAG, "All caps = "
                    + ((editorInfo.inputType & InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS) != 0)
                    + ", sentence caps = "
                    + ((editorInfo.inputType & InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) != 0)
                    + ", word caps = "
                    + ((editorInfo.inputType & InputType.TYPE_TEXT_FLAG_CAP_WORDS) != 0));
        }
        Log.i(TAG, "Starting input. Cursor position = "
                + editorInfo.initialSelStart + "," + editorInfo.initialSelEnd +
                " Restarting = " + restarting);

        // In landscape mode, this method gets called without the input view being created.
        if (mainKeyboardView == null) {
            return;
        }

        final boolean inputTypeChanged = !currentSettingsValues.isSameInputType(editorInfo);
        final boolean isDifferentTextField = !restarting || inputTypeChanged;

        // The EditorInfo might have a flag that affects fullscreen mode.
        // Note: This call should be done by InputMethodService?
        updateFullscreenMode();

        // ALERT: settings have not been reloaded and there is a chance they may be stale.
        // In the practice, if it is, we should have gotten onConfigurationChanged so it should
        // be fine, but this is horribly confusing and must be fixed AS SOON AS POSSIBLE.

        // In some cases the input connection has not been reset yet and we can't access it. In
        // this case we will need to call loadKeyboard() later, when it's accessible, so that we
        // can go into the correct mode, so we need to do some housekeeping here.
        if (!isImeSuppressedByHardwareKeyboard()) {
            // The app calling setText() has the effect of clearing the composing
            // span, so we should reset our state unconditionally, even if restarting is true.
            // We also tell the input logic about the combining rules for the current subtype, so
            // it can adjust its combiners if needed.
            mInputLogic.startInput();

            // Some applications call onStartInputView without updating EditorInfo. In these cases
            // selection will be incorrect.
            mInputLogic.mConnection.reloadTextCache(editorInfo, restarting);
        }

        if (isDifferentTextField ||
                !currentSettingsValues.hasSameOrientation(getResources().getConfiguration())) {
            loadSettings();
        }
        if (isDifferentTextField) {
            mainKeyboardView.closing();
            currentSettingsValues = mSettings.getCurrent();

            switcher.loadKeyboard(editorInfo, currentSettingsValues, getCurrentAutoCapsState(),
                    getCurrentRecapitalizeState());
        } else {
            // TODO: Come up with a more comprehensive way to reset the keyboard layout when
            // a keyboard layout set doesn't get reloaded in this method.
            switcher.resetKeyboardStateToAlphabet(getCurrentAutoCapsState(),
                    getCurrentRecapitalizeState());
        }

        if (TRACE) Debug.startMethodTracing("/data/trace/latinime");
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        if (isInputViewShown())
            setNavigationBarColor();
    }

    @Override
    public void onWindowHidden() {
        hideEmojiPanel();
        hideSymbolsPanel();
        hideClipboardPanel();
        if (mQuranModeEnabled || mQuranSuggestDialog != null) {
            hideQuranSuggestions();
            mQuranModeEnabled = false;
            mQuranBaseLen = 0;
            mQuranTypedRaw = "";
            mQuranQuery = "";
            try { updateToolbarState(); } catch (Throwable ignored) {}
        }
        resetToolbarToFirstPage();
        super.onWindowHidden();
        final MainKeyboardView mainKeyboardView = mKeyboardSwitcher.getMainKeyboardView();
        if (mainKeyboardView != null) {
            mainKeyboardView.closing();
        }
    }

    void onFinishInputInternal() {
        super.onFinishInput();

        final MainKeyboardView mainKeyboardView = mKeyboardSwitcher.getMainKeyboardView();
        if (mainKeyboardView != null) {
            mainKeyboardView.closing();
        }
    }

    void onFinishInputViewInternal(final boolean finishingInput) {
        if (mAutofillInlineStrip != null) {
            mAutofillInlineStrip.removeAllViews();
            setAutofillInlineStripVisible(false);
        }
        // Leaving the keyboard disables Quran mode and returns the toolbar to the first page.
        if (mQuranModeEnabled || mQuranSuggestDialog != null) {
            hideQuranSuggestions();
            mQuranModeEnabled = false;
            mQuranBaseLen = 0;
            mQuranTypedRaw = "";
            mQuranQuery = "";
            try { updateToolbarState(); } catch (Throwable ignored) {}
        }
        resetToolbarToFirstPage();
        super.onFinishInputView(finishingInput);
    }

    private void resetToolbarToFirstPage() {
        mToolbarPage = 0;
        mPendingPrefixKey = 0;
        if (mFKeysDialog != null && mFKeysDialog.isShowing()) {
            try { mFKeysDialog.dismiss(); } catch (Throwable ignored) {}
        }
        mFKeysDialog = null;
        if (mToolbar instanceof ToolbarPager) {
            try { ((ToolbarPager) mToolbar).setPage(0, false); } catch (Throwable ignored) {}
        }
    }

    protected void deallocateMemory() {
        mKeyboardSwitcher.deallocateMemory();
    }

    @Override
    public void onUpdateSelection(final int oldSelStart, final int oldSelEnd,
            final int newSelStart, final int newSelEnd,
            final int composingSpanStart, final int composingSpanEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd,
                composingSpanStart, composingSpanEnd);
        final MainKeyboardView keyboardView = mKeyboardSwitcher.getMainKeyboardView();
        if (keyboardView != null && keyboardView.isInCursorMove()) {
            return;
        }

        Log.i(TAG, "Update Selection. Cursor position = " + newSelStart + "," + newSelEnd);

        mInputLogic.onUpdateSelection(newSelStart, newSelEnd);
        mHasSelection = (newSelStart != newSelEnd);
        if (isInputViewShown()) {
            mInputLogic.reloadTextCache();

            mKeyboardSwitcher.requestUpdatingShiftState(getCurrentAutoCapsState(),
                    getCurrentRecapitalizeState());
        }
        updateToolbarState();
        if (mQuranModeEnabled) {
            triggerQuranSuggestFromInput();
        }
    }

    @Override
    public void hideWindow() {
        mKeyboardSwitcher.onHideWindow();

        if (TRACE) Debug.stopMethodTracing();
        if (isShowingOptionDialog()) {
            mOptionsDialog.dismiss();
            mOptionsDialog = null;
        }
        super.hideWindow();
    }

    @Override
    public void onComputeInsets(final InputMethodService.Insets outInsets) {
        super.onComputeInsets(outInsets);
        // This method may be called before {@link #setInputView(View)}.
        if (mInputView == null) {
            return;
        }
        final View visibleKeyboardView = mKeyboardSwitcher.getVisibleKeyboardView();
        if (visibleKeyboardView == null) {
            return;
        }
        final int inputHeight = mInputView.getHeight();
        final int toolbarHeight = (mToolbar != null && mToolbar.getVisibility() == View.VISIBLE)
                ? mToolbar.getHeight() : 0;
        if (isImeSuppressedByHardwareKeyboard() && !visibleKeyboardView.isShown()) {
            // If there is a hardware keyboard and a visible software keyboard view has been hidden,
            // no visual element will be shown on the screen.
            outInsets.contentTopInsets = inputHeight;
            outInsets.visibleTopInsets = inputHeight;
            return;
        }
        final int visibleTopY = inputHeight - visibleKeyboardView.getHeight() - toolbarHeight;
        // Need to set expanded touchable region only if a keyboard view is being shown.
        if (visibleKeyboardView.isShown()) {
            final int touchLeft = 0;
            final int touchRight = mInputView.getWidth();
            final int touchTop = mKeyboardSwitcher.isShowingMoreKeysPanel() ? 0 : visibleTopY;
            final int touchBottom = inputHeight
                    // Extend touchable region below the keyboard.
                    + EXTENDED_TOUCHABLE_REGION_HEIGHT;
            outInsets.touchableInsets = InputMethodService.Insets.TOUCHABLE_INSETS_REGION;
            outInsets.touchableRegion.set(touchLeft, touchTop, touchRight, touchBottom);
        }
        outInsets.contentTopInsets = visibleTopY;
        outInsets.visibleTopInsets = visibleTopY;
    }

    @Override
    public boolean onShowInputRequested(final int flags, final boolean configChange) {
        if (isImeSuppressedByHardwareKeyboard()) {
            return true;
        }
        return super.onShowInputRequested(flags, configChange);
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        if (isImeSuppressedByHardwareKeyboard()) {
            // If there is a hardware keyboard, disable full screen mode.
            return false;
        }
        // Reread resource value here, because this method is called by the framework as needed.
        final boolean isFullscreenModeAllowed = Settings.readUseFullscreenMode(getResources());
        if (super.onEvaluateFullscreenMode() && isFullscreenModeAllowed) {
            // TODO: Remove this hack. Actually we should not really assume NO_EXTRACT_UI
            // implies NO_FULLSCREEN. However, the framework mistakenly does.  i.e. NO_EXTRACT_UI
            // without NO_FULLSCREEN doesn't work as expected. Because of this we need this
            // hack for now.  Let's get rid of this once the framework gets fixed.
            final EditorInfo ei = getCurrentInputEditorInfo();
            return !(ei != null && ((ei.imeOptions & EditorInfo.IME_FLAG_NO_EXTRACT_UI) != 0));
        }
        return false;
    }

    @Override
    public void updateFullscreenMode() {
        super.updateFullscreenMode();
        updateSoftInputWindowLayoutParameters();
    }

    private void updateSoftInputWindowLayoutParameters() {
        // Override layout parameters to expand {@link SoftInputWindow} to the entire screen.
        // See {@link InputMethodService#setinputView(View)} and
        // {@link SoftInputWindow#updateWidthHeight(WindowManager.LayoutParams)}.
        final Window window = getWindow().getWindow();
        ViewLayoutUtils.updateLayoutHeightOf(window, LayoutParams.MATCH_PARENT);
        // Force the IME window to span the full screen width. Otherwise, when the visible keyboard
        // block is narrower than the screen, the window shrink-wraps to the block width and stays
        // anchored to the left edge instead of centering with equal transparent side gutters.
        final android.view.WindowManager.LayoutParams windowLp = window.getAttributes();
        if (windowLp != null && windowLp.width != LayoutParams.MATCH_PARENT) {
            windowLp.width = LayoutParams.MATCH_PARENT;
            window.setAttributes(windowLp);
        }
        // This method may be called before {@link #setInputView(View)}.
        if (mInputView != null) {
            // In non-fullscreen mode, {@link InputView} and its parent inputArea should expand to
            // the entire screen and be placed at the bottom of {@link SoftInputWindow}.
            // In fullscreen mode, these shouldn't expand to the entire screen and should be
            // coexistent with {@link #mExtractedArea} above.
            // See {@link InputMethodService#setInputView(View) and
            // com.android.internal.R.layout.input_method.xml.
            final int layoutHeight = isFullscreenMode()
                    ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
            final View inputArea = window.findViewById(android.R.id.inputArea);
            ViewLayoutUtils.updateLayoutHeightOf(inputArea, layoutHeight);
            ViewLayoutUtils.updateLayoutGravityOf(inputArea, Gravity.BOTTOM);
            ViewLayoutUtils.updateLayoutHeightOf(mInputView, layoutHeight);
        }
    }

    int getCurrentAutoCapsState() {
        return mInputLogic.getCurrentAutoCapsState(mSettings.getCurrent(),
                mRichImm.getCurrentSubtype().getKeyboardLayoutSet());
    }

    int getCurrentRecapitalizeState() {
        return mInputLogic.getCurrentRecapitalizeState();
    }

    @Override
    public boolean onCustomRequest(final int requestCode) {
        switch (requestCode) {
            case Constants.CUSTOM_CODE_SHOW_INPUT_METHOD_PICKER:
                return showInputMethodPicker();
        }
        return false;
    }

    private boolean showInputMethodPicker() {
        if (isShowingOptionDialog()) {
            return false;
        }
        mOptionsDialog = mRichImm.showSubtypePicker(this,
                mKeyboardSwitcher.getMainKeyboardView().getWindowToken(), this);
        return mOptionsDialog != null;
    }

    public Locale getCurrentLayoutLocale() {
        return mLocale;
    }

    @Override
    public void onMoveCursorPointer(int steps) {
        if (mInputLogic.mConnection.hasCursorPosition()) {
            if (TextUtils.getLayoutDirectionFromLocale(getCurrentLayoutLocale()) == View.LAYOUT_DIRECTION_RTL)
                steps = -steps;

            steps = mInputLogic.mConnection.getUnicodeSteps(steps, true);
            if (steps == 0) {
                return;
            }
            final int selStart = mInputLogic.mConnection.getExpectedSelectionStart();
            final int selEnd = mInputLogic.mConnection.getExpectedSelectionEnd();
            final boolean hasSelection = mInputLogic.mConnection.hasSelection();
            if (hasSelection) {
                if (mSpaceSwipeAnchor < 0 || (mSpaceSwipeAnchor != selStart && mSpaceSwipeAnchor != selEnd)) {
                    // Anchor is the edge opposite the swipe direction so selection extends naturally.
                    mSpaceSwipeAnchor = (steps >= 0) ? selStart : selEnd;
                }
                final int anchor = mSpaceSwipeAnchor;
                int head = (anchor == selStart) ? selEnd : selStart;
                head += steps;
                final int newStart = Math.min(anchor, head);
                final int newEnd = Math.max(anchor, head);
                mInputLogic.mConnection.setSelection(newStart, newEnd);
            } else {
                mSpaceSwipeAnchor = -1;
                final int caret = selEnd + steps;
                mInputLogic.mConnection.setSelection(caret, caret);
            }
            hapticTickFeedback();
        } else {
            mSpaceSwipeAnchor = -1;
            for (; steps < 0; steps++)
                mInputLogic.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_LEFT);
            for (; steps > 0; steps--)
                mInputLogic.sendDownUpKeyEvent(KeyEvent.KEYCODE_DPAD_RIGHT);
            hapticTickFeedback();
        }
    }

    @Override
    public void onMoveDeletePointer(int steps) {
        if (mInputLogic.mConnection.hasCursorPosition()) {
            mDeleteSwipeActive = true;
            steps = mInputLogic.mConnection.getUnicodeSteps(steps, false);
            if (steps == 0) {
                return;
            }
            final int end = mInputLogic.mConnection.getExpectedSelectionEnd();
            final int start = mInputLogic.mConnection.getExpectedSelectionStart() + steps;
            mInputLogic.mConnection.setSelection(start, end);
            hapticTickFeedback();
            updateToolbarState();
        } else {
            for (; steps < 0; steps++) {
                pushUndoForDelete();
                mInputLogic.sendDownUpKeyEvent(KeyEvent.KEYCODE_DEL);
            }
            hapticTickFeedback();
            updateToolbarState();
        }
    }

    @Override
    public void onUpWithDeletePointerActive() {
        mDeleteSwipeActive = false;
        if (mDeleteSwipeConsumed) {
            mDeleteSwipeConsumed = false;
            updateToolbarState();
            return;
        }
        if (mInputLogic.mConnection.hasSelection()) {
            pushUndoForDelete();
            mInputLogic.mConnection.deleteSelectedText();
        }
        updateToolbarState();
    }

    @Override
    public void onUpWithSpacePointerActive() {
        // Keep mSpaceSwipeAnchor so the next space-swipe gesture can continue extending
        // the same selection. It is invalidated automatically when selection edges change.
        mInputLogic.reloadTextCache();
    }

    private boolean isShowingOptionDialog() {
        return mOptionsDialog != null && mOptionsDialog.isShowing();
    }

    public void switchToNextSubtype() {
        final IBinder token = getKeyboardToken();
        mRichImm.switchToNextInputMethod(token, !shouldSwitchToOtherInputMethods(token));
    }

    private IBinder getKeyboardToken() {
        final android.view.Window window = getWindow() != null ? getWindow().getWindow() : null;
        if (window != null && window.getAttributes() != null && window.getAttributes().token != null) {
            return window.getAttributes().token;
        }
        final View inputView = mKeyboardSwitcher.getMainKeyboardView();
        return inputView != null ? inputView.getWindowToken() : null;
    }

    // TODO: Instead of checking for alphabetic keyboard here, separate keycodes for
    // alphabetic shift and shift while in symbol layout and get rid of this method.
    private int getCodePointForKeyboard(final int codePoint) {
        if (Constants.CODE_SHIFT == codePoint) {
            final Keyboard currentKeyboard = mKeyboardSwitcher.getKeyboard();
            if (null != currentKeyboard && currentKeyboard.mId.isAlphabetKeyboard()) {
                return codePoint;
            }
            return Constants.CODE_SYMBOL_SHIFT;
        }
        return codePoint;
    }

    private void togglePrefixKey(final int keyCode) {
        final boolean wasActive = mPendingPrefixKey == keyCode;
        mPendingPrefixKey = 0;
        if (wasActive) {
            // Tapping the already active key again sends it by itself.
            sendHardwareKey(keyCode);
        } else {
            mPendingPrefixKey = keyCode;
            updateToolbarState();
        }
    }

    private void sendHardwareKey(final int keyCode) {
        sendHardwareKey(keyCode, 0);
    }

    private void sendHardwareKey(final int keyCode, final int extraMetaState) {
        final InputConnection ic = getCurrentInputConnection();
        final int prefix = mPendingPrefixKey;
        mPendingPrefixKey = 0;
        if (ic == null) {
            updateToolbarState();
            return;
        }
        final int flags = KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE;
        final int virtualKeyboard = android.view.KeyCharacterMap.VIRTUAL_KEYBOARD;
        if (prefix == KeyEvent.KEYCODE_CTRL_LEFT) {
            ic.sendKeyEvent(new KeyEvent(android.os.SystemClock.uptimeMillis(),
                    android.os.SystemClock.uptimeMillis(), KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_CTRL_LEFT, 0, 0, virtualKeyboard, 0, flags));
        } else if (prefix == KeyEvent.KEYCODE_ESCAPE || prefix == KeyEvent.KEYCODE_TAB) {
            final long t = android.os.SystemClock.uptimeMillis();
            ic.sendKeyEvent(new KeyEvent(t, t, KeyEvent.ACTION_DOWN, prefix, 0, 0,
                    virtualKeyboard, 0, flags));
            ic.sendKeyEvent(new KeyEvent(android.os.SystemClock.uptimeMillis(), t,
                    KeyEvent.ACTION_UP, prefix, 0, 0, virtualKeyboard, 0, flags));
        }
        int metaState = extraMetaState;
        if (prefix == KeyEvent.KEYCODE_CTRL_LEFT) {
            metaState |= KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON;
        }
        final long downTime = android.os.SystemClock.uptimeMillis();
        ic.sendKeyEvent(new KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, keyCode, 0,
                metaState, virtualKeyboard, 0, flags));
        ic.sendKeyEvent(new KeyEvent(android.os.SystemClock.uptimeMillis(), downTime,
                KeyEvent.ACTION_UP, keyCode, 0, metaState, virtualKeyboard, 0, flags));
        if (prefix == KeyEvent.KEYCODE_CTRL_LEFT) {
            ic.sendKeyEvent(new KeyEvent(android.os.SystemClock.uptimeMillis(), downTime,
                    KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CTRL_LEFT, 0, 0,
                    virtualKeyboard, 0, flags));
        }
        if (mInputLogic != null) mInputLogic.reloadTextCache();
        updateToolbarState();
    }

    private boolean handlePendingPrefixCode(final int codePoint) {
        if (mPendingPrefixKey == 0) return false;
        int keyCode = 0;
        int metaState = 0;
        if (codePoint > 0) {
            try {
                final KeyEvent[] events = android.view.KeyCharacterMap
                        .load(android.view.KeyCharacterMap.VIRTUAL_KEYBOARD)
                        .getEvents(new char[]{(char) codePoint});
                if (events != null && events.length > 0
                        && events[0].getKeyCode() != KeyEvent.KEYCODE_UNKNOWN) {
                    keyCode = events[0].getKeyCode();
                    metaState = events[0].getMetaState();
                }
            } catch (final Throwable ignored) {
            }
        } else if (codePoint == Constants.CODE_DELETE) {
            keyCode = KeyEvent.KEYCODE_DEL;
        }
        if (keyCode != 0) {
            sendHardwareKey(keyCode, metaState);
            return true;
        }
        // Character cannot be mapped to a hardware key: apply Esc/Tab alone, ignore Ctrl.
        final int prefix = mPendingPrefixKey;
        mPendingPrefixKey = 0;
        if (prefix == KeyEvent.KEYCODE_ESCAPE || prefix == KeyEvent.KEYCODE_TAB) {
            sendHardwareKey(prefix);
        } else {
            updateToolbarState();
        }
        return false;
    }

    private void showFKeysDialog() {
        if (mFKeysDialog != null && mFKeysDialog.isShowing()) return;
        final int colSurface = 0xFF1D1B20;
        final int colCard = 0xFF2B2930;
        final int colOnSurface = 0xFFE6E0E9;
        final int colOnSurfaceVar = 0xFFCAC4D0;
        final int colPrimary = 0xFFD0BCFF;
        final float density = getResources().getDisplayMetrics().density;

        final android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(dp(14), 0, dp(14), dp(16));
        final android.graphics.drawable.GradientDrawable sheetBg = new android.graphics.drawable.GradientDrawable();
        sheetBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        sheetBg.setColor(colSurface);
        final float r = 28 * density;
        sheetBg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(sheetBg);

        final android.view.View handle = new android.view.View(this);
        final android.graphics.drawable.GradientDrawable handleBg = new android.graphics.drawable.GradientDrawable();
        handleBg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        handleBg.setColor(0x66CAC4D0);
        handleBg.setCornerRadius(2 * density);
        handle.setBackground(handleBg);
        final android.widget.LinearLayout.LayoutParams hlp = new android.widget.LinearLayout.LayoutParams(dp(30), dp(4));
        hlp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = dp(10);
        hlp.bottomMargin = dp(8);
        root.addView(handle, hlp);

        final android.widget.LinearLayout header = new android.widget.LinearLayout(this);
        header.setOrientation(android.widget.LinearLayout.VERTICAL);
        header.setPadding(dp(2), 0, dp(2), dp(8));
        final android.widget.TextView title = new android.widget.TextView(this);
        title.setText("F1 - F12");
        title.setTextColor(colPrimary);
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        header.addView(title, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final android.widget.TextView subtitle = new android.widget.TextView(this);
        subtitle.setText("اختر مفتاحًا");
        subtitle.setTextColor(colOnSurfaceVar);
        subtitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 11);
        header.addView(subtitle, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        final android.widget.LinearLayout grid = new android.widget.LinearLayout(this);
        grid.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.addView(grid, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final android.app.Dialog dialog = new android.app.Dialog(new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert));
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(root);
        dialog.setCanceledOnTouchOutside(true);

        int keyNumber = 1;
        for (int rowIdx = 0; rowIdx < 3; rowIdx++) {
            final android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            for (int c = 0; c < 4; c++, keyNumber++) {
                final int keyCode = KeyEvent.KEYCODE_F1 + keyNumber - 1;
                final int shownNumber = keyNumber;
                final android.widget.TextView key = new android.widget.TextView(this);
                key.setText("F" + shownNumber);
                key.setGravity(android.view.Gravity.CENTER);
                key.setTextColor(colOnSurface);
                key.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 18);
                key.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
                key.setIncludeFontPadding(false);
                key.setClickable(true);
                key.setBackground(rippleBg(colCard, 0x22FFFFFF, 14, density));
                key.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(final View v) {
                        if (mFKeysDialog != null) {
                            try { mFKeysDialog.dismiss(); } catch (Throwable ignored) {}
                            mFKeysDialog = null;
                        }
                        sendHardwareKey(keyCode);
                    }
                });
                final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0,
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                final int margin = dp(4);
                lp.setMargins(margin, margin, margin, margin);
                row.addView(key, lp);
            }
            grid.addView(row, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        }

        mFKeysDialog = dialog;
        final android.app.Dialog shown = dialog;
        dialog.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override public void onDismiss(final android.content.DialogInterface d) {
                if (mFKeysDialog == shown) mFKeysDialog = null;
            }
        });
        final android.view.Window window = dialog.getWindow();
        final android.view.Window windowTokenSource = getWindow().getWindow();
        final android.view.View tokenView = mInputView != null ? mInputView : windowTokenSource != null ? windowTokenSource.getDecorView() : null;
        if (window != null) {
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            window.setGravity(android.view.Gravity.BOTTOM);
            window.setWindowAnimations(R.style.BottomSheetAnimation);
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            final android.view.WindowManager.LayoutParams lp = window.getAttributes();
            final android.view.View kv = (mKeyboardSwitcher != null) ? mKeyboardSwitcher.getMainKeyboardView() : null;
            final int kbHeight = (kv != null && kv.getHeight() > 0) ? kv.getHeight() : dp(260);
            final int toolbarHeight = (mToolbar != null && mToolbar.getVisibility() == View.VISIBLE && mToolbar.getHeight() > 0) ? mToolbar.getHeight() : 0;
            lp.width = android.view.ViewGroup.LayoutParams.MATCH_PARENT;
            lp.height = kbHeight + toolbarHeight;
            lp.y = 0;
            lp.dimAmount = 0.32f;
            if (tokenView != null && tokenView.getWindowToken() != null) {
                lp.token = tokenView.getWindowToken();
                lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            }
            window.setAttributes(lp);
        }
        try {
            dialog.show();
        } catch (final RuntimeException e) {
            Log.w(TAG, "Unable to show F keys sheet", e);
            mFKeysDialog = null;
        }
    }

    // Implementation of {@link KeyboardActionListener}.
    @Override
    public void onCodeInput(final int codePoint, final int x, final int y,
            final boolean isKeyRepeat) {
        final int remapped = remapBracketForArabic(getCodePointForKeyboard(codePoint));
        if (mPendingPrefixKey != 0 && handlePendingPrefixCode(remapped)) {
            return;
        }
        if (remapped >= 0) {
            try {
                final String style = rkr.simplekeyboard.inputmethod.latin.settings.Settings.readTextStyle(
                        rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat.getDeviceSharedPreferences(this));
                final String fancy = TextStyle.transform(style, remapped);
                if (fancy != null) {
                    final InputConnection ic = getCurrentInputConnection();
                    if (ic != null) {
                        ic.commitText(fancy, 1);
                        return;
                    }
                }
            } catch (final Throwable ignored) {}
        }
        final Event event = createSoftwareKeypressEvent(remapped, isKeyRepeat);
        onEvent(event);
    }

    // This method is public for testability of LatinIME, but also in the future it should
    // completely replace #onCodeInput.
    public void onEvent(final Event event) {
        if (event != null && event.mKeyCode == Constants.CODE_DELETE) {
            pushUndoForDelete();
        }
        final InputTransaction completeInputTransaction =
                mInputLogic.onCodeInput(mSettings.getCurrent(), event);
        updateStateAfterInputTransaction(completeInputTransaction);
        mKeyboardSwitcher.onEvent(event, getCurrentAutoCapsState(), getCurrentRecapitalizeState());
    }

    private boolean isRtlBracketLocale() {
        try {
            final Subtype subtype = mRichImm != null ? mRichImm.getCurrentSubtype() : null;
            final String locale = subtype != null ? String.valueOf(subtype.getLocale()) : "";
            final String l = locale.toLowerCase(java.util.Locale.ROOT);
            if (l.startsWith("ar") || l.startsWith("fa") || l.contains("arab")) return true;
        } catch (final Throwable ignored) {
        }
        return false;
    }

    private int remapBracketForArabic(final int codePoint) {
        if (!isRtlBracketLocale()) return codePoint;
        switch (codePoint) {
            case '(': return ')';
            case ')': return '(';
            case '[': return ']';
            case ']': return '[';
            case '{': return '}';
            case '}': return '{';
            case '<': return '>';
            case '>': return '<';
            default: return codePoint;
        }
    }

    // A helper method to split the code point and the key code. Ultimately, they should not be
    // squashed into the same variable, and this method should be removed.
    // public for testing, as we don't want to copy the same logic into test code
    public static Event createSoftwareKeypressEvent(final int keyCodeOrCodePoint, final boolean isKeyRepeat) {
        final int keyCode;
        final int codePoint;
        if (keyCodeOrCodePoint <= 0) {
            keyCode = keyCodeOrCodePoint;
            codePoint = Event.NOT_A_CODE_POINT;
        } else {
            keyCode = Event.NOT_A_KEY_CODE;
            codePoint = keyCodeOrCodePoint;
        }
        return Event.createSoftwareKeypressEvent(codePoint, keyCode, isKeyRepeat);
    }

    // Called from PointerTracker through the KeyboardActionListener interface
    @Override
    public void onTextInput(final String rawText) {
        String text = rawText;
        if (rawText != null && rawText.length() == 1) {
            final int cp = rawText.codePointAt(0);
            final int remapped = remapBracketForArabic(cp);
            if (remapped != cp) {
                text = new String(Character.toChars(remapped));
            }
        }
        // TODO: have the keyboard pass the correct key code when we need it.
        final Event event = Event.createSoftwareTextEvent(text, Constants.CODE_OUTPUT_TEXT);
        final InputTransaction completeInputTransaction =
                mInputLogic.onTextInput(mSettings.getCurrent(), event);
        updateStateAfterInputTransaction(completeInputTransaction);
        mKeyboardSwitcher.onEvent(event, getCurrentAutoCapsState(), getCurrentRecapitalizeState());
    }

    // Called from PointerTracker through the KeyboardActionListener interface
    @Override
    public void onFinishSlidingInput() {
        // User finished sliding input.
        mKeyboardSwitcher.onFinishSlidingInput(getCurrentAutoCapsState(),
                getCurrentRecapitalizeState());
    }

    private void loadKeyboard() {
        // Since we are switching languages, the most urgent thing is to let the keyboard graphics
        // update. LoadKeyboard does that, but we need to wait for buffer flip for it to be on
        // the screen. Anything we do right now will delay this, so wait until the next frame
        // before we do the rest, like reopening dictionaries and updating suggestions. So we
        // post a message.
        loadSettings();
        if (mKeyboardSwitcher.getMainKeyboardView() != null) {
            // Reload keyboard because the current language has been changed.
            mKeyboardSwitcher.loadKeyboard(getCurrentInputEditorInfo(), mSettings.getCurrent(),
                    getCurrentAutoCapsState(), getCurrentRecapitalizeState());
        }
    }

    /**
     * After an input transaction has been executed, some state must be updated. This includes
     * the shift state of the keyboard and suggestions. This method looks at the finished
     * inputTransaction to find out what is necessary and updates the state accordingly.
     * @param inputTransaction The transaction that has been executed.
     */
    private void updateStateAfterInputTransaction(final InputTransaction inputTransaction) {
        if (mQuranModeEnabled) {
            triggerQuranSuggestFromInput();
        }
        switch (inputTransaction.getRequiredShiftUpdate()) {
        case InputTransaction.SHIFT_UPDATE_LATER:
            mHandler.postUpdateShiftState();
            break;
        case InputTransaction.SHIFT_UPDATE_NOW:
            mKeyboardSwitcher.requestUpdatingShiftState(getCurrentAutoCapsState(),
                    getCurrentRecapitalizeState());
            break;
        default: // SHIFT_NO_UPDATE
        }
    }

    private void hapticAndAudioFeedback(final int code, final int repeatCount) {
        final MainKeyboardView keyboardView = mKeyboardSwitcher.getMainKeyboardView();
        if (keyboardView != null && keyboardView.isInDraggingFinger()) {
            // No need to feedback while finger is dragging.
            return;
        }
        if (repeatCount > 0) {
            if (code == Constants.CODE_DELETE && !mInputLogic.mConnection.canDeleteCharacters()) {
                // No need to feedback when repeat delete key will have no effect.
                return;
            }
            // TODO: Use event time that the last feedback has been generated instead of relying on
            // a repeat count to thin out feedback.
            if (repeatCount % PERIOD_FOR_AUDIO_AND_HAPTIC_FEEDBACK_IN_KEY_REPEAT == 0) {
                return;
            }
        }
        final AudioAndHapticFeedbackManager feedbackManager = AudioAndHapticFeedbackManager.getInstance();
        if (repeatCount == 0) {
            // TODO: Reconsider how to perform haptic feedback when repeating key.
            feedbackManager.performHapticFeedback(keyboardView);
        }
        feedbackManager.performAudioFeedback(code);
    }

    private void hapticTickFeedback() {
        final AudioAndHapticFeedbackManager feedbackManager = AudioAndHapticFeedbackManager.getInstance();
        feedbackManager.performTickFeedback();
    }

    // Callback of the {@link KeyboardActionListener}. This is called when a key is depressed;
    // release matching call is {@link #onReleaseKey(int,boolean)} below.
    @Override
    public void onPressKey(final int primaryCode, final int repeatCount,
            final boolean isSinglePointer) {
        mKeyboardSwitcher.onPressKey(primaryCode, isSinglePointer, getCurrentAutoCapsState(),
                getCurrentRecapitalizeState());
        hapticAndAudioFeedback(primaryCode, repeatCount);
    }

    // Callback of the {@link KeyboardActionListener}. This is called when a key is released;
    // press matching call is {@link #onPressKey(int,int,boolean)} above.
    @Override
    public void onReleaseKey(final int primaryCode, final boolean withSliding) {
        mKeyboardSwitcher.onReleaseKey(primaryCode, withSliding, getCurrentAutoCapsState(),
                getCurrentRecapitalizeState());
    }

    // receive ringer mode change.
    private final BroadcastReceiver mRingerModeChangeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(final Context context, final Intent intent) {
            final String action = intent.getAction();
            if (action.equals(AudioManager.RINGER_MODE_CHANGED_ACTION)) {
                AudioAndHapticFeedbackManager.getInstance().onRingerModeChanged();
            }
        }
    };

    public void showTextStylePicker() {
        final String[] styles = rkr.simplekeyboard.inputmethod.latin.TextStyle.STYLES;
        final CharSequence[] labels = new CharSequence[styles.length];
        final android.content.SharedPreferences prefs =
                rkr.simplekeyboard.inputmethod.compat.PreferenceManagerCompat.getDeviceSharedPreferences(this);
        final String current = rkr.simplekeyboard.inputmethod.latin.settings.Settings.readTextStyle(prefs);
        int checked = 0;
        for (int i = 0; i < styles.length; i++) {
            labels[i] = rkr.simplekeyboard.inputmethod.latin.TextStyle.label(styles[i]);
            if (styles[i].equals(current)) checked = i;
        }
        final android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.pref_text_style_title)
                .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(final android.content.DialogInterface d, final int which) {
                        final String selected = styles[which];
                        prefs.edit().putString(rkr.simplekeyboard.inputmethod.latin.settings.Settings.PREF_TEXT_STYLE, selected).apply();
                        rkr.simplekeyboard.inputmethod.latin.TextStyle.sCurrentStyle = selected;
                        try {
                            mKeyboardSwitcher.loadKeyboard(getCurrentInputEditorInfo(), mSettings.getCurrent(), getCurrentAutoCapsState(), getCurrentRecapitalizeState());
                        } catch (Throwable ignored) {}
                        android.widget.Toast.makeText(LatinIME.this, rkr.simplekeyboard.inputmethod.latin.TextStyle.label(selected), android.widget.Toast.LENGTH_SHORT).show();
                        d.dismiss();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        final android.app.AlertDialog dialog = builder.create();
        final android.view.Window window = dialog.getWindow();
        final android.view.WindowManager.LayoutParams lp = window.getAttributes();
        final android.os.IBinder token = mKeyboardSwitcher.getMainKeyboardView().getWindowToken();
        if (token != null) {
            lp.token = token;
            lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
        } else {
            lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        }
        window.setAttributes(lp);
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        dialog.show();
    }

    public void showEmojiPanel() {
        if (mInputView == null) return;
        try {
            hideSymbolsPanel();
            hideClipboardPanel();
            if (mEmojiPanel == null) {
                mEmojiPanel = new EmojiPanelHelper(this, new EmojiPanelHelper.Listener() {
                    @Override public void onEmoji(final String emoji) {
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.commitText(emoji, 1);
                        if (mEmojiPanel != null) mEmojiPanel.recordEmoji(emoji);
                    }
                    @Override public void onDelete() {
                        mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800;
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic == null) return;
                        try {
                            final CharSequence selected = ic.getSelectedText(0);
                            if (selected != null && selected.length() > 0) {
                                pushUndoText(selected.toString());
                                ic.commitText("", 1);
                                return;
                            }
                            final CharSequence before = ic.getTextBeforeCursor(64, 0);
                            if (before != null && before.length() > 0) {
                                final int len = Math.max(1, lastGraphemeLength(before));
                                pushUndoText(before.subSequence(before.length() - len, before.length()).toString());
                                ic.deleteSurroundingText(len, 0);
                            } else {
                                LatinIME.this.onPressKey(Constants.CODE_DELETE, 0, true);
                                LatinIME.this.onCodeInput(Constants.CODE_DELETE, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false);
                                LatinIME.this.onReleaseKey(Constants.CODE_DELETE, false);
                            }
                        } catch (final Throwable t) {
                            ic.deleteSurroundingText(1, 0);
                        }
                    }
                    @Override public void onDeleteDown() {
                        mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800;
                        LatinIME.this.onPressKey(Constants.CODE_DELETE, 0, true);
                    }
                    @Override public void onDeleteUp() {
                        LatinIME.this.onReleaseKey(Constants.CODE_DELETE, false);
                    }
                    @Override public void onDeleteSwipe(final int steps) {
                        mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800;
                        LatinIME.this.onMoveDeletePointer(steps);
                    }
                    @Override public void onDeleteSwipeRelease() {
                        mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800;
                        LatinIME.this.onUpWithDeletePointerActive();
                    }
                    @Override public void onBack() { hideEmojiPanel(); }
                    @Override public void onSpace() {
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.commitText(" ", 1);
                    }
                });
            }
            final View keyboardView = mKeyboardSwitcher.getMainKeyboardView();
            final android.view.ViewGroup container = keyboardView != null ? (android.view.ViewGroup) keyboardView.getParent() : null;
            if (container == null) return;
            if (mEmojiPanelView == null) {
                mEmojiPanelView = mEmojiPanel.getView();
                mEmojiPanelView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, keyboardView.getHeight() > 0 ? keyboardView.getHeight() : dp(260)));
                container.addView(mEmojiPanelView);
            } else {
                final android.widget.LinearLayout.LayoutParams lp = (android.widget.LinearLayout.LayoutParams) mEmojiPanelView.getLayoutParams();
                if (keyboardView.getHeight() > 0) { lp.height = keyboardView.getHeight(); mEmojiPanelView.setLayoutParams(lp); }
            }
            if (keyboardView != null) keyboardView.setVisibility(View.GONE);
            mEmojiPanelView.setVisibility(View.VISIBLE);
            if (mToolbar != null && mToolbar.getBackground() instanceof android.graphics.drawable.ColorDrawable) {
                mEmojiPanelView.setBackgroundColor(((android.graphics.drawable.ColorDrawable) mToolbar.getBackground()).getColor());
            } else {
                final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
                final int panelBg;
                if (themeId == KeyboardTheme.THEME_ID_LIGHT || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
                    panelBg = getResources().getColor(R.color.background_lxx_light);
                } else if (themeId == KeyboardTheme.THEME_ID_SYSTEM || themeId == KeyboardTheme.THEME_ID_SYSTEM_BORDER) {
                    panelBg = getResources().getColor(R.color.background_lxx_system);
                } else {
                    panelBg = getResources().getColor(R.color.background_lxx_dark);
                }
                mEmojiPanelView.setBackgroundColor(panelBg);
            }
            mEmojiPanel.setCategory(mEmojiPanel.getCategoryIndex());
            showEmojiToolbar();
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to show emoji panel", t);
        }
    }

    public void hideEmojiPanel() {
        try {
            final View keyboardView = mKeyboardSwitcher == null ? null : mKeyboardSwitcher.getMainKeyboardView();
            if (keyboardView != null && (mSymbolsPanelView == null || mSymbolsPanelView.getVisibility() != View.VISIBLE)
                    && (mClipboardPanelView == null || mClipboardPanelView.getVisibility() != View.VISIBLE)) keyboardView.setVisibility(View.VISIBLE);
            if (mEmojiPanelView != null) mEmojiPanelView.setVisibility(View.GONE);
            hideEmojiToolbar();
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to hide emoji panel", t);
        }
    }

    public void showSymbolsPanel() {
        if (mInputView == null) return;
        try {
            hideEmojiPanel();
            hideClipboardPanel();
            if (mSymbolsPanel == null) {
                mSymbolsPanel = new SymbolsPanelHelper(this, new SymbolsPanelHelper.Listener() {
                    @Override public void onSymbol(final String symbol) {
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.commitText(symbol, 1);
                        if (mSymbolsPanel != null) mSymbolsPanel.recordSymbol(symbol);
                    }
                    @Override public void onDelete() {
                        mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800;
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic == null) return;
                        try {
                            final CharSequence selected = ic.getSelectedText(0);
                            if (selected != null && selected.length() > 0) { pushUndoText(selected.toString()); ic.commitText("", 1); return; }
                            final CharSequence before = ic.getTextBeforeCursor(64, 0);
                            if (before != null && before.length() > 0) {
                                final int len = Math.max(1, lastGraphemeLength(before));
                                pushUndoText(before.subSequence(before.length() - len, before.length()).toString());
                                ic.deleteSurroundingText(len, 0);
                            } else {
                                LatinIME.this.onPressKey(Constants.CODE_DELETE, 0, true);
                                LatinIME.this.onCodeInput(Constants.CODE_DELETE, Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false);
                                LatinIME.this.onReleaseKey(Constants.CODE_DELETE, false);
                            }
                        } catch (final Throwable t) { ic.deleteSurroundingText(1, 0); }
                    }
                    @Override public void onDeleteDown() { mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800; LatinIME.this.onPressKey(Constants.CODE_DELETE, 0, true); }
                    @Override public void onDeleteUp() { LatinIME.this.onReleaseKey(Constants.CODE_DELETE, false); }
                    @Override public void onDeleteSwipe(final int steps) { mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800; LatinIME.this.onMoveDeletePointer(steps); }
                    @Override public void onDeleteSwipeRelease() { mEmojiSuppressHideUntil = android.os.SystemClock.uptimeMillis() + 800; LatinIME.this.onUpWithDeletePointerActive(); }
                    @Override public void onBack() { hideSymbolsPanel(); }
                });
            }
            final View keyboardView = mKeyboardSwitcher.getMainKeyboardView();
            final android.view.ViewGroup container = keyboardView != null ? (android.view.ViewGroup) keyboardView.getParent() : null;
            if (container == null) return;
            if (mSymbolsPanelView == null) {
                mSymbolsPanelView = mSymbolsPanel.getView();
                mSymbolsPanelView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, keyboardView.getHeight() > 0 ? keyboardView.getHeight() : dp(260)));
                container.addView(mSymbolsPanelView);
            } else {
                final android.widget.LinearLayout.LayoutParams lp = (android.widget.LinearLayout.LayoutParams) mSymbolsPanelView.getLayoutParams();
                if (keyboardView.getHeight() > 0) { lp.height = keyboardView.getHeight(); mSymbolsPanelView.setLayoutParams(lp); }
            }
            if (keyboardView != null) keyboardView.setVisibility(View.GONE);
            mSymbolsPanelView.setVisibility(View.VISIBLE);
            final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
            final int panelBg;
            final int fg;
            if (themeId == KeyboardTheme.THEME_ID_LIGHT || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
                panelBg = getResources().getColor(R.color.background_lxx_light);
                fg = getResources().getColor(R.color.key_text_color_lxx_light);
            } else if (themeId == KeyboardTheme.THEME_ID_SYSTEM || themeId == KeyboardTheme.THEME_ID_SYSTEM_BORDER) {
                panelBg = getResources().getColor(R.color.background_lxx_system);
                fg = getResources().getColor(R.color.key_text_color_lxx_system);
            } else {
                panelBg = getResources().getColor(R.color.background_lxx_dark);
                fg = getResources().getColor(R.color.key_text_color_lxx_dark);
            }
            mSymbolsPanelView.setBackgroundColor(panelBg);
            mSymbolsPanel.setColors(panelBg, fg);
            mSymbolsPanel.setCategory(mSymbolsPanel.getCategoryCount() > 0 ? mSymbolsPanel.getCurrentCategoryIndex() : 1);
            showSymbolsToolbar();
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to show symbols panel", t);
        }
    }

    public void hideSymbolsPanel() {
        try {
            if (mSymbolsPanelView != null) mSymbolsPanelView.setVisibility(View.GONE);
            final View keyboardView = mKeyboardSwitcher == null ? null : mKeyboardSwitcher.getMainKeyboardView();
            if (keyboardView != null && (mEmojiPanelView == null || mEmojiPanelView.getVisibility() != View.VISIBLE)
                    && (mClipboardPanelView == null || mClipboardPanelView.getVisibility() != View.VISIBLE)) {
                keyboardView.setVisibility(View.VISIBLE);
            }
            hideEmojiToolbar();
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to hide symbols panel", t);
        }
    }

    private void confirmClearPinnedClipboard() {
        final boolean pinnedPage = (mClipboardDialog != null && mClipboardDialog.isShowing() && mClipboardDialogTab == 1)
                || (mClipboardPanel != null && mClipboardPanel.isPinnedPage());
        final String msg = pinnedPage ? "مسح كل العناصر المحفوظة؟" : "مسح كل العناصر المنسوخة؟";
        final AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.clipboard_history_clear)
                .setMessage(msg)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    if (pinnedPage) ClipboardHistory.clearPinned(LatinIME.this);
                    else ClipboardHistory.clear(LatinIME.this);
                    if (mClipboardPanel != null) mClipboardPanel.refresh();
                    if (mClipboardDialog != null && mClipboardDialog.isShowing()) {
                        try { mClipboardDialog.dismiss(); } catch (Throwable ignored) {}
                    }
                })
                .setNegativeButton(android.R.string.cancel, null);
        showImeDialog(builder);
    }

    static void writeCrashLog(final Context ctx, final String msg) {
        try {
            if (android.os.Build.VERSION.SDK_INT < 29) return;
            final android.content.ContentResolver cr = ctx.getContentResolver();
            final android.net.Uri col = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            android.net.Uri uri = null;
            try (android.database.Cursor c = cr.query(col,
                    new String[]{android.provider.MediaStore.MediaColumns._ID},
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + android.provider.MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[]{"keyboard_crash.txt", android.os.Environment.DIRECTORY_DOWNLOADS + "/keyboard/"}, null)) {
                if (c != null && c.moveToFirst()) {
                    uri = android.content.ContentUris.withAppendedId(col, c.getLong(0));
                }
            } catch (Throwable ignored) {}
            if (uri == null) {
                final android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "keyboard_crash.txt");
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/keyboard");
                uri = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            }
            if (uri != null) {
                final java.io.OutputStream os = cr.openOutputStream(uri, "wt");
                if (os != null) {
                    os.write(msg.getBytes("UTF-8"));
                    os.close();
                }
            }
        } catch (Throwable ignored) {}
    }

    private void toggleClipboardPanel() {
        try {
            if (mClipboardDialog != null && mClipboardDialog.isShowing()) {
                mClipboardDialog.dismiss();
                mClipboardDialog = null;
                return;
            }
            showClipboardDialog();
        } catch (final Throwable t) {
            writeCrashLog(this, "TOGGLE EX:\n" + android.util.Log.getStackTraceString(t));
        }
    }

    private void showClipboardDialog() {
        // Always open on the copied items tab, never remember the last used tab.
        mClipboardDialogTab = 0;
        final android.view.ContextThemeWrapper themed = new android.view.ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        final int fg = themeTextColor(themed);
        final float density = getResources().getDisplayMetrics().density;
        final android.widget.LinearLayout root = new android.widget.LinearLayout(themed);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(dp(10), dp(8), dp(10), dp(2));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        // Segmented pill tabs.
        final android.widget.LinearLayout tabs = new android.widget.LinearLayout(themed);
        tabs.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        tabs.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        final android.widget.TextView copiesTab = new android.widget.TextView(themed);
        copiesTab.setText("المنسوخات");
        copiesTab.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        copiesTab.setGravity(android.view.Gravity.CENTER);
        copiesTab.setPadding(dp(4), dp(10), dp(4), dp(10));
        copiesTab.setClickable(true);
        final android.widget.TextView savedTab = new android.widget.TextView(themed);
        savedTab.setText("المحفوظات");
        savedTab.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
        savedTab.setGravity(android.view.Gravity.CENTER);
        savedTab.setPadding(dp(4), dp(10), dp(4), dp(10));
        savedTab.setClickable(true);
        final android.widget.LinearLayout.LayoutParams tabLp1 = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        final android.widget.LinearLayout.LayoutParams tabLp2 = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tabLp2.setMarginStart(dp(8));
        tabs.addView(copiesTab, tabLp1);
        tabs.addView(savedTab, tabLp2);
        root.addView(tabs, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));

        final android.widget.LinearLayout list = new android.widget.LinearLayout(themed);
        list.setOrientation(android.widget.LinearLayout.VERTICAL);
        list.setPadding(0, dp(4), 0, 0);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        final android.widget.ScrollView sv = new android.widget.ScrollView(themed);
        sv.setFillViewport(false);
        sv.addView(list, new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                styleClipboardTab(copiesTab, mClipboardDialogTab == 0, fg, density);
                styleClipboardTab(savedTab, mClipboardDialogTab == 1, fg, density);
                fillClipboardDialogList(themed, list, mClipboardDialogTab, fg, this);
            }
        };
        copiesTab.setOnClickListener(v -> { mClipboardDialogTab = 0; refresh.run(); });
        savedTab.setOnClickListener(v -> { mClipboardDialogTab = 1; refresh.run(); });

        final AlertDialog.Builder builder = new AlertDialog.Builder(themed);
        builder.setView(root);
        builder.setNegativeButton("إغلاق", null);
        builder.setNeutralButton("مسح الكل", (d, w) -> {
            if (mClipboardDialogTab == 1) {
                ClipboardHistory.clearPinned(getApplicationContext());
                Toast.makeText(this, "تم مسح المحفوظات", Toast.LENGTH_SHORT).show();
            } else {
                ClipboardHistory.clear(getApplicationContext());
                Toast.makeText(this, "تم مسح المنسوخات", Toast.LENGTH_SHORT).show();
            }
        });
        // Build the list content before showing so there is no empty frame or delayed text.
        refresh.run();
        mClipboardDialog = showImeDialog(builder);
        mClipboardDialog.setOnDismissListener(d -> { if (mClipboardDialog == d) mClipboardDialog = null; });
    }

    private void styleClipboardTab(final android.widget.TextView tab, final boolean selected, final int fg, final float density) {
        tab.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        tab.setTextColor(selected ? fg : ((fg & 0x00FFFFFF) | 0x88000000));
        tab.setBackground(selected ? roundedBg(0x334CAF50, 10, density) : roundedBg(0x14888888, 10, density));
    }

    private void fillClipboardDialogList(final android.content.Context themed, final android.widget.LinearLayout list,
            final int tab, final int fg, final Runnable refresh) {
        list.removeAllViews();
        final java.util.Set<String> pinnedSet = new java.util.HashSet<>(ClipboardHistory.loadPinned(this));
        final java.util.List<String> loaded = (tab == 1) ? new java.util.ArrayList<>(pinnedSet) : ClipboardHistory.load(this);
        final java.util.List<String> items = new java.util.ArrayList<>(new java.util.LinkedHashSet<>(loaded));
        if (items.isEmpty()) {
            final android.widget.TextView empty = new android.widget.TextView(themed);
            empty.setText(tab == 1 ? "لا توجد عناصر محفوظة" : "لا توجد عناصر منسوخة");
            empty.setTextColor(fg);
            empty.setAlpha(0.6f);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(dp(12), dp(32), dp(12), dp(32));
            list.addView(empty, new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        final float density = getResources().getDisplayMetrics().density;
        final int shortBg = 0x334CAF50; // soft green for short texts
        final int moreBg = 0x33F44336;  // soft red for long texts showing "عرض المزيد"
        final String moreLabel = "عرض المزيد";
        final String suffix = "… " + moreLabel;
        // Conservative width (slightly narrower than actual) so the precomputed 12-line preview
        // never overflows when rendered; everything is ready before the dialog is shown.
        final int screenW = getResources().getDisplayMetrics().widthPixels;
        final int avail = Math.max(dp(140), Math.min(screenW - dp(96), dp(560)));
        for (int idx = 0; idx < items.size(); idx++) {
            final String text = items.get(idx);
            final android.widget.TextView tv = new android.widget.TextView(themed);
            tv.setTextColor(fg);
            tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14);
            tv.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
            tv.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            tv.setPadding(dp(12), dp(11), dp(12), dp(11));
            tv.setMaxLines(12);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tv.setClickable(true);

            final boolean[] expanded = {false};
            final int[] moreRange = {Integer.MAX_VALUE, -1};
            final Runnable expand = () -> {
                expanded[0] = true;
                tv.setText(text, android.widget.TextView.BufferType.SPANNABLE);
                tv.setMaxLines(1000);
                tv.setEllipsize(null);
            };
            final boolean[] longPressed = {false};
            final android.view.GestureDetector tapDetector = new android.view.GestureDetector(themed,
                    new android.view.GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDown(android.view.MotionEvent e) { longPressed[0] = false; return true; }
                @Override public void onLongPress(android.view.MotionEvent e) {
                    longPressed[0] = true;
                    showClipboardItemMenu(themed, text, tab, refresh);
                }
                @Override public boolean onSingleTapUp(android.view.MotionEvent e) {
                    if (longPressed[0]) return true;
                    try {
                        if (!expanded[0] && moreRange[0] <= moreRange[1]) {
                            final android.text.Layout layout = tv.getLayout();
                            if (layout != null) {
                                final float x = e.getX() - tv.getTotalPaddingLeft() + tv.getScrollX();
                                final float y = e.getY() - tv.getTotalPaddingTop() + tv.getScrollY();
                                if (y >= 0 && y <= layout.getHeight()) {
                                    final int line = layout.getLineForVertical((int) y);
                                    final int off = layout.getOffsetForHorizontal(line, x);
                                    if (off >= moreRange[0] && off <= moreRange[1]) {
                                        expand.run();
                                        return true;
                                    }
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                    tv.performClick();
                    return true;
                }
            });
            tv.setOnTouchListener((v, event) -> tapDetector.onTouchEvent(event));
            tv.setOnClickListener(v -> {
                onTextInput(text);
                if (mClipboardDialog != null) mClipboardDialog.dismiss();
            });

            // Precompute the preview synchronously (no waiting for layout/frames).
            final String preview = text.length() > 2000 ? text.substring(0, 2000) : text;
            final android.text.TextPaint paint = tv.getPaint();
            final android.text.StaticLayout base = new android.text.StaticLayout(
                    preview, paint, avail, android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
            if (base.getLineCount() <= 12) {
                tv.setBackground(roundedBg(shortBg, 10, density));
                tv.setText(text.length() > 3000 ? text.substring(0, 3000) : text);
            } else {
                tv.setBackground(roundedBg(moreBg, 10, density));
                final int lineStart = base.getLineStart(11);
                final int lineEnd = Math.min(preview.length(), base.getLineEnd(11));
                final String line12 = preview.substring(lineStart, lineEnd);
                final float remain = Math.max(0f, avail - paint.measureText(suffix));
                int fit = paint.breakText(line12, true, remain, null);
                if (fit < 0) fit = 0;
                if (fit > line12.length()) fit = line12.length();
                String best = preview.substring(0, lineStart + fit) + suffix;
                // Safety: shrink a little if wrapping produced more than 12 lines.
                int guard = 0;
                while (fit > 0 && clipboardLineCount(best, paint, avail) > 12 && guard++ < 30) {
                    fit = Math.max(0, fit - 2);
                    best = preview.substring(0, lineStart + fit) + suffix;
                }
                final android.text.SpannableString ss = new android.text.SpannableString(best);
                final int start = best.length() - moreLabel.length();
                final int end = best.length();
                ss.setSpan(new android.text.style.ForegroundColorSpan(0xFF4CAF50), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                moreRange[0] = start;
                moreRange[1] = end;
                tv.setText(ss, android.widget.TextView.BufferType.SPANNABLE);
                // Safety net for unusual widths (e.g. tablets/multi-window): verify once after layout.
                final int fallbackWidth = avail;
                tv.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override public void onGlobalLayout() {
                        try {
                            if (expanded[0]) { tv.getViewTreeObserver().removeOnGlobalLayoutListener(this); return; }
                            final int actualAvail = tv.getWidth() - tv.getPaddingLeft() - tv.getPaddingRight();
                            if (actualAvail <= 0) return;
                            tv.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            if (actualAvail >= fallbackWidth) return;
                            if (tv.getLineCount() > 12) {
                                final CharSequence collapsed = buildClipboardCollapsedText(tv, text, actualAvail, moreRange);
                                if (collapsed != null) tv.setText(collapsed, android.widget.TextView.BufferType.SPANNABLE);
                            }
                        } catch (Throwable ignored) {}
                    }
                });
            }

            final android.widget.LinearLayout.LayoutParams ilp = new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            ilp.setMargins(0, 0, 0, dp(8));
            list.addView(tv, ilp);
        }
    }

    private static int clipboardLineCount(final String text, final android.text.TextPaint paint, final int width) {
        if (width <= 0) return 1;
        final android.text.StaticLayout layout = new android.text.StaticLayout(
                text, paint, width, android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
        return layout.getLineCount();
    }

    private static CharSequence buildClipboardCollapsedText(final android.widget.TextView tv, final String full,
            final int width, final int[] moreRange) {
        final android.text.TextPaint paint = tv.getPaint();
        final String moreLabel = "عرض المزيد";
        final String suffix = "… " + moreLabel;
        final String preview = full.length() > 2000 ? full.substring(0, 2000) : full;
        final android.text.StaticLayout base = new android.text.StaticLayout(
                preview, paint, width, android.text.Layout.Alignment.ALIGN_NORMAL, 1.0f, 0.0f, false);
        if (base.getLineCount() <= 12) {
            moreRange[0] = Integer.MAX_VALUE;
            moreRange[1] = -1;
            return preview;
        }
        final int lineStart = base.getLineStart(11);
        final int lineEnd = Math.min(preview.length(), base.getLineEnd(11));
        final String line12 = preview.substring(lineStart, lineEnd);
        final float remain = Math.max(0f, width - paint.measureText(suffix));
        int fit = paint.breakText(line12, true, remain, null);
        if (fit < 0) fit = 0;
        if (fit > line12.length()) fit = line12.length();
        String best = preview.substring(0, lineStart + fit) + suffix;
        int guard = 0;
        while (fit > 0 && clipboardLineCount(best, paint, width) > 12 && guard++ < 30) {
            fit = Math.max(0, fit - 2);
            best = preview.substring(0, lineStart + fit) + suffix;
        }
        final android.text.SpannableString ss = new android.text.SpannableString(best);
        final int start = best.length() - moreLabel.length();
        final int end = best.length();
        ss.setSpan(new android.text.style.ForegroundColorSpan(0xFF4CAF50), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD), start, end, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        moreRange[0] = start;
        moreRange[1] = end;
        return ss;
    }

    private void showClipboardItemMenu(final android.content.Context themed, final String text, final int tab, final Runnable refresh) {
        final boolean pinned = ClipboardHistory.isPinned(this, text);
        final String[] options = new String[] {
                pinned ? "إلغاء التثبيت" : "تثبيت",
                "نسخ",
                "حذف"
        };
        final AlertDialog.Builder builder = new AlertDialog.Builder(themed);
        builder.setItems(options, (d, which) -> {
            if (which == 0) {
                ClipboardHistory.togglePin(this, text);
                Toast.makeText(this, ClipboardHistory.isPinned(this, text) ? "تم الحفظ" : "تمت الإزالة من المحفوظات", Toast.LENGTH_SHORT).show();
            } else if (which == 1) {
                try {
                    final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
                    Toast.makeText(this, "تم النسخ", Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {}
            } else {
                if (tab == 1) ClipboardHistory.removePinned(this, text);
                else ClipboardHistory.removeHistory(this, text);
                Toast.makeText(this, "تم الحذف", Toast.LENGTH_SHORT).show();
            }
            refresh.run();
        });
        showImeDialog(builder);
    }

    private String clipboardPreview(final String text) {
        if (text == null) return "";
        String t = text.replace('\n', ' ').trim();
        if (t.length() > 100) t = t.substring(0, 100) + "…";
        return t;
    }

    public void showClipboardPanel() {
        if (mInputView == null) return;
        try {
            hideEmojiPanel();
            hideSymbolsPanel();
            if (mClipboardPanel == null) {
                mClipboardPanel = new ClipboardPanelHelper(this, new ClipboardPanelHelper.Listener() {
                    @Override public void onPaste(final String text) {
                        final InputConnection ic = getCurrentInputConnection();
                        if (ic != null) ic.commitText(text, 1);
                    }
                    @Override public void onClose() { hideClipboardPanel(); }
                });
            }
            final View keyboardView = mKeyboardSwitcher.getMainKeyboardView();
            final android.view.ViewGroup container = keyboardView != null ? (android.view.ViewGroup) keyboardView.getParent() : null;
            if (container == null) return;
            final int panelHeight = keyboardView.getHeight() > 0 ? keyboardView.getHeight() : dp(260);
            if (mClipboardPanelView == null) {
                mClipboardPanelView = mClipboardPanel.getView();
                mClipboardPanelView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, panelHeight));
                container.addView(mClipboardPanelView);
            } else {
                if (mClipboardPanelView.getParent() != container) {
                    if (mClipboardPanelView.getParent() instanceof android.view.ViewGroup) {
                        ((android.view.ViewGroup) mClipboardPanelView.getParent()).removeView(mClipboardPanelView);
                    }
                    container.addView(mClipboardPanelView);
                }
                mClipboardPanelView.setLayoutParams(new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, panelHeight));
            }
            if (keyboardView != null) keyboardView.setVisibility(View.GONE);
            mClipboardPanelView.setVisibility(View.VISIBLE);
            mClipboardPanelView.requestLayout();
            container.requestLayout();
            mInputView.requestLayout();
            container.post(() -> {
                if (mClipboardPanelView != null && mClipboardPanelView.getVisibility() == View.VISIBLE) {
                    mClipboardPanelView.requestLayout();
                    container.requestLayout();
                    mInputView.requestLayout();
                }
            });
            final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
            final int panelBg; final int fg;
            if (themeId == KeyboardTheme.THEME_ID_LIGHT || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
                panelBg = getResources().getColor(R.color.background_lxx_light); fg = getResources().getColor(R.color.key_text_color_lxx_light);
            } else if (themeId == KeyboardTheme.THEME_ID_SYSTEM || themeId == KeyboardTheme.THEME_ID_SYSTEM_BORDER) {
                panelBg = getResources().getColor(R.color.background_lxx_system); fg = getResources().getColor(R.color.key_text_color_lxx_system);
            } else {
                panelBg = getResources().getColor(R.color.background_lxx_dark); fg = getResources().getColor(R.color.key_text_color_lxx_dark);
            }
            mClipboardPanelView.setBackgroundColor(panelBg);
            mClipboardPanel.setColors(panelBg, fg);
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to show clipboard panel", t);
            writeCrashLog(this, "SHOW EX:\n" + android.util.Log.getStackTraceString(t));
        }
    }

    public void hideClipboardPanel() {
        try {
            if (mClipboardDialog != null && mClipboardDialog.isShowing()) {
                try { mClipboardDialog.dismiss(); } catch (Throwable ignored) {}
            }
            mClipboardDialog = null;
            if (mClipboardPanelView != null) mClipboardPanelView.setVisibility(View.GONE);
            final View keyboardView = mKeyboardSwitcher == null ? null : mKeyboardSwitcher.getMainKeyboardView();
            if (keyboardView != null
                    && (mEmojiPanelView == null || mEmojiPanelView.getVisibility() != View.VISIBLE)
                    && (mSymbolsPanelView == null || mSymbolsPanelView.getVisibility() != View.VISIBLE)) {
                keyboardView.setVisibility(View.VISIBLE);
            }
        } catch (final Throwable t) {
            Log.w(TAG, "Unable to hide clipboard panel", t);
            writeCrashLog(this, "HIDE EX:\n" + android.util.Log.getStackTraceString(t));
        }
    }

    private int getToolbarForegroundColor() {
        final int themeId = KeyboardTheme.getKeyboardTheme(this).mThemeId;
        final int foregroundRes;
        if (themeId == KeyboardTheme.THEME_ID_DARK || themeId == KeyboardTheme.THEME_ID_DARK_BORDER) {
            foregroundRes = R.color.key_text_color_lxx_dark;
        } else if (themeId == KeyboardTheme.THEME_ID_LIGHT
                || themeId == KeyboardTheme.THEME_ID_LIGHT_BORDER) {
            foregroundRes = R.color.key_text_color_lxx_light;
        } else {
            foregroundRes = R.color.key_text_color_lxx_system;
        }
        return getResources().getColor(foregroundRes);
    }

    private void showEmojiToolbar() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup) || mEmojiPanel == null) return;
        final android.view.ViewGroup tb = (android.view.ViewGroup) mToolbar;
        final int fg = getToolbarForegroundColor();
        // hide normal children
        for (int i = 0; i < tb.getChildCount(); i++) {
            final View c = tb.getChildAt(i);
            if (c != null) c.setVisibility(View.GONE);
        }
        // remove old emoji tab views
        for (int i = tb.getChildCount() - 1; i >= 0; i--) {
            final View c = tb.getChildAt(i);
            if (c != null && "emoji_tab".equals(c.getTag())) tb.removeViewAt(i);
        }
        for (int i = 0; i < mEmojiPanel.getCategoryCount(); i++) {
            final int idx = i;
            final android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setTag("emoji_tab");
            iv.setImageResource(mEmojiPanel.getCategoryIconRes(i));
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            iv.setPadding(dp(8), dp(8), dp(8), dp(8));
            iv.setColorFilter(fg);
            iv.setAlpha(idx == mEmojiPanel.getCategoryIndex() ? 1.0f : 0.45f);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) {
                    mEmojiPanel.setCategory(idx);
                    refreshEmojiToolbarIcons();
                }
            });
            final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            tb.addView(iv, lp);
        }
    }

    private void refreshEmojiToolbarIcons() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup) || mEmojiPanel == null) return;
        final android.view.ViewGroup tb = (android.view.ViewGroup) mToolbar;
        int tabIndex = 0;
        for (int i = 0; i < tb.getChildCount(); i++) {
            final View c = tb.getChildAt(i);
            if (c != null && "emoji_tab".equals(c.getTag())) {
                c.setAlpha(tabIndex == mEmojiPanel.getCategoryIndex() ? 1.0f : 0.45f);
                tabIndex++;
            }
        }
    }

    private void showSymbolsToolbar() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup) || mSymbolsPanel == null) return;
        final android.view.ViewGroup tb = (android.view.ViewGroup) mToolbar;
        final int fg = getToolbarForegroundColor();
        for (int i = 0; i < tb.getChildCount(); i++) {
            final View c = tb.getChildAt(i);
            if (c != null) c.setVisibility(View.GONE);
        }
        for (int i = tb.getChildCount() - 1; i >= 0; i--) {
            final View c = tb.getChildAt(i);
            if (c != null && ("emoji_tab".equals(c.getTag()) || "symbols_tab".equals(c.getTag()))) tb.removeViewAt(i);
        }
        for (int i = 0; i < mSymbolsPanel.getCategoryCount(); i++) {
            final int idx = i;
            final android.widget.ImageView iv = new android.widget.ImageView(this);
            iv.setTag("symbols_tab");
            iv.setImageResource(mSymbolsPanel.getCategoryIconRes(i));
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
            iv.setPadding(dp(8), dp(8), dp(8), dp(8));
            iv.setColorFilter(fg);
            iv.setAlpha(idx == mSymbolsPanel.getCurrentCategoryIndex() ? 1.0f : 0.45f);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) {
                    mSymbolsPanel.setCategory(idx);
                    refreshSymbolsToolbarIcons();
                }
            });
            final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0, android.view.ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            tb.addView(iv, lp);
        }
    }

    private void refreshSymbolsToolbarIcons() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup) || mSymbolsPanel == null) return;
        final android.view.ViewGroup tb = (android.view.ViewGroup) mToolbar;
        int tabIndex = 0;
        for (int i = 0; i < tb.getChildCount(); i++) {
            final View c = tb.getChildAt(i);
            if (c != null && "symbols_tab".equals(c.getTag())) {
                c.setAlpha(tabIndex == mSymbolsPanel.getCurrentCategoryIndex() ? 1.0f : 0.45f);
                tabIndex++;
            }
        }
    }

    private void hideEmojiToolbar() {
        if (mToolbar == null || !(mToolbar instanceof android.view.ViewGroup)) return;
        final android.view.ViewGroup tb = (android.view.ViewGroup) mToolbar;
        for (int i = tb.getChildCount() - 1; i >= 0; i--) {
            final View c = tb.getChildAt(i);
            if (c != null && ("emoji_tab".equals(c.getTag()) || "symbols_tab".equals(c.getTag()))) tb.removeViewAt(i);
        }
        // restore normal toolbar
        for (int i = 0; i < tb.getChildCount(); i++) {
            final View c = tb.getChildAt(i);
            if (c != null) c.setVisibility(View.VISIBLE);
        }
        try {
            final boolean emojiVisible = mEmojiPanelView != null && mEmojiPanelView.getVisibility() == View.VISIBLE;
            final boolean symbolsVisible = mSymbolsPanelView != null && mSymbolsPanelView.getVisibility() == View.VISIBLE;
            if (!emojiVisible && !symbolsVisible) {
                applyToolbarConfig();
                updateToolbarState();
            }
        } catch (final Throwable ignored) {}
    }

    private static int countGraphemes(final CharSequence text) {
        if (text == null || text.length() == 0) return 0;
        int count = 0;
        int remaining = text.length();
        String s = text.toString();
        while (remaining > 0) {
            final int len = lastGraphemeLength(s.substring(0, remaining));
            remaining -= len;
            count++;
            if (count > 500) break;
        }
        return count;
    }

    private static int charsForLastGraphemes(final CharSequence text, final int graphemeCount) {
        if (text == null || text.length() == 0 || graphemeCount <= 0) return 0;
        final String s = text.toString();
        int remaining = s.length();
        int taken = 0;
        int chars = 0;
        while (remaining > 0 && taken < graphemeCount) {
            final int len = lastGraphemeLength(s.substring(0, remaining));
            remaining -= len;
            chars += len;
            taken++;
        }
        return chars;
    }

    private static boolean isModifierCp(final int cp) {
        return cp == 0xFE0F || cp == 0xFE0E
                || (cp >= 0x1F3FB && cp <= 0x1F3FF) // skin tones
                || (cp >= 0x0300 && cp <= 0x036F)   // combining marks
                || (cp >= 0x20D0 && cp <= 0x20FF);  // combining marks for symbols
    }

    private static int lastGraphemeLength(final CharSequence text) {
        if (text == null || text.length() == 0) return 0;
        final String s = text.toString();
        final int end = s.length();
        int idx = s.offsetByCodePoints(end, -1);
        int cp = s.codePointAt(idx);

        // If we landed on a modifier/variation selector, include its base too.
        if (isModifierCp(cp)) {
            while (idx > 0) {
                final int prev = s.offsetByCodePoints(idx, -1);
                final int prevCp = s.codePointAt(prev);
                idx = prev;
                cp = prevCp;
                if (!isModifierCp(cp)) break;
            }
        }

        // Keycap sequence: [0-9#*] [FE0F]? 20E3
        if (cp == 0x20E3 && idx > 0) {
            int prev = s.offsetByCodePoints(idx, -1);
            int prevCp = s.codePointAt(prev);
            if (prevCp == 0xFE0F && prev > 0) {
                prev = s.offsetByCodePoints(prev, -1);
                prevCp = s.codePointAt(prev);
            }
            if (prevCp == '#' || prevCp == '*' || (prevCp >= '0' && prevCp <= '9')) {
                idx = prev;
                cp = prevCp;
            }
        }

        // Consume ZWJ-joined sequences backward: base [mod]* (ZWJ base [mod]*)+
        while (idx > 0) {
            final int prev = s.offsetByCodePoints(idx, -1);
            final int prevCp = s.codePointAt(prev);
            if (prevCp == 0x200D) {
                // include ZWJ and the preceding cluster
                int p = prev;
                if (p > 0) {
                    p = s.offsetByCodePoints(p, -1);
                    // skip modifiers attached to that preceding base
                    while (p > 0) {
                        final int p2 = s.offsetByCodePoints(p, -1);
                        final int cp2 = s.codePointAt(p2);
                        if (isModifierCp(cp2)) {
                            p = p2;
                            continue;
                        }
                        break;
                    }
                }
                idx = p;
                cp = s.codePointAt(idx);
                continue;
            }
            break;
        }

        // Regional indicator flags (pairs)
        if (cp >= 0x1F1E6 && cp <= 0x1F1FF) {
            // count contiguous RI symbols before end
            int p = idx;
            int count = 0;
            while (p >= 0) {
                final int c = s.codePointAt(p);
                if (c < 0x1F1E6 || c > 0x1F1FF) break;
                count++;
                if (p == 0) { p = -1; break; }
                final int prev = s.offsetByCodePoints(p, -1);
                final int cprev = s.codePointAt(prev);
                if (cprev < 0x1F1E6 || cprev > 0x1F1FF) { p = prev; break; }
                // move past this pair's first
                count++;
                p = prev;
                if (p == 0) { p = -1; break; }
                p = s.offsetByCodePoints(p, -1);
                // continue to see if there are more pairs (but we only want last pair)
                // Actually stop: we want only the last pair.
                break;
            }
            // simpler: if previous is also RI and total pair count from start of this pair is odd/even
            if (idx > 0) {
                final int prev = s.offsetByCodePoints(idx, -1);
                final int prevCp = s.codePointAt(prev);
                if (prevCp >= 0x1F1E6 && prevCp <= 0x1F1FF) {
                    // check if prev is start of a pair (even number of RIs before idx)
                    int riBefore = 0;
                    int t = prev;
                    while (t > 0) {
                        final int tprev = s.offsetByCodePoints(t, -1);
                        final int tcp = s.codePointAt(tprev);
                        if (tcp >= 0x1F1E6 && tcp <= 0x1F1FF) { riBefore++; t = tprev; } else break;
                    }
                    if (riBefore % 2 == 0) {
                        idx = prev;
                    }
                }
            }
        }

        return Math.max(1, end - idx);
    }

    private int dp(final int value) {
        return Math.round(getResources().getDisplayMetrics().density * value);
    }

    public void launchSettings() {
        requestHideSelf(0);
        final MainKeyboardView mainKeyboardView = mKeyboardSwitcher.getMainKeyboardView();
        if (mainKeyboardView != null) {
            mainKeyboardView.closing();
        }
        final Intent intent = new Intent();
        intent.setClass(LatinIME.this, SettingsActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
    }

    private boolean isEmailField(final android.view.inputmethod.EditorInfo ei) {
        if (ei == null) return false;
        final int cls = ei.inputType & android.text.InputType.TYPE_MASK_CLASS;
        final int var = ei.inputType & android.text.InputType.TYPE_MASK_VARIATION;
        if (cls == android.text.InputType.TYPE_CLASS_TEXT) {
            if (var == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                    || var == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return true;
        }
        final String hint = (ei.hintText == null ? "" : ei.hintText.toString().toLowerCase(java.util.Locale.ROOT));
        final String label = (ei.label == null ? "" : ei.label.toString().toLowerCase(java.util.Locale.ROOT));
        if (hint.contains("email") || hint.contains("e-mail") || label.contains("email") || label.contains("e-mail") || hint.contains("بريد")) return true;
        // autofill hints checked via hint/label/inputType above
        return false;
    }

    private void setAutofillInlineStripVisible(final boolean visible) {
        if (mAutofillInlineStrip == null) return;
        final int v = visible ? View.VISIBLE : View.GONE;
        mAutofillInlineStrip.setVisibility(v);
        final android.view.ViewParent p = mAutofillInlineStrip.getParent();
        if (p instanceof View) ((View) p).setVisibility(v);
    }

    private void updateSmartFieldActions(final android.view.inputmethod.EditorInfo ei) {
        if (mAutofillInlineStrip == null) return;
        try {
            mAutofillInlineStrip.removeAllViews();
            setAutofillInlineStripVisible(false);
        } catch (Throwable t) {
            Log.w(TAG, "smart field actions failed", t);
        }
    }

    private View makeSmartCircleButton(final String type, final View.OnClickListener onClick) {
        final android.widget.ImageView iv = new android.widget.ImageView(this);
        iv.setImageResource(R.drawable.ic_autofill_generate);
        iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(dp(5), dp(5), dp(5), dp(5));
        iv.setClickable(true);
        iv.setOnClickListener(onClick);
        final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(dp(32), dp(32));
        lp.gravity = android.view.Gravity.CENTER_VERTICAL;
        iv.setLayoutParams(lp);
        return iv;
    }

    @SuppressWarnings("NewApi")
    @Override
    public android.view.inputmethod.InlineSuggestionsRequest onCreateInlineSuggestionsRequest(android.os.Bundle uiExtras) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return null;
        try {
            final android.util.Size min = new android.util.Size(dp(80), dp(32));
            final android.util.Size max = new android.util.Size(dp(220), dp(48));
            final android.os.Bundle styles = uiExtras != null ? uiExtras : new android.os.Bundle();
            final android.widget.inline.InlinePresentationSpec spec =
                    new android.widget.inline.InlinePresentationSpec.Builder(min, max).setStyle(styles).build();
            final java.util.ArrayList<android.widget.inline.InlinePresentationSpec> specs = new java.util.ArrayList<>();
            specs.add(spec);
            return new android.view.inputmethod.InlineSuggestionsRequest.Builder(specs)
                    .setMaxSuggestionCount(6)
                    .build();
        } catch (Throwable t) {
            Log.w(TAG, "Inline autofill request failed", t);
            return null;
        }
    }

    @SuppressWarnings("NewApi")
    @Override
    public boolean onInlineSuggestionsResponse(android.view.inputmethod.InlineSuggestionsResponse response) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return false;
        if (mAutofillInlineStrip == null) return false;
        try {
            mAutofillInlineStrip.removeAllViews();
            final java.util.List<android.view.inputmethod.InlineSuggestion> list = response == null ? null : response.getInlineSuggestions();
            if (list == null || list.isEmpty()) {
                setAutofillInlineStripVisible(false);
                return true;
            }
            setAutofillInlineStripVisible(true);
            final android.util.Size size = new android.util.Size(dp(160), dp(40));
            final java.util.concurrent.Executor executor = command -> mHandler.post(command);
            for (final android.view.inputmethod.InlineSuggestion suggestion : list) {
                if (suggestion == null) continue;
                final android.widget.FrameLayout host = new android.widget.FrameLayout(this);
                final android.widget.LinearLayout.LayoutParams lp =
                        new android.widget.LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                lp.setMarginEnd(dp(4));
                host.setLayoutParams(lp);
                try {
                    suggestion.inflate(this, size, executor, v -> {
                        host.removeAllViews();
                        host.addView(v);
                    });
                } catch (Throwable ignored) {}
                mAutofillInlineStrip.addView(host);
            }
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Inline autofill response failed", t);
            try { mAutofillInlineStrip.removeAllViews(); setAutofillInlineStripVisible(false); } catch (Throwable ignored) {}
            return false;
        }
    }

    @Override
    protected void dump(final FileDescriptor fd, final PrintWriter fout, final String[] args) {
        super.dump(fd, fout, args);

        final Printer p = new PrintWriterPrinter(fout);
        p.println("LatinIME state :");
        p.println("  VersionCode = " + ApplicationUtils.getVersionCode(this));
        p.println("  VersionName = " + ApplicationUtils.getVersionName(this));
        final Keyboard keyboard = mKeyboardSwitcher.getKeyboard();
        final int keyboardMode = keyboard != null ? keyboard.mId.mMode : -1;
        p.println("  Keyboard mode = " + keyboardMode);
    }

    public boolean shouldSwitchToOtherInputMethods(final IBinder token) {
        // TODO: Revisit here to reorganize the settings. Probably we can/should use different
        // strategy once the implementation of
        // {@link InputMethodManager#shouldOfferSwitchingToNextInputMethod} is defined well.
        if (!mSettings.getCurrent().mImeSwitchEnabled) {
            return false;
        }
        return mRichImm.shouldOfferSwitchingToOtherInputMethods(token);
    }

    public boolean shouldShowLanguageSwitchKey() {
        if (mSettings.getCurrent().isLanguageSwitchKeyDisabled()) {
            return false;
        }
        if (mRichImm.hasMultipleEnabledSubtypes()) {
            return true;
        }

        final IBinder token = getKeyboardToken();
        if (token == null) {
            return false;
        }
        return shouldSwitchToOtherInputMethods(token);
    }

    private void setNavigationBarColor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            final Window window = getWindow().getWindow();
            if (window == null) {
                return;
            }
            final SharedPreferences prefs = PreferenceManagerCompat.getDeviceSharedPreferences(this);
            final int keyboardColor = Settings.readKeyboardColor(prefs, this);
            window.setNavigationBarColor(keyboardColor);
            window.setNavigationBarContrastEnforced(false);
            final int flag = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (ResourceUtils.isBrightColor(keyboardColor)) {
                window.getInsetsController().setSystemBarsAppearance(flag, flag);
            } else {
                window.getInsetsController().setSystemBarsAppearance(0, flag);
            }
        }
    }
}
