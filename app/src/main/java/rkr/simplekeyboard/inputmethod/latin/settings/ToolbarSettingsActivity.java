package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.ToolbarConfig;

public final class ToolbarSettingsActivity extends Activity {
    private LinearLayout mListContainer;
    private List<ToolbarConfig.Item> mItems;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mItems = ToolbarConfig.getItems(this);

        final ScrollView scroll = new ScrollView(this);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        final TextView title = new TextView(this);
        title.setText(R.string.toolbar_settings_title);
        title.setTextSize(20);
        root.addView(title);

        final TextView hint = new TextView(this);
        hint.setText(R.string.toolbar_settings_summary);
        hint.setPadding(0, dp(4), 0, dp(12));
        root.addView(hint);

        mListContainer = new LinearLayout(this);
        mListContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(mListContainer);

        final Button tokenBtn = new Button(this);
        tokenBtn.setText(R.string.toolbar_ddg_token_title);
        tokenBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(final View v) {
                showTokenDialog();
            }
        });
        final LinearLayout.LayoutParams tokenLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tokenLp.topMargin = dp(16);
        root.addView(tokenBtn, tokenLp);

        final TextView tokenHint = new TextView(this);
        tokenHint.setText(R.string.toolbar_ddg_token_summary);
        tokenHint.setPadding(0, dp(4), 0, 0);
        root.addView(tokenHint);

        scroll.addView(root);
        setContentView(scroll);
        renderItems();
    }

    private void renderItems() {
        mListContainer.removeAllViews();
        for (int i = 0; i < mItems.size(); i++) {
            final int index = i;
            final ToolbarConfig.Item item = mItems.get(i);

            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));

            final CheckBox cb = new CheckBox(this);
            cb.setChecked(item.enabled);
            cb.setText(ToolbarConfig.labelFor(this, item.id));
            cb.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(final CompoundButton buttonView, final boolean isChecked) {
                    item.enabled = isChecked;
                    ToolbarConfig.saveItems(ToolbarSettingsActivity.this, mItems);
                    // if enabling email and no token, prompt
                    if (isChecked && ToolbarConfig.ID_EMAIL.equals(item.id)
                            && ToolbarConfig.getDdgToken(ToolbarSettingsActivity.this).isEmpty()) {
                        showTokenDialog();
                    }
                }
            });
            row.addView(cb);

            final Button up = new Button(this);
            up.setText("▲");
            up.setMinWidth(dp(48));
            up.setMinimumWidth(dp(48));
            up.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    move(index, -1);
                }
            });
            row.addView(up, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT));

            final Button down = new Button(this);
            down.setText("▼");
            down.setMinWidth(dp(48));
            down.setMinimumWidth(dp(48));
            down.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    move(index, 1);
                }
            });
            row.addView(down, new LinearLayout.LayoutParams(dp(48), ViewGroup.LayoutParams.WRAP_CONTENT));

            mListContainer.addView(row);
        }
    }

    private void move(final int index, final int delta) {
        final int newIndex = index + delta;
        if (newIndex < 0 || newIndex >= mItems.size()) return;
        final ToolbarConfig.Item item = mItems.remove(index);
        mItems.add(newIndex, item);
        ToolbarConfig.saveItems(this, mItems);
        renderItems();
    }

    private void showTokenDialog() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setText(ToolbarConfig.getDdgToken(this));
        input.setSelection(input.getText().length());
        int pad = dp(16);
        final LinearLayout container = new LinearLayout(this);
        container.setPadding(pad, dp(8), pad, 0);
        container.addView(input, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(this)
                .setTitle(R.string.toolbar_ddg_token_title)
                .setMessage(R.string.toolbar_ddg_token_dialog)
                .setView(container)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(final DialogInterface dialog, final int which) {
                        ToolbarConfig.setDdgToken(ToolbarSettingsActivity.this,
                                input.getText().toString());
                        Toast.makeText(ToolbarSettingsActivity.this, android.R.string.ok, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int dp(final int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
