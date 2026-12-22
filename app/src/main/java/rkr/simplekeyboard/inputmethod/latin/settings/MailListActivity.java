package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.GmailStore;
import rkr.simplekeyboard.inputmethod.latin.ImapMailReader;
import rkr.simplekeyboard.inputmethod.latin.MailItem;

public final class MailListActivity extends Activity {
    private LinearLayout mList;
    private TextView mStatus;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final ScrollView scroll = new ScrollView(this);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        final TextView title = new TextView(this);
        title.setText(R.string.gmail_inbox_title);
        title.setTextSize(20);
        root.addView(title);

        final Button refresh = new Button(this);
        refresh.setText(R.string.gmail_refresh);
        root.addView(refresh, lpTop(8));

        mStatus = new TextView(this);
        mStatus.setPadding(0, dp(8), 0, dp(8));
        root.addView(mStatus);

        mList = new LinearLayout(this);
        mList.setOrientation(LinearLayout.VERTICAL);
        root.addView(mList);

        scroll.addView(root);
        setContentView(scroll);

        refresh.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { load(); }
        });

        load();
    }

    private void load() {
        if (!GmailStore.isConfigured(this)) {
            mStatus.setText(R.string.gmail_not_configured);
            return;
        }
        mStatus.setText(R.string.gmail_loading);
        mList.removeAllViews();
        new Thread(new Runnable() {
            @Override public void run() {
                final ImapMailReader.Result res = ImapMailReader.fetchRecent(MailListActivity.this);
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override public void run() {
                        if (res.error != null) {
                            mStatus.setText(res.error);
                            return;
                        }
                        final List<MailItem> items = res.items;
                        if (items == null || items.isEmpty()) {
                            mStatus.setText(R.string.gmail_empty);
                            return;
                        }
                        mStatus.setText(items.size() + " رسالة");
                        render(items);
                    }
                });
            }
        }).start();
    }

    private void render(final List<MailItem> items) {
        mList.removeAllViews();
        final SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault());
        for (final MailItem item : items) {
            final LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(0, dp(10), 0, dp(10));

            final TextView from = new TextView(this);
            from.setText(item.from);
            from.setTextSize(14);
            card.addView(from);

            final TextView subject = new TextView(this);
            subject.setText(item.subject);
            subject.setTextSize(15);
            card.addView(subject);

            final TextView meta = new TextView(this);
            final String time = item.receivedAt > 0 ? fmt.format(new Date(item.receivedAt)) : "";
            meta.setText(time);
            meta.setTextSize(12);
            card.addView(meta);

            final TextView body = new TextView(this);
            body.setText(item.bodyPreview);
            body.setTextSize(13);
            card.addView(body);

            final View divider = new View(this);
            divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
            divider.setBackgroundColor(0x33888888);

            mList.addView(card);
            mList.addView(divider);
        }
    }

    private LinearLayout.LayoutParams lpTop(final int dpTop) {
        final LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dpTop);
        return lp;
    }

    private int dp(final int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
