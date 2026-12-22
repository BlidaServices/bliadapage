package com.blida.keyboard;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.inputmethodservice.InputMethodService;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Toast;

/** The input method service. All input actions live here; drawing is in KeyboardView. */
public class KeyboardImeService extends InputMethodService
        implements KeyboardView.Listener, ClipboardManager.OnPrimaryClipChangedListener {

    private KeyboardView keyboardView;
    private ClipStore clipStore;
    private ClipboardManager clipboardManager;
    private boolean clipListenerRegistered;

    @Override
    public void onCreate() {
        super.onCreate();
        clipStore = new ClipStore(this);
        clipboardManager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
    }

    @Override
    public View onCreateInputView() {
        keyboardView = new KeyboardView(this, this);
        return keyboardView;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (keyboardView == null) {
            return;
        }
        boolean autoShift = false;
        if (!Prefs.isArabic(this)) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null && info != null) {
                try {
                    autoShift = ic.getCursorCapsMode(info.inputType) != 0;
                } catch (Exception ignored) {
                }
            }
        }
        keyboardView.onStartInput(autoShift);
        registerClipListener();
        captureCurrentClip();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        unregisterClipListener();
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onFinishInput() {
        unregisterClipListener();
        super.onFinishInput();
    }

    @Override
    public void onDestroy() {
        unregisterClipListener();
        super.onDestroy();
    }

    private void registerClipListener() {
        if (clipboardManager != null && !clipListenerRegistered) {
            try {
                clipboardManager.addPrimaryClipChangedListener(this);
                clipListenerRegistered = true;
            } catch (Exception ignored) {
            }
        }
    }

    private void unregisterClipListener() {
        if (clipboardManager != null && clipListenerRegistered) {
            try {
                clipboardManager.removePrimaryClipChangedListener(this);
            } catch (Exception ignored) {
            }
            clipListenerRegistered = false;
        }
    }

    @Override
    public void onPrimaryClipChanged() {
        captureCurrentClip();
    }

    private void captureCurrentClip() {
        String text = readClipboard();
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        clipStore.add(text);
        refreshClipboardIfOpen();
    }

    private String readClipboard() {
        if (clipboardManager == null) {
            return null;
        }
        try {
            if (!clipboardManager.hasPrimaryClip()) {
                return null;
            }
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return null;
            }
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            return text == null ? null : text.toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    private void setClipboard(String text) {
        if (clipboardManager == null || text == null) {
            return;
        }
        try {
            clipboardManager.setPrimaryClip(ClipData.newPlainText("Blida Keyboard", text));
        } catch (Exception ignored) {
        }
    }

    private void refreshClipboardIfOpen() {
        if (keyboardView != null && keyboardView.isClipboardOpen()) {
            keyboardView.updateClipboard(clipStore.getAll());
        }
    }

    private void toast(String message) {
        Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
    }

    // ---------------------------------------------------------------------
    // KeyboardView.Listener
    // ---------------------------------------------------------------------

    @Override
    public void onText(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || text == null) {
            return;
        }
        ic.commitText(text, 1);
    }

    @Override
    public void onShift() {
        if (keyboardView != null) {
            keyboardView.cycleShift();
        }
    }

    @Override
    public void onBackspace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
        } else {
            ic.deleteSurroundingTextInCodePoints(1, 0);
        }
    }

    @Override
    public void onDeleteWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence selected = ic.getSelectedText(0);
        if (selected != null && selected.length() > 0) {
            ic.commitText("", 1);
            return;
        }
        CharSequence before = ic.getTextBeforeCursor(256, 0);
        if (before == null || before.length() == 0) {
            return;
        }
        String s = before.toString();
        int end = s.length();
        int i = end;
        while (i > 0 && Character.isWhitespace(s.charAt(i - 1))) {
            i--;
        }
        while (i > 0 && !Character.isWhitespace(s.charAt(i - 1))) {
            i--;
        }
        int count = s.codePointCount(i, end);
        if (count > 0) {
            ic.deleteSurroundingTextInCodePoints(count, 0);
        }
    }

    @Override
    public void onMoveCursor(boolean right) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        int keyCode = right ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT;
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
        ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
    }

    @Override
    public void onEnter() {
        EditorInfo info = getCurrentInputEditorInfo();
        boolean handled = false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        if (info != null) {
            int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnterAction = (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            if (!noEnterAction && action != EditorInfo.IME_ACTION_NONE
                    && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                handled = sendDefaultEditorAction(true);
            }
        }
        if (!handled) {
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
        }
    }

    @Override
    public void onToggleSymbols() {
        if (keyboardView != null) {
            keyboardView.toggleSymbols();
        }
    }

    @Override
    public void onToggleLanguage() {
        boolean useArabic = !Prefs.isArabic(this);
        Prefs.setArabic(this, useArabic);
        if (keyboardView != null) {
            keyboardView.setLanguage(useArabic);
        }
    }

    @Override
    public void onSpace() {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(" ", 1);
        }
    }

    @Override
    public void onToolbar(int action) {
        switch (action) {
            case KeyboardView.TB_COPY:
                copySelection(false);
                break;
            case KeyboardView.TB_PASTE:
                pasteFromClipboard();
                break;
            case KeyboardView.TB_CUT:
                copySelection(true);
                break;
            case KeyboardView.TB_CLIP:
                captureCurrentClip();
                if (keyboardView != null) {
                    keyboardView.openClipboard(clipStore.getAll());
                }
                break;
            case KeyboardView.TB_THEME:
                Prefs.setDark(this, !Prefs.isDark(this));
                if (keyboardView != null) {
                    keyboardView.reloadPrefs();
                }
                break;
            case KeyboardView.TB_SETTINGS:
                Intent intent = new Intent(this, MainActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                break;
            default:
                break;
        }
    }

    private void copySelection(boolean cut) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence selected = ic.getSelectedText(0);
        if (selected == null || selected.length() == 0) {
            toast("حدد نصًا أولًا");
            return;
        }
        String text = selected.toString();
        setClipboard(text);
        clipStore.add(text);
        if (cut) {
            ic.commitText("", 1);
        }
        refreshClipboardIfOpen();
        toast(cut ? "تم القص" : "تم النسخ");
    }

    private void pasteFromClipboard() {
        InputConnection ic = getCurrentInputConnection();
        String text = readClipboard();
        if (ic == null || text == null || text.isEmpty()) {
            toast("لا يوجد نص للصق");
            return;
        }
        ic.commitText(text, 1);
        clipStore.add(text);
        refreshClipboardIfOpen();
    }

    @Override
    public void onClipPaste(ClipStore.ClipItem item) {
        if (item == null) {
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(item.text, 1);
        }
        setClipboard(item.text);
        clipStore.add(item.text);
        if (keyboardView != null) {
            keyboardView.closeClipboard();
        }
    }

    @Override
    public void onClipPin(ClipStore.ClipItem item) {
        if (item == null) {
            return;
        }
        clipStore.togglePin(item.id);
        if (keyboardView != null) {
            keyboardView.updateClipboard(clipStore.getAll());
        }
    }

    @Override
    public void onClipDelete(ClipStore.ClipItem item) {
        if (item == null) {
            return;
        }
        clipStore.remove(item.id);
        if (keyboardView != null) {
            keyboardView.updateClipboard(clipStore.getAll());
        }
    }

    @Override
    public void onClipClose() {
        if (keyboardView != null) {
            keyboardView.closeClipboard();
        }
    }
}
