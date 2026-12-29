package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Panel with desktop-style keys (F1-F12, navigation, arrows, etc.) opened from Enter's
 * long-press more-keys icon. Kept in the keyboard window so focus stays with the editor.
 */
public final class DesktopKeysPanelHelper {
    public interface Listener {
        void onDesktopKey(int keyCode);
        void onClose();
    }

    private static final int COLUMNS = 7;
    private static final String[] LABELS = {
            "Esc", "F1", "F2", "F3", "F4", "F5", "F6",
            "F7", "F8", "F9", "F10", "F11", "F12", "Tab",
            "Home", "End", "PgUp", "PgDn", "Ins", "Del", "PrtSc",
            "Caps", "Pause", "Menu", "◀", "▲", "▼", "▶"
    };
    private static final int[] KEY_CODES = {
            android.view.KeyEvent.KEYCODE_ESCAPE,
            android.view.KeyEvent.KEYCODE_F1, android.view.KeyEvent.KEYCODE_F2,
            android.view.KeyEvent.KEYCODE_F3, android.view.KeyEvent.KEYCODE_F4,
            android.view.KeyEvent.KEYCODE_F5, android.view.KeyEvent.KEYCODE_F6,
            android.view.KeyEvent.KEYCODE_F7, android.view.KeyEvent.KEYCODE_F8,
            android.view.KeyEvent.KEYCODE_F9, android.view.KeyEvent.KEYCODE_F10,
            android.view.KeyEvent.KEYCODE_F11, android.view.KeyEvent.KEYCODE_F12,
            android.view.KeyEvent.KEYCODE_TAB,
            android.view.KeyEvent.KEYCODE_MOVE_HOME, android.view.KeyEvent.KEYCODE_MOVE_END,
            android.view.KeyEvent.KEYCODE_PAGE_UP, android.view.KeyEvent.KEYCODE_PAGE_DOWN,
            android.view.KeyEvent.KEYCODE_INSERT, android.view.KeyEvent.KEYCODE_FORWARD_DEL,
            android.view.KeyEvent.KEYCODE_SYSRQ,
            android.view.KeyEvent.KEYCODE_CAPS_LOCK, android.view.KeyEvent.KEYCODE_BREAK,
            android.view.KeyEvent.KEYCODE_MENU,
            android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_UP,
            android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT
    };

    private final Context mContext;
    private final Listener mListener;
    private final LinearLayout mRoot;
    private final List<TextView> mKeyViews = new ArrayList<>();
    private final TextView mCloseView;
    private int mBackgroundColor = Color.DKGRAY;
    private int mForegroundColor = Color.WHITE;

    public DesktopKeysPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;

        mRoot = new LinearLayout(context);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        final LinearLayout grid = new LinearLayout(context);
        grid.setOrientation(LinearLayout.VERTICAL);
        final int pad = dp(4);
        grid.setPadding(pad, pad, pad, pad);
        final int margin = dp(2);

        int index = 0;
        final int rowCount = (LABELS.length + COLUMNS - 1) / COLUMNS;
        for (int r = 0; r < rowCount; r++) {
            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            for (int c = 0; c < COLUMNS && index < LABELS.length; c++, index++) {
                final String label = LABELS[index];
                final int keyCode = KEY_CODES[index];
                final TextView key = createTextView(label, label.length() == 1 ? 17 : 13);
                key.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(final View v) {
                        if (mListener != null) mListener.onDesktopKey(keyCode);
                    }
                });
                final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(margin, margin, margin, margin);
                row.addView(key, lp);
                mKeyViews.add(key);
            }
            grid.addView(row);
        }
        mRoot.addView(grid, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        final LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(pad, dp(2), pad, dp(4));

        mCloseView = createTextView("ABC", 14);
        mCloseView.setPadding(dp(18), 0, dp(18), 0);
        mCloseView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                if (mListener != null) mListener.onClose();
            }
        });
        final LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT);
        bottom.addView(mCloseView, closeLp);
        mRoot.addView(bottom, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(36)));

        setColors(mBackgroundColor, mForegroundColor);
    }

    public View getView() {
        return mRoot;
    }

    public void setColors(final int backgroundColor, final int foregroundColor) {
        mBackgroundColor = backgroundColor;
        mForegroundColor = foregroundColor;
        mRoot.setBackgroundColor(backgroundColor);
        for (final TextView key : mKeyViews) {
            key.setTextColor(foregroundColor);
            key.setBackground(makeKeyBackground(blend(backgroundColor, foregroundColor, 0.14f),
                    blend(backgroundColor, foregroundColor, 0.24f)));
        }
        mCloseView.setTextColor(foregroundColor);
        mCloseView.setBackground(makeKeyBackground(blend(backgroundColor, foregroundColor, 0.22f),
                blend(backgroundColor, foregroundColor, 0.34f)));
    }

    private TextView createTextView(final String text, final int textSizeSp) {
        final TextView tv = new TextView(mContext);
        tv.setText(text);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        tv.setSingleLine(true);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
        tv.setClickable(true);
        tv.setFocusable(false);
        return tv;
    }

    private GradientDrawable makeKeyBackground(final int fillColor, final int strokeColor) {
        final GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(6));
        d.setColor(fillColor);
        d.setStroke(dp(1), strokeColor);
        return d;
    }

    private static int blend(final int c1, final int c2, final float ratio) {
        final float r = Math.max(0f, Math.min(1f, ratio));
        return Color.rgb(
                (int) (Color.red(c1) * (1f - r) + Color.red(c2) * r),
                (int) (Color.green(c1) * (1f - r) + Color.green(c2) * r),
                (int) (Color.blue(c1) * (1f - r) + Color.blue(c2) * r));
    }

    private int dp(final int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                mContext.getResources().getDisplayMetrics()));
    }
}
