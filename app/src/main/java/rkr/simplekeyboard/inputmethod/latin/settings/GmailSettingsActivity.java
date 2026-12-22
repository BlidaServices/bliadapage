package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.GmailStore;
import rkr.simplekeyboard.inputmethod.latin.ImapMailReader;

public final class GmailSettingsActivity extends Activity {
    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final ScrollView scroll = new ScrollView(this);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        final TextView title = new TextView(this);
        title.setText(R.string.gmail_settings_title);
        title.setTextSize(20);
        root.addView(title);

        final EditText emailInput = new EditText(this);
        emailInput.setHint(R.string.gmail_address);
        emailInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailInput.setText(GmailStore.getEmail(this));
        root.addView(emailInput, lpTop(12));

        final EditText passInput = new EditText(this);
        passInput.setHint(R.string.gmail_app_password);
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passInput.setText(GmailStore.getPassword(this));
        root.addView(passInput, lpTop(8));

        final EditText aliasInput = new EditText(this);
        aliasInput.setHint(R.string.gmail_alias);
        aliasInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        aliasInput.setText(GmailStore.getAlias(this));
        root.addView(aliasInput, lpTop(8));

        final Button saveBtn = new Button(this);
        saveBtn.setText(R.string.gmail_save);
        root.addView(saveBtn, lpTop(12));

        final Button testBtn = new Button(this);
        testBtn.setText(R.string.gmail_test);
        root.addView(testBtn, lpTop(8));

        final Button openBtn = new Button(this);
        openBtn.setText(R.string.gmail_open_mail);
        root.addView(openBtn, lpTop(8));

        final TextView hint = new TextView(this);
        hint.setText("IMAP مباشر (imap.gmail.com:993). استخدم App Password من Google وليس كلمة المرور العادية. اختياري: alias لتصفية رسائل DuckDuckGo.");
        hint.setPadding(0, dp(12), 0, 0);
        root.addView(hint);

        saveBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                GmailStore.save(GmailSettingsActivity.this,
                        emailInput.getText().toString(),
                        passInput.getText().toString(),
                        aliasInput.getText().toString());
                Toast.makeText(GmailSettingsActivity.this, R.string.gmail_saved, Toast.LENGTH_SHORT).show();
            }
        });

        testBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                GmailStore.save(GmailSettingsActivity.this,
                        emailInput.getText().toString(),
                        passInput.getText().toString(),
                        aliasInput.getText().toString());
                Toast.makeText(GmailSettingsActivity.this, R.string.gmail_testing, Toast.LENGTH_SHORT).show();
                testBtn.setEnabled(false);
                new Thread(new Runnable() {
                    @Override public void run() {
                        final ImapMailReader.Result res = ImapMailReader.testConnection(GmailSettingsActivity.this);
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override public void run() {
                                testBtn.setEnabled(true);
                                Toast.makeText(GmailSettingsActivity.this,
                                        res.error == null ? getString(R.string.gmail_test_ok) : res.error,
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }).start();
            }
        });

        openBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                GmailStore.save(GmailSettingsActivity.this,
                        emailInput.getText().toString(),
                        passInput.getText().toString(),
                        aliasInput.getText().toString());
                startActivity(new Intent(GmailSettingsActivity.this, MailListActivity.class));
            }
        });

        scroll.addView(root);
        setContentView(scroll);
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
