package rkr.simplekeyboard.inputmethod.latin;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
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
    private int mBg;
    private int mFg;

    public ClipboardPanelHelper(final Context context, final Listener listener) {
        mContext = context;
        mListener = listener;
    }

    public View getView() {
        if (mRoot != null) return mRoot;
        mRoot = new LinearLayout(mContext);
        mRoot.setOrientation(LinearLayout.VERTICAL);
        mRoot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(260)));
        mRoot.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        final ScrollView sv = new ScrollView(mContext);
        mList = new LinearLayout(mContext);
        mList.setOrientation(LinearLayout.VERTICAL);
        mList.setPadding(dp(6), dp(6), dp(6), dp(6));
        sv.addView(mList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mRoot.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        refresh();
        return mRoot;
    }

    public void setColors(final int bg, final int fg) {
        mBg = bg; mFg = fg;
        if (mRoot != null) mRoot.setBackgroundColor(bg);
        if (mList != null) mList.setBackgroundColor(bg);
        refresh();
    }

    public void refresh() {
        if (mList == null) return;
        mList.removeAllViews();
        final List<String> pinned = ClipboardHistory.loadPinned(mContext);
        if (pinned.isEmpty()) {
            final TextView empty = new TextView(mContext);
            empty.setText(R.string.clipboard_history_empty);
            empty.setTextColor(mFg);
            empty.setPadding(dp(8), dp(16), dp(8), dp(8));
            mList.addView(empty);
            return;
        }
        final List<String> items = new ArrayList<>(new LinkedHashSet<>(pinned));
        for (int i = 0; i < items.size(); i += 2) {
            final LinearLayout row = new LinearLayout(mContext);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            final String left = items.get(i);
            row.addView(makeItem(left));
            if (i + 1 < items.size()) {
                row.addView(makeItem(items.get(i + 1)));
            } else {
                final View spacer = new View(mContext);
                row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            }
            mList.addView(row);
        }
    }

    private View makeItem(final String text) {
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
        pinBtn.setAlpha(pinned ? 1.0f : 0.7f);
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
