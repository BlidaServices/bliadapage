package rkr.simplekeyboard.inputmethod.latin;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;

public final class ClipboardPanelHelper {
    public interface Listener {
        void onPaste(String text);
        void onClose();
    }

    private final Context mContext;
    private final Listener mListener;
    private LinearLayout mRoot;
    private LinearLayout mList;
    private TextView mPageLabel;
    private int mBg;
    private int mFg;
    private int mPage = 0; // 0=copies, 1=pinned

    public ClipboardPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;
    }

    public boolean isPinnedPage() { return mPage == 1; }

    public View getView() {
        if (mRoot != null) return mRoot;
        mRoot = new LinearLayout(mContext);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        mPageLabel = new TextView(mContext);
        mPageLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        mPageLabel.setGravity(Gravity.CENTER);
        mPageLabel.setPadding(dp(8), dp(4), dp(8), dp(2));
        mRoot.addView(mPageLabel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final ScrollView sv = new ScrollView(mContext);
        mList = new LinearLayout(mContext);
        mList.setOrientation(LinearLayout.VERTICAL);
        mList.setPadding(dp(6), dp(2), dp(6), dp(6));
        sv.addView(mList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mRoot.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        final View.OnTouchListener swipe = new View.OnTouchListener() {
            float downX, downY; boolean handled;
            @Override public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) { downX = e.getRawX(); downY = e.getRawY(); handled = false; return false; }
                if (a == MotionEvent.ACTION_MOVE && !handled) {
                    float dx = e.getRawX() - downX; float dy = e.getRawY() - downY;
                    if (Math.abs(dx) > dp(40) && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                        handled = true;
                        if (dx < 0) mPage = 1; else mPage = 0;
                        refresh();
                        return true;
                    }
                }
                return false;
            }
        };
        mRoot.setOnTouchListener(swipe);
        sv.setOnTouchListener(swipe);

        refresh();
        return mRoot;
    }

    public void setColors(final int bg, final int fg) {
        mBg = bg; mFg = fg;
        if (mRoot != null) mRoot.setBackgroundColor(bg);
        if (mList != null) mList.setBackgroundColor(bg);
        if (mPageLabel != null) mPageLabel.setTextColor(fg);
        refresh();
    }

    public void refresh() {
        if (mList == null) return;
        if (mPageLabel != null) {
            mPageLabel.setText(mPage == 0 ? "المنسوخات" : "المثبتة");
            mPageLabel.setTextColor(mFg);
            mPageLabel.setAlpha(0.75f);
        }
        mList.removeAllViews();
        final List<String> items = mPage == 0 ? ClipboardHistory.load(mContext) : ClipboardHistory.loadPinned(mContext);
        LatinIME.clipboardDebug(mContext, "refresh page=" + mPage + " count=" + items.size() + " rootW=" + (mRoot != null ? mRoot.getWidth() : -1) + " rootH=" + (mRoot != null ? mRoot.getHeight() : -1));
        if (items.isEmpty()) {
            final TextView empty = new TextView(mContext);
            empty.setText(R.string.clipboard_history_empty);
            empty.setTextColor(mFg);
            empty.setPadding(dp(8), dp(16), dp(8), dp(8));
            mList.addView(empty);
            return;
        }
        final List<String> list = new ArrayList<>(new LinkedHashSet<>(items));
        for (int i = 0; i < list.size(); i += 2) {
            final LinearLayout row = new LinearLayout(mContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(makeItem(list.get(i)));
            if (i + 1 < list.size()) row.addView(makeItem(list.get(i + 1)));
            else row.addView(new View(mContext), new LinearLayout.LayoutParams(0, 1, 1f));
            mList.addView(row);
        }
    }

    private View makeItem(final String text) {
        final boolean pinned = ClipboardHistory.isPinned(mContext, text);
        final LinearLayout card = new LinearLayout(mContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setBackgroundColor(blend(mBg, mFg, 0.08f));

        final TextView tv = new TextView(mContext);
        tv.setTextColor(mFg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        final String preview = preview(text);
        final boolean longText = text.length() > 90 || text.split("\\n").length > 2;
        tv.setText(longText ? preview : text);
        tv.setMaxLines(longText ? 4 : 6);
        card.addView(tv);

        if (longText) {
            final TextView more = new TextView(mContext);
            more.setText("Read more");
            more.setTextColor(mFg);
            more.setAlpha(0.7f);
            more.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            more.setPadding(0, dp(4), 0, 0);
            final boolean[] expanded = {false};
            more.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                tv.setMaxLines(expanded[0] ? 1000 : 4);
                tv.setText(expanded[0] ? text : preview);
                more.setText(expanded[0] ? "Show less" : "Read more");
            });
            card.addView(more);
        }

        final LinearLayout actions = new LinearLayout(mContext);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END);
        actions.setPadding(0, dp(6), 0, 0);

        final android.widget.ImageView copyBtn = new android.widget.ImageView(mContext);
        copyBtn.setImageResource(R.drawable.ic_material_content_copy);
        copyBtn.setColorFilter(mFg);
        copyBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        copyBtn.setOnClickListener(v -> {
            try {
                final ClipboardManager cm = (ClipboardManager) mContext.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
                Toast.makeText(mContext, R.string.toolbar_copy, Toast.LENGTH_SHORT).show();
            } catch (Throwable ignored) {}
        });
        actions.addView(copyBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        final android.widget.ImageView pinBtn = new android.widget.ImageView(mContext);
        pinBtn.setImageResource(R.drawable.ic_material_push_pin);
        pinBtn.setColorFilter(mFg);
        pinBtn.setAlpha(pinned ? 1.0f : 0.45f);
        pinBtn.setPadding(dp(8), dp(4), dp(8), dp(4));
        pinBtn.setOnClickListener(v -> {
            ClipboardHistory.togglePin(mContext, text);
            refresh();
        });
        actions.addView(pinBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        card.addView(actions);
        card.setOnClickListener(v -> mListener.onPaste(text));

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(4), dp(4), dp(4), dp(4));
        card.setLayoutParams(lp);
        return card;
    }

    private String preview(final String text) {
        String t = text.replace('\n', ' ').trim();
        if (t.length() > 120) t = t.substring(0, 120) + "...";
        return t;
    }

    private int blend(final int bg, final int fg, final float a) {
        final int r = Math.round(((bg >> 16) & 0xff) * (1 - a) + ((fg >> 16) & 0xff) * a);
        final int g = Math.round(((bg >> 8) & 0xff) * (1 - a) + ((fg >> 8) & 0xff) * a);
        final int b = Math.round((bg & 0xff) * (1 - a) + (fg & 0xff) * a);
        return (0xFF << 24) | (r << 16) | (g << 8) | b;
    }

    private int dp(final int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, mContext.getResources().getDisplayMetrics()));
    }
}
