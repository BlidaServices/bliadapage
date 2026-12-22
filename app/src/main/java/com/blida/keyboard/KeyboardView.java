package com.blida.keyboard;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.SparseArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import java.util.ArrayList;
import java.util.List;

/**
 * One custom View draws the whole keyboard: toolbar, keys, long-press popups and
 * the clipboard history panel. Keeping it in a single View keeps the APK tiny.
 */
final class KeyboardView extends View {

    interface Listener {
        void onText(String text);

        void onShift();

        void onBackspace();

        void onDeleteWord();

        void onMoveCursor(boolean right);

        void onEnter();

        void onToggleSymbols();

        void onToggleLanguage();

        void onSpace();

        void onToolbar(int action);

        void onClipPaste(ClipStore.ClipItem item);

        void onClipPin(ClipStore.ClipItem item);

        void onClipDelete(ClipStore.ClipItem item);

        void onClipClose();
    }

    static final int TB_COPY = 0;
    static final int TB_PASTE = 1;
    static final int TB_CUT = 2;
    static final int TB_CLIP = 3;
    static final int TB_THEME = 4;
    static final int TB_SETTINGS = 5;
    private static final int TB_COUNT = 6;

    // User-requested timing/behaviour constants.
    private static final long LONG_PRESS_MS = 200L;   // instead of 300 ms
    private static final long DELETE_REPEAT_MS = 65L;
    private static final float HEIGHT_SCALE = 0.95f;  // 95% of the base keyboard height

    private static final int TOUCH_NONE = 0;
    private static final int TOUCH_KEY = 1;
    private static final int TOUCH_TOOLBAR = 2;
    private static final int TOUCH_PANEL = 3;

    private final Listener listener;
    private final float density;
    private final float scaledDensity;
    private final Typeface regularTypeface = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface boldTypeface = Typeface.create("sans-serif", Typeface.BOLD);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SparseArray<Drawable> iconCache = new SparseArray<>();

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint smallPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint popupTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint toolbarBgPaint = new Paint();
    private final Paint dividerPaint = new Paint();

    private boolean dark;
    private boolean arabic;
    private boolean symbols;
    private int shiftState; // 0 off, 1 once, 2 caps (English only)

    private List<Layouts.Row> rows = new ArrayList<>();
    private float toolbarHeight;
    private float rowHeight;
    private int bottomInset;

    private boolean clipboardOpen;
    private List<ClipStore.ClipItem> clipItems = new ArrayList<>();
    private float panelScroll;

    private int touchMode = TOUCH_NONE;
    private int activePointer = -1;
    private float downX;
    private float downY;
    private float lastX;
    private long downTime;
    private float slop;

    private Layouts.Key pressedKey;
    private boolean cancelled;
    private boolean longFired;
    private boolean altActive;
    private int altIndex;
    private boolean repeating;
    private boolean deleteSwipe;
    private boolean swiped;
    private float spaceAccum;
    private float deleteAccum;
    private float panelDownY;
    private float panelStartScroll;
    private boolean panelMoved;
    private int toolbarPressed = -1;

    // Palette fields (one fixed light palette and one fixed dark palette).
    private int colorKeyboardBg;
    private int colorToolbarBg;
    private int colorKeyBg;
    private int colorKeyPressed;
    private int colorSpecialBg;
    private int colorSpecialPressed;
    private int colorKeyBorder;
    private int colorText;
    private int colorSubText;
    private int colorAccent;
    private int colorOnAccent;
    private int colorPanelCard;
    private int colorPanelStroke;
    private int colorPopupBg;
    private int colorPopupStroke;
    private int colorToolbarIcon;
    private int colorToolbarPressed;
    private int colorToolbarActive;

