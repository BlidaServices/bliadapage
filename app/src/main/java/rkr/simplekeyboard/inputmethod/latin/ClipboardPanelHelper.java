package rkr.simplekeyboard.inputmethod.latin;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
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

        final LinearLayout header = new LinearLayout(mContext);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), dp(4), dp(8), dp(4));

        final TextView title = new TextView(mContext);
        title.setText(R.string.clipboard_history_title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView clear = new TextView(mContext);
        clear.setText(R.string.clipboard_history_clear);
        clear.setPadding(dp(8), dp(6), dp(8), dp(6));
        clear.setOnClickListener(v -> {
            ClipboardHistory.clear(mContext);
            refresh();
        });
        header.addView(clear);

        final TextView close = new TextView(mContext);
        close.setText("✕");
        close.setPadding(dp(10), dp(6), dp(10), dp(6));
        close.setOnClickListener(v -> mListener.onClose());
        header.addView(close);

        mRoot.addView(header, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final ScrollView sv = new ScrollView(mContext);
        mList = new LinearLayout(mContext);
        mList.setOrientation(LinearLayout.VERTICAL);
        mList.setPadding(dp(6), dp(4), dp(6), dp(8));
        sv.addView(mList, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        mRoot.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
        return mRoot;
    }

    public void setColors(final int bg, final int fg) {
        mBg = bg; mFg = fg;
        if (mRoot != null) mRoot.setBackgroundColor(bg);
        if (mList != null) mList.setBackgroundColor(bg);
        // update header
        try {
            final LinearLayout header = (LinearLayout) mRoot.getChildAt(0);
            for (int i = 0; i < header.getChildCount(); i++) {
                final View c = header.getChildAt(i);
                if (c instanceof TextView) ((TextView) c).setTextColor(fg);
            }
        } catch (Throwable ignored) {}
        refresh();
    }

    public void refresh() {
        if (mList == null) return;
        mList.removeAllViews();
        final List<String> pinned = ClipboardHistory.loadPinned(mContext);
        final List<String> history = ClipboardHistory.load(mContext);
        final LinkedHashSet<String> all = new LinkedHashSet<>();
        all.addAll(pinned);
        all.addAll(history);
        if (all.isEmpty()) {
            final TextView empty = new TextView(mContext);
            empty.setText(R.string.clipboard_history_empty);
            empty.setTextColor(mFg);
            empty.setPadding(dp(8), dp(16), dp(8), dp(8));
            mList.addView(empty);
            return;
        }
        for (final String text : all) {
            mList.addView(makeItem(text, pinned.contains(text)));
        }
    }

    private View makeItem(final String text, final boolean pinned) {
        final LinearLayout card = new LinearLayout(mContext);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.setBackgroundColor(mBg);

        final TextView tv = new TextView(mContext);
        tv.setTextColor(mFg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        final String preview = preview(text);
        final boolean longText = text.length() > 140 || text.split("\n").length > 3;
        tv.setText(pinned ? "📌 " + (longText ? preview : text) : (longText ? preview : text));
        card.addView(tv);

        if (longText) {
            final TextView more = new TextView(mContext);
            more.setText("Read more");
            more.setTextColor(mFg);
            more.setAlpha(0.7f);
            more.setPadding(0, dp(4), 0, 0);
            final boolean[] expanded = {false};
            more.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                tv.setText(pinned ? "📌 " + (expanded[0] ? text : preview) : (expanded[0] ? text : preview));
                more.setText(expanded[0] ? "Show less" : "Read more");
            });
            card.addView(more);
        }

        card.setOnClickListener(v -> mListener.onPaste(text));
        card.setOnLongClickListener(v -> {
            showItemMenu(text, pinned);
            return true;
        });

        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(6));
        card.setLayoutParams(lp);
        return card;
    }

    private void showItemMenu(final String text, final boolean pinned) {
        final String[] options = new String[]{getStr(R.string.toolbar_copy), pinned ? "Unpin" : "Pin", "Delete"};
        new AlertDialog.Builder(mContext)
                .setItems(options, (DialogInterface d, int which) -> {
                    if (which == 0) {
                        try {
                            final ClipboardManager cm = (ClipboardManager) mContext.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("text", text));
                            Toast.makeText(mContext, R.string.toolbar_copy, Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {}
                    } else if (which == 1) {
                        ClipboardHistory.togglePin(mContext, text);
                        refresh();
                    } else if (which == 2) {
                        ClipboardHistory.remove(mContext, text);
                        refresh();
                    }
                })
                .show();
    }

    private String preview(final String text) {
        String t = text.replace('\n', ' ').trim();
        if (t.length() > 140) t = t.substring(0, 140) + "...";
        return t;
    }

    private String getStr(final int res) {
        try { return mContext.getString(res); } catch (Throwable t) { return ""; }
    }

    private int dp(final int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, mContext.getResources().getDisplayMetrics()));
    }
}
