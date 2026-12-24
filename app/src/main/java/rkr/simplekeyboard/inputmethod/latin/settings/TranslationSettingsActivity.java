package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import rkr.simplekeyboard.inputmethod.latin.ToolbarConfig;

public final class TranslationSettingsActivity extends Activity {
    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad,pad,pad,pad);

        final TextView title = new TextView(this);
        title.setText("Translation (Gemini / DeepL / Groq)");
        title.setTextSize(18);
        root.addView(title);

        final TextView pLabel = new TextView(this);
        pLabel.setText("Provider");
        root.addView(pLabel);

        final Spinner provider = new Spinner(this);
        final String[] providers = new String[]{"gemini","deepl","groq"};
        provider.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, providers));
        root.addView(provider);

        final TextView kLabel = new TextView(this);
        kLabel.setText("API Key");
        root.addView(kLabel);

        final EditText key = new EditText(this);
        key.setHint("API key");
        root.addView(key);

        final TextView tLabel = new TextView(this);
        tLabel.setText("Target language (e.g. en, ar, fr)");
        root.addView(tLabel);

        final EditText target = new EditText(this);
        target.setHint("en");
        root.addView(target);

        final Button save = new Button(this);
        save.setText("Save");
        root.addView(save);

        // load
        final String currentProvider = ToolbarConfig.getTranslateProvider(this);
        int idx = 0;
        for (int i=0;i<providers.length;i++) if (providers[i].equals(currentProvider)) idx=i;
        provider.setSelection(idx);
        key.setText(ToolbarConfig.getTranslateKey(this, providers[idx]));
        target.setText(ToolbarConfig.getTranslateTarget(this));

        provider.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                key.setText(ToolbarConfig.getTranslateKey(TranslationSettingsActivity.this, providers[position]));
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) {
                final String p = (String) provider.getSelectedItem();
                ToolbarConfig.setTranslateProvider(TranslationSettingsActivity.this, p);
                ToolbarConfig.setTranslateKey(TranslationSettingsActivity.this, p, key.getText().toString());
                ToolbarConfig.setTranslateTarget(TranslationSettingsActivity.this, target.getText().toString());
                Toast.makeText(TranslationSettingsActivity.this, "Saved", Toast.LENGTH_SHORT).show();
                finish();
            }
        });

        setContentView(root);
    }
}