    private final Runnable longPressRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchMode != TOUCH_KEY || pressedKey == null || cancelled) {
                return;
            }
            longFired = true;
            if (pressedKey.alts != null && pressedKey.alts.length > 0) {
                altActive = true;
                altIndex = 0;
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            } else if (pressedKey.code == Layouts.CODE_BACKSPACE) {
                repeating = true;
                listener.onBackspace();
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                handler.postDelayed(deleteRepeatRunnable, DELETE_REPEAT_MS);
            }
            invalidate();
        }
    };

    private final Runnable deleteRepeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (touchMode == TOUCH_KEY && pressedKey != null
                    && pressedKey.code == Layouts.CODE_BACKSPACE && repeating && !deleteSwipe) {
                listener.onBackspace();
                handler.postDelayed(this, DELETE_REPEAT_MS);
            }
        }
    };

    KeyboardView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        this.density = context.getResources().getDisplayMetrics().density;
        this.scaledDensity = context.getResources().getDisplayMetrics().scaledDensity;
        this.slop = 8f * density;
        setFocusable(true);
        setClickable(true);

        textPaint.setTypeface(regularTypeface);
        textPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTypeface(regularTypeface);
        smallPaint.setTextAlign(Paint.Align.CENTER);
        popupTextPaint.setTypeface(regularTypeface);
        popupTextPaint.setTextAlign(Paint.Align.CENTER);
        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeWidth(Math.max(1f, 0.9f * density));

        // On Android 15+ the IME window can extend behind the gesture/navigation bar.
        // Keep the bottom row above it while still painting the bar area with the board color.
        setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                bottom = bars.bottom;
            } else {
                bottom = insets.getSystemWindowInsetBottom();
            }
            if (bottom != bottomInset) {
                bottomInset = Math.max(0, bottom);
                requestLayout();
                invalidate();
            }
            return insets;
        });

        reloadPrefs();
        // Build rows immediately; onSizeChanged() positions them once the window is measured.
        rebuildLayout();
    }

    // ---------------------------------------------------------------------
    // State updates from the service / activity
    // ---------------------------------------------------------------------

    void reloadPrefs() {
        dark = Prefs.isDark(getContext());
        arabic = Prefs.isArabic(getContext());
        applyPalette();
        invalidate();
    }

    void onStartInput(boolean autoShift) {
        dark = Prefs.isDark(getContext());
        arabic = Prefs.isArabic(getContext());
        applyPalette();
        symbols = false;
        clipboardOpen = false;
        clipItems.clear();
        panelScroll = 0;
        shiftState = (autoShift && !arabic) ? 1 : 0;
        rebuildLayout();
    }

    void setLanguage(boolean useArabic) {
        arabic = useArabic;
        symbols = false;
        shiftState = 0;
        clipboardOpen = false;
        rebuildLayout();
    }

    void toggleSymbols() {
        symbols = !symbols;
        rebuildLayout();
    }

    void cycleShift() {
        if (arabic) {
            return;
        }
        shiftState = (shiftState + 1) % 3;
        rebuildLayout();
    }

    boolean isClipboardOpen() {
        return clipboardOpen;
    }

    void openClipboard(List<ClipStore.ClipItem> items) {
        clipItems = items == null ? new ArrayList<ClipStore.ClipItem>() : new ArrayList<>(items);
        clipboardOpen = true;
        panelScroll = 0;
        invalidate();
    }

    void updateClipboard(List<ClipStore.ClipItem> items) {
        clipItems = items == null ? new ArrayList<ClipStore.ClipItem>() : new ArrayList<>(items);
        panelScroll = clampPanelScroll(panelScroll);
        invalidate();
    }

    void closeClipboard() {
        clipboardOpen = false;
        clipItems.clear();
        panelScroll = 0;
        invalidate();
    }

    // ---------------------------------------------------------------------
    // Layout
    // ---------------------------------------------------------------------

    private void applyPalette() {
        if (dark) {
            colorKeyboardBg = 0xFF101114;
            colorToolbarBg = 0xFF1B1C1F;
            colorKeyBg = 0xFF292B2F;
            colorKeyPressed = 0xFF3E4A5E;
            colorSpecialBg = 0xFF1F2125;
            colorSpecialPressed = 0xFF343942;
            colorKeyBorder = 0xFF3D4046;
            colorText = 0xFFE8EAED;
            colorSubText = 0xFF9AA0A6;
            colorAccent = 0xFFA8C7FA;
            colorOnAccent = 0xFF0A2A5E;
            colorPanelCard = 0xFF222428;
            colorPanelStroke = 0xFF3B3E44;
            colorPopupBg = 0xFF303237;
            colorPopupStroke = 0xFF50545C;
            colorToolbarIcon = 0xFFC4C7C5;
            colorToolbarPressed = 0xFF2B3240;
            colorToolbarActive = 0xFF2E3A4D;
        } else {
            colorKeyboardBg = 0xFFEEF0F4;
            colorToolbarBg = 0xFFFBFBFD;
            colorKeyBg = 0xFFFFFFFF;
            colorKeyPressed = 0xFFD3E3FD;
            colorSpecialBg = 0xFFD9DCE1;
            colorSpecialPressed = 0xFFB8C4D9;
            colorKeyBorder = 0xFFD5D8DE;
            colorText = 0xFF1F1F1F;
            colorSubText = 0xFF5F6368;
            colorAccent = 0xFF0B57D0;
            colorOnAccent = 0xFFFFFFFF;
            colorPanelCard = 0xFFFFFFFF;
            colorPanelStroke = 0xFFDADCE0;
            colorPopupBg = 0xFFFFFFFF;
            colorPopupStroke = 0xFFD0D4DA;
            colorToolbarIcon = 0xFF444746;
            colorToolbarPressed = 0xFFDDE7F7;
            colorToolbarActive = 0xFFD3E3FD;
        }
    }

    private void rebuildLayout() {
        rows = Layouts.build(arabic ? "ar" : "en", symbols, shiftState);
        layoutKeys();
        invalidate();
    }

    private void layoutKeys() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0 || rows.isEmpty()) {
            return;
        }
        toolbarHeight = 42f * density;
        float bottomPad = bottomPad();
        float area = h - toolbarHeight - bottomPad;
        rowHeight = area / rows.size();

        float gapX = 2f * density;
        float gapY = 2.6f * density;
        float leftPad = 3f * density;
        float rightPad = 3f * density;
        float available = w - leftPad - rightPad;

        float top = toolbarHeight;
        for (Layouts.Row row : rows) {
            float totalWeight = 0f;
            for (Layouts.Key key : row.keys) {
                totalWeight += key.weight;
            }
            float x = leftPad;
            for (Layouts.Key key : row.keys) {
                float cellW = available * (key.weight / totalWeight);
                key.rect.set(x + gapX, top + gapY, x + cellW - gapX, top + rowHeight - gapY);
                x += cellW;
            }
            top += rowHeight;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int wMode = MeasureSpec.getMode(widthMeasureSpec);
        int wSize = MeasureSpec.getSize(widthMeasureSpec);
        int displayW = getResources().getDisplayMetrics().widthPixels;
        int displayH = getResources().getDisplayMetrics().heightPixels;
        int w = (wMode == MeasureSpec.UNSPECIFIED) ? displayW : wSize;

        boolean landscape = w > displayH;
        float baseRatio = landscape ? 0.55f : 0.38f;
        int desired = (int) (displayH * baseRatio * HEIGHT_SCALE) + bottomInset;

        int hMode = MeasureSpec.getMode(heightMeasureSpec);
        int h;
        if (hMode == MeasureSpec.EXACTLY) {
            h = MeasureSpec.getSize(heightMeasureSpec);
        } else if (hMode == MeasureSpec.AT_MOST) {
            h = Math.min(desired, MeasureSpec.getSize(heightMeasureSpec));
        } else {
            h = desired;
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutKeys();
    }

    // ---------------------------------------------------------------------
    // Touch handling
    // ---------------------------------------------------------------------

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                activePointer = event.getPointerId(0);
                touchMode = TOUCH_NONE;
                resetPressedState();
                float x = event.getX();
                float y = event.getY();
                downX = x;
                downY = y;
                lastX = x;
                downTime = event.getEventTime();
                if (y < toolbarHeight) {
                    touchMode = TOUCH_TOOLBAR;
                    toolbarPressed = toolbarIndexAt(x);
                    invalidate();
                } else if (clipboardOpen) {
                    touchMode = TOUCH_PANEL;
                    panelDownY = y;
                    panelStartScroll = panelScroll;
                    panelMoved = false;
                } else {
                    Layouts.Key key = findKeyAt(x, y);
                    if (key != null) {
                        startKey(key, x, y);
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (activePointer != event.getPointerId(0)) {
                    return true;
                }
                float mx = event.getX();
                float my = event.getY();
                if (touchMode == TOUCH_TOOLBAR) {
                    int idx = my < toolbarHeight + 20f * density ? toolbarIndexAt(mx) : -1;
                    if (idx != toolbarPressed) {
                        toolbarPressed = idx;
                        invalidate();
                    }
                } else if (touchMode == TOUCH_PANEL) {
                    if (!panelMoved && Math.abs(my - panelDownY) > slop) {
                        panelMoved = true;
                    }
                    if (panelMoved) {
                        panelScroll = clampPanelScroll(panelStartScroll - (my - panelDownY));
                        invalidate();
                    }
                } else if (touchMode == TOUCH_KEY && pressedKey != null) {
                    handleKeyMove(mx, my);
                }
                return true;

            case MotionEvent.ACTION_UP:
                if (activePointer != event.getPointerId(0)) {
                    return true;
                }
                float ux = event.getX();
                float uy = event.getY();
                if (touchMode == TOUCH_TOOLBAR) {
                    int idx = toolbarIndexAt(ux);
                    if (uy < toolbarHeight + 20f * density && idx >= 0 && idx == toolbarPressed) {
                        handleToolbar(idx);
                    }
                    toolbarPressed = -1;
                    touchMode = TOUCH_NONE;
                    invalidate();
                } else if (touchMode == TOUCH_PANEL) {
                    if (!panelMoved) {
                        handlePanelTap(downX, downY);
                    }
                    touchMode = TOUCH_NONE;
                    invalidate();
                } else if (touchMode == TOUCH_KEY) {
                    finishKey();
                } else {
                    resetPressedState();
                    touchMode = TOUCH_NONE;
                }
                activePointer = -1;
                return true;

            case MotionEvent.ACTION_CANCEL:
                cancelCallbacks();
                resetPressedState();
                touchMode = TOUCH_NONE;
                activePointer = -1;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void resetPressedState() {
        pressedKey = null;
        cancelled = false;
        longFired = false;
        altActive = false;
        altIndex = 0;
        repeating = false;
        deleteSwipe = false;
        swiped = false;
        spaceAccum = 0f;
        deleteAccum = 0f;
        toolbarPressed = -1;
    }

    private void startKey(Layouts.Key key, float x, float y) {
        cancelCallbacks();
        resetPressedState();
        touchMode = TOUCH_KEY;
        pressedKey = key;
        downX = x;
        downY = y;
        lastX = x;
        downTime = System.currentTimeMillis();
        handler.postDelayed(longPressRunnable, LONG_PRESS_MS);
        invalidate();
    }

    private Layouts.Key findKeyAt(float x, float y) {
        if (y < toolbarHeight) {
            return null;
        }
        for (Layouts.Row row : rows) {
            for (Layouts.Key key : row.keys) {
                if (key.rect.contains(x, y)) {
                    return key;
                }
            }
        }
        return null;
    }

    private void handleKeyMove(float x, float y) {
        Layouts.Key key = pressedKey;
        if (key == null) {
            return;
        }
        float dx = x - downX;
        float dy = y - downY;

        if (altActive) {
            int idx = popupIndexAt(x, y);
            if (idx >= 0) {
                altIndex = idx;
            } else if (y > key.rect.bottom + 90f * density) {
                cancelled = true;
            }
            invalidate();
            return;
        }

        if (deleteSwipe) {
            deleteAccum += x - lastX;
            lastX = x;
            while (Math.abs(deleteAccum) >= 15f * density) {
                listener.onDeleteWord();
                deleteAccum -= Math.signum(deleteAccum) * 15f * density;
            }
            invalidate();
            return;
        }

        if (key.code == Layouts.CODE_SPACE) {
            if (!swiped && Math.abs(dx) > 8f * density) {
                swiped = true;
                cancelCallbacks();
            }
            if (swiped) {
                spaceAccum += x - lastX;
                lastX = x;
                while (Math.abs(spaceAccum) >= 16f * density) {
                    boolean right = spaceAccum > 0f;
                    listener.onMoveCursor(right);
                    spaceAccum -= (right ? 1f : -1f) * 16f * density;
                }
            }
            invalidate();
            return;
        }

        if (key.code == Layouts.CODE_BACKSPACE && Math.abs(dx) > 28f * density) {
            // Swiping on delete removes whole words; holding still repeats characters.
            deleteSwipe = true;
            repeating = false;
            cancelCallbacks();
            lastX = x;
            deleteAccum = 0f;
            listener.onDeleteWord();
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            invalidate();
            return;
        }

        if (key.code != Layouts.CODE_BACKSPACE) {
            float move = (float) Math.hypot(dx, dy);
            if (move > 22f * density) {
                Layouts.Key other = findKeyAt(x, y);
                if (other != null && other != key) {
                    // Slide to correct a touch, like Gboard.
                    cancelCallbacks();
                    startKey(other, x, y);
                    return;
                }
                if (other == null && move > 70f * density) {
                    cancelled = true;
                    cancelCallbacks();
                    invalidate();
                }
            }
        }
    }

    private void finishKey() {
        Layouts.Key key = pressedKey;
        if (key == null) {
            touchMode = TOUCH_NONE;
            return;
        }
        boolean wasCancelled = cancelled;
        boolean wasAlt = altActive;
        int chosen = altIndex;
        boolean wasDeleteSwipe = deleteSwipe;
        boolean wasSwiped = swiped;
        boolean wasRepeating = repeating;

        cancelCallbacks();
        resetPressedState();
        touchMode = TOUCH_NONE;

        if (!wasCancelled) {
            if (wasDeleteSwipe) {
                // The swipe already deleted the words.
            } else if (wasAlt) {
                if (key.alts != null && chosen >= 0 && chosen < key.alts.length) {
                    listener.onText(key.alts[chosen]);
                }
            } else if (wasSwiped) {
                // A space swipe only moved the cursor.
            } else if (key.code == Layouts.CODE_BACKSPACE) {
                if (!wasRepeating) {
                    listener.onBackspace();
                }
            } else if (key.code == Layouts.CODE_SHIFT) {
                listener.onShift();
            } else if (key.code == Layouts.CODE_ENTER) {
                listener.onEnter();
                if (!arabic && shiftState != 2) {
                    shiftState = 1;
                    rebuildLayout();
                } else {
                    invalidate();
                }
            } else if (key.code == Layouts.CODE_SYMBOLS) {
                listener.onToggleSymbols();
            } else if (key.code == Layouts.CODE_LANGUAGE) {
                listener.onToggleLanguage();
            } else if (key.code == Layouts.CODE_SPACE) {
                listener.onSpace();
            } else if (key.text != null && !key.text.isEmpty()) {
                listener.onText(key.text);
                if (key.letter && shiftState == 1) {
                    shiftState = 0;
                    rebuildLayout();
                } else {
                    invalidate();
                }
            }
        }
        invalidate();
    }

    private int toolbarIndexAt(float x) {
        if (x < 0 || x > getWidth()) {
            return -1;
        }
        int idx = (int) (x / (getWidth() / (float) TB_COUNT));
        return Math.max(0, Math.min(TB_COUNT - 1, idx));
    }

    private void handleToolbar(int index) {
        if (index == TB_CLIP) {
            if (clipboardOpen) {
                listener.onClipClose();
            } else {
                listener.onToolbar(TB_CLIP);
            }
        } else {
            listener.onToolbar(index);
        }
    }

    private void handlePanelTap(float x, float y) {
        float headerTop = toolbarHeight;
        if (y >= headerTop && y <= headerTop + 36f * density && x >= getWidth() - 86f * density) {
            listener.onClipClose();
            return;
        }
        float listTop = listTop();
        float listBottom = getHeight() - bottomPad();
        if (y < listTop || y > listBottom) {
            return;
        }
        float rowH = 54f * density;
        float step = 60f * density;
        int index = (int) ((y - listTop + panelScroll) / step);
        if (index < 0 || index >= clipItems.size()) {
            return;
        }
        float rowTop = listTop + index * step - panelScroll;
        if (y < rowTop || y > rowTop + rowH) {
            return;
        }
        ClipStore.ClipItem item = clipItems.get(index);
        float pinX = getWidth() - 54f * density;
        float delX = getWidth() - 24f * density;
        float iconTouch = 17f * density;
        if (Math.abs(x - pinX) <= iconTouch) {
            listener.onClipPin(item);
        } else if (Math.abs(x - delX) <= iconTouch) {
            listener.onClipDelete(item);
        } else if (x >= 8f * density && x <= getWidth() - 8f * density) {
            listener.onClipPaste(item);
        }
    }

    private float listTop() {
        return toolbarHeight + 36f * density;
    }

    private float bottomPad() {
        return 4f * density + bottomInset;
    }

    private float clampPanelScroll(float value) {
        float listTop = listTop();
        float listH = getHeight() - bottomPad() - listTop;
        float contentH = clipItems.size() * 60f * density;
        float max = Math.max(0f, contentH - listH);
        return Math.max(0f, Math.min(max, value));
    }

    private void cancelCallbacks() {
        handler.removeCallbacks(longPressRunnable);
        handler.removeCallbacks(deleteRepeatRunnable);
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelCallbacks();
        super.onDetachedFromWindow();
    }

    // ---------------------------------------------------------------------
    // Drawing
    // ---------------------------------------------------------------------

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawColor(colorKeyboardBg);
        drawToolbar(canvas);
        if (clipboardOpen) {
            drawClipboard(canvas);
        } else {
            drawKeys(canvas);
            drawPopup(canvas);
        }
    }

    private void drawToolbar(Canvas canvas) {
        toolbarBgPaint.setColor(colorToolbarBg);
        canvas.drawRect(0, 0, getWidth(), toolbarHeight, toolbarBgPaint);
        dividerPaint.setColor(colorKeyBorder);
        canvas.drawRect(0, toolbarHeight - Math.max(1f, density * 0.6f), getWidth(), toolbarHeight, dividerPaint);

        float cell = getWidth() / (float) TB_COUNT;
        for (int i = 0; i < TB_COUNT; i++) {
            if (i == toolbarPressed) {
                fillPaint.setColor(colorToolbarPressed);
                RectF r = new RectF(i * cell + 6f * density, 4f * density,
                        (i + 1) * cell - 6f * density, toolbarHeight - 4f * density);
                canvas.drawRoundRect(r, 12f * density, 12f * density, fillPaint);
            } else if (clipboardOpen && i == TB_CLIP) {
                fillPaint.setColor(colorToolbarActive);
                RectF r = new RectF(i * cell + 6f * density, 4f * density,
                        (i + 1) * cell - 6f * density, toolbarHeight - 4f * density);
                canvas.drawRoundRect(r, 12f * density, 12f * density, fillPaint);
            }
            int resId;
            switch (i) {
                case TB_COPY:
                    resId = R.drawable.ic_copy;
                    break;
                case TB_PASTE:
                    resId = R.drawable.ic_paste;
                    break;
                case TB_CUT:
                    resId = R.drawable.ic_cut;
                    break;
                case TB_CLIP:
                    resId = R.drawable.ic_history;
                    break;
                case TB_THEME:
                    resId = dark ? R.drawable.ic_light : R.drawable.ic_dark;
                    break;
                default:
                    resId = R.drawable.ic_settings;
                    break;
            }
            int tint = (clipboardOpen && i == TB_CLIP) ? colorAccent : colorToolbarIcon;
            drawIcon(canvas, resId, (i + 0.5f) * cell, toolbarHeight * 0.5f, 22f * density, tint);
        }
    }

    private void drawKeys(Canvas canvas) {
        textPaint.setTextAlign(Paint.Align.CENTER);
        smallPaint.setTextAlign(Paint.Align.CENTER);
        float radius = 9f * density;
        for (Layouts.Row row : rows) {
            for (Layouts.Key key : row.keys) {
                boolean isPressed = touchMode == TOUCH_KEY && pressedKey == key
                        && !cancelled && !swiped && !altActive;
                boolean isEnter = key.code == Layouts.CODE_ENTER;
                boolean shiftActive = key.code == Layouts.CODE_SHIFT && shiftState > 0;
                boolean accentKey = isEnter || shiftActive;

                int fill;
                int fg;
                if (accentKey) {
                    fill = colorAccent;
                    fg = colorOnAccent;
                } else if (isPressed) {
                    fill = key.special ? colorSpecialPressed : colorKeyPressed;
                    fg = colorText;
                } else {
                    fill = key.special ? colorSpecialBg : colorKeyBg;
                    fg = colorText;
                }
                fillPaint.setColor(fill);
                canvas.drawRoundRect(key.rect, radius, radius, fillPaint);

                if (!accentKey) {
                    strokePaint.setColor(colorKeyBorder);
                    canvas.drawRoundRect(key.rect, radius, radius, strokePaint);
                }

                float cx = key.rect.centerX();
                float cy = key.rect.centerY();
                if (key.icon != 0) {
                    drawIcon(canvas, key.icon, cx, cy, 22f * density, fg);
                    if (key.code == Layouts.CODE_SHIFT && shiftState == 2) {
                        fillPaint.setColor(fg);
                        canvas.drawCircle(cx, key.rect.bottom - 7f * density, 2.2f * density, fillPaint);
                    }
                } else if (key.code == Layouts.CODE_SPACE) {
                    smallPaint.setColor(colorSubText);
                    smallPaint.setTextSize(12f * scaledDensity);
                    String label = arabic ? "العربية" : "English";
                    canvas.drawText(label, cx, baselineFor(smallPaint, cy), smallPaint);
                } else {
                    textPaint.setColor(fg);
                    float sizeSp;
                    if (key.label.length() > 2) {
                        sizeSp = 14f;
                    } else if (key.special) {
                        sizeSp = 16f;
                    } else if (arabic) {
                        sizeSp = 22f;
                    } else {
                        sizeSp = 20f;
                    }
                    textPaint.setTextSize(sizeSp * scaledDensity);
                    textPaint.setTypeface(key.special || arabic ? boldTypeface : regularTypeface);
                    canvas.drawText(key.label, cx, baselineFor(textPaint, cy), textPaint);
                }
            }
        }
    }

    private static float baselineFor(Paint paint, float centerY) {
        Paint.FontMetrics fm = paint.getFontMetrics();
        return centerY - (fm.ascent + fm.descent) * 0.5f;
    }

    private String[] popupItems() {
        if (touchMode != TOUCH_KEY || pressedKey == null || cancelled || swiped || deleteSwipe) {
            return null;
        }
        if (altActive) {
            return pressedKey.alts;
        }
        if (pressedKey.code == Layouts.CODE_TEXT && pressedKey.label != null
                && !pressedKey.label.isEmpty()) {
            return new String[]{pressedKey.label};
        }
        return null;
    }

    private RectF[] buildPopupRects(String[] items) {
        float itemW = 44f * density;
        float itemH = 48f * density;
        float gap = 2f * density;
        float total = items.length * itemW + (items.length - 1) * gap;
        float left = pressedKey.rect.centerX() - total * 0.5f;
        left = Math.max(4f * density, Math.min(left, getWidth() - 4f * density - total));
        float top = pressedKey.rect.top - itemH - 6f * density;
        if (top < 2f * density) {
            top = 2f * density;
        }
        RectF[] rects = new RectF[items.length];
        float x = left;
        for (int i = 0; i < items.length; i++) {
            rects[i] = new RectF(x, top, x + itemW, top + itemH);
            x += itemW + gap;
        }
        return rects;
    }

    private int popupIndexAt(float x, float y) {
        String[] items = popupItems();
        if (items == null) {
            return -1;
        }
        RectF[] rects = buildPopupRects(items);
        for (int i = 0; i < rects.length; i++) {
            // Generous vertical hit area so it is easy to slide onto the alternative.
            RectF r = rects[i];
            if (x >= r.left - 4f * density && x <= r.right + 4f * density
                    && y >= r.top - 30f * density && y <= r.bottom + 30f * density) {
                return i;
            }
        }
        return -1;
    }

    private void drawPopup(Canvas canvas) {
        String[] items = popupItems();
        if (items == null || items.length == 0) {
            return;
        }
        RectF[] rects = buildPopupRects(items);
        float radius = 10f * density;
        for (int i = 0; i < items.length; i++) {
            RectF r = rects[i];
            boolean selected = altActive && i == altIndex;
            fillPaint.setColor(selected ? colorAccent : colorPopupBg);
            canvas.drawRoundRect(r, radius, radius, fillPaint);
            strokePaint.setColor(selected ? colorAccent : colorPopupStroke);
            canvas.drawRoundRect(r, radius, radius, strokePaint);

            popupTextPaint.setColor(selected ? colorOnAccent : colorText);
            popupTextPaint.setTextSize((items.length > 1 ? 19f : 22f) * scaledDensity);
            popupTextPaint.setTypeface(regularTypeface);
            canvas.drawText(items[i], r.centerX(), baselineFor(popupTextPaint, r.centerY()), popupTextPaint);
        }
    }

    private void drawClipboard(Canvas canvas) {
        float headerTop = toolbarHeight;
        float headerBottom = headerTop + 36f * density;

        textPaint.setColor(colorText);
        textPaint.setTextAlign(Paint.Align.LEFT);
        textPaint.setTextSize(16f * scaledDensity);
        textPaint.setTypeface(boldTypeface);
        float titleBaseline = baselineFor(textPaint, (headerTop + headerBottom) * 0.5f);
        canvas.drawText("الحافظة", 14f * density, titleBaseline, textPaint);

        textPaint.setColor(colorAccent);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setTextSize(14f * scaledDensity);
        textPaint.setTypeface(boldTypeface);
        canvas.drawText("إغلاق", getWidth() - 14f * density, titleBaseline, textPaint);

        float listTop = listTop();
        float listBottom = getHeight() - bottomPad();
        if (clipItems.isEmpty()) {
            textPaint.setColor(colorSubText);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(15f * scaledDensity);
            textPaint.setTypeface(regularTypeface);
            canvas.drawText("لا يوجد نص منسوخ بعد", getWidth() * 0.5f,
                    (listTop + listBottom) * 0.5f, textPaint);
            return;
        }

        float rowH = 54f * density;
        float step = 60f * density;
        float radius = 12f * density;
        int first = Math.max(0, (int) Math.floor(panelScroll / step));
        int last = Math.min(clipItems.size() - 1, (int) Math.ceil((panelScroll + (listBottom - listTop)) / step));

        canvas.save();
        canvas.clipRect(0, listTop, getWidth(), listBottom);
        for (int i = first; i <= last; i++) {
            ClipStore.ClipItem item = clipItems.get(i);
            float top = listTop + i * step - panelScroll;
            RectF card = new RectF(8f * density, top, getWidth() - 8f * density, top + rowH);
            fillPaint.setColor(colorPanelCard);
            canvas.drawRoundRect(card, radius, radius, fillPaint);
            strokePaint.setColor(colorPanelStroke);
            canvas.drawRoundRect(card, radius, radius, strokePaint);

            float textLeft = card.left + 16f * density;
            float textRight = getWidth() - 78f * density;
            float avail = Math.max(0f, textRight - textLeft);
            textPaint.setColor(colorText);
            textPaint.setTextAlign(Paint.Align.LEFT);
            textPaint.setTextSize(15.5f * scaledDensity);
            textPaint.setTypeface(regularTypeface);
            CharSequence shown = TextUtils.ellipsize(item.text, textPaint, avail, TextUtils.TruncateAt.END);
            canvas.drawText(shown.toString(), textLeft, baselineFor(textPaint, card.centerY()), textPaint);

            float pinX = getWidth() - 54f * density;
            float delX = getWidth() - 24f * density;
            drawIcon(canvas, R.drawable.ic_pin, pinX, card.centerY(), 19f * density,
                    item.pinned ? colorAccent : colorSubText);
            drawIcon(canvas, R.drawable.ic_delete, delX, card.centerY(), 19f * density, colorSubText);
        }
        canvas.restore();
    }

    private void drawIcon(Canvas canvas, int resId, float cx, float cy, float size, int color) {
        Drawable d = iconCache.get(resId);
        if (d == null) {
            d = getContext().getDrawable(resId);
            if (d == null) {
                return;
            }
            d = d.mutate();
            iconCache.put(resId, d);
        }
        d.setTint(color);
        int half = (int) (size * 0.5f);
        d.setBounds((int) (cx - half), (int) (cy - half), (int) (cx + half), (int) (cy + half));
        d.draw(canvas);
    }
}
