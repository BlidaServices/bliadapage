package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.util.Linkify;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.GmailStore;
import rkr.simplekeyboard.inputmethod.latin.ImapMailReader;
import rkr.simplekeyboard.inputmethod.latin.MailItem;
import rkr.simplekeyboard.inputmethod.latin.ToolbarConfig;

public final class MailListActivity extends Activity {
    private LinearLayout mList;
    private TextView mStatus;
    private TextView mAliasView;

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

        mAliasView = new TextView(this);
        mAliasView.setTextSize(13);
        mAliasView.setPadding(0, dp(4), 0, 0);
        root.addView(mAliasView);

        final LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final Button refresh = new Button(this);
        refresh.setText(R.string.gmail_refresh);
        actions.addView(refresh, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Button openSettings = new Button(this);
        openSettings.setText(R.string.gmail_settings_title);
        actions.addView(openSettings, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(8);
        root.addView(actions, actionsLp);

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
        openSettings.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                startActivity(new android.content.Intent(MailListActivity.this, GmailSettingsActivity.class));
            }
        });

        load();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateAliasLabel();
    }

    private void updateAliasLabel() {
        final String alias = ToolbarConfig.getLastDdgAlias(this);
        if (alias == null || alias.isEmpty()) {
            final String cfg = GmailStore.getAlias(this);
            mAliasView.setText(cfg == null || cfg.isEmpty() ? "الفلتر: آخر بريد مُولّد (غير موجود)" : "الفلتر: " + cfg);
        } else {
            mAliasView.setText("الفلتر: " + alias);
        }
    }

    private void load() {
        updateAliasLabel();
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
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackgroundColor(0x11888888);

            final TextView subject = new TextView(this);
            subject.setText(item.subject == null ? "(بدون موضوع)" : item.subject);
            subject.setTextSize(16);
            subject.setTypeface(subject.getTypeface(), android.graphics.Typeface.BOLD);
            card.addView(subject);

            final TextView from = new TextView(this);
            from.setText(item.from == null ? "" : item.from);
            from.setTextSize(13);
            card.addView(from);

            final TextView meta = new TextView(this);
            final String time = item.receivedAt > 0 ? fmt.format(new Date(item.receivedAt)) : "";
            meta.setText(time);
            meta.setTextSize(12);
            meta.setPadding(0, 0, 0, dp(8));
            card.addView(meta);

            final TextView body = new TextView(this);
            body.setText(item.bodyPreview == null ? "" : item.bodyPreview);
            body.setTextSize(14);
            body.setTextIsSelectable(true);
            body.setAutoLinkMask(Linkify.WEB_URLS | Linkify.EMAIL_ADDRESSES);
            body.setLinksClickable(true);
            card.addView(body);

            final List<String> codes = extractCodes(item.subject, item.bodyPreview);
            if (!codes.isEmpty()) {
                final TextView codesLabel = new TextView(this);
                codesLabel.setText("رموز مكتشفة:");
                codesLabel.setTextSize(12);
                codesLabel.setPadding(0, dp(8), 0, dp(4));
                card.addView(codesLabel);

                final LinearLayout codeRow = new LinearLayout(this);
                codeRow.setOrientation(LinearLayout.VERTICAL);
                for (final String code : codes) {
                    final Button b = new Button(this);
                    b.setText("نسخ: " + code);
                    b.setAllCaps(false);
                    b.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(final View v) {
                            copyText(code);
                        }
                    });
                    codeRow.addView(b);
                }
                card.addView(codeRow);
            }

            final Button copyBody = new Button(this);
            copyBody.setText("نسخ الرسالة");
            copyBody.setAllCaps(false);
            copyBody.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) {
                    final String text = (item.subject == null ? "" : item.subject) + "\n\n" + (item.bodyPreview == null ? "" : item.bodyPreview);
                    copyText(text.trim());
                }
            });
            final LinearLayout.LayoutParams copyLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            copyLp.topMargin = dp(6);
            card.addView(copyBody, copyLp);

            final LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cardLp.bottomMargin = dp(10);
            mList.addView(card, cardLp);
        }
    }

    private List<String> extractCodes(final String subject, final String body) {
        final LinkedHashSet<String> out = new LinkedHashSet<>();
        final String text = ((subject == null ? "" : subject) + "\n" + (body == null ? "" : body));
        // 4-8 digit codes
        final Matcher m = Pattern.compile("(?<!\\d)(\\d{4,8})(?!\\d)").matcher(text);
        while (m.find() && out.size() < 6) {
            final String code = m.group(1);
            // avoid years/long normal numbers heuristically
            if (code.length() == 4 || code.length() == 6 || code.length() == 8 || code.length() == 5) {
                out.add(code);
            }
        }
        // alphanumeric tokens like ABCD-EFGH or XXXX1234 (limited)
        final Matcher m2 = Pattern.compile("(?<![A-Z0-9])([A-Z0-9]{4,6}-[A-Z0-9]{3,6})(?![A-Z0-9])").matcher(text.toUpperCase(Locale.US));
        while (m2.find() && out.size() < 8) {
            out.add(m2.group(1));
        }
        return new ArrayList<>(out);
    }

    private void copyText(final String text) {
        try {
            final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("mail", text));
                Toast.makeText(this, "تم النسخ", Toast.LENGTH_SHORT).show();
            }
        } catch (final Exception ignored) {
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
