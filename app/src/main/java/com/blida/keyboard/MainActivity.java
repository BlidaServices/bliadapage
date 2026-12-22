package com.blida.keyboard;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Setup screen: enable the IME, select it, test it, and switch the single light/dark theme. */
public class MainActivity extends Activity {

    private boolean dark;
    private int cBg;
    private int cCard;
    private int cText;
    private int cSub;
    private int cAccent;
    private int cOnAccent;
    private int cStroke;
    private int cOk;
    private int cBad;

    private TextView statusEnable;
    private TextView statusSelect;
    private Button btnEnable;
    private Button btnSelect;
    private boolean enablePrompted;
    private boolean selectPrompted;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        dark = Prefs.isDark(this);
        setTheme(dark ? android.R.style.Theme_Material_NoActionBar
                : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(savedInstanceState);
        applyPalette();
        applyWindowColors();
        setContentView(buildUi());
        updateStatus();
    }

    private void applyPalette() {
        if (dark) {
            cBg = 0xFF101114;
            cCard = 0xFF1E2024;
            cText = 0xFFE8EAED;
            cSub = 0xFF9AA0A6;
            cAccent = 0xFFA8C7FA;
            cOnAccent = 0xFF0A2A5E;
            cStroke = 0xFF3B3E44;
            cOk = 0xFF81C995;
            cBad = 0xFFF28B82;
        } else {
            cBg = 0xFFF4F6FA;
            cCard = 0xFFFFFFFF;
            cText = 0xFF1B1D21;
            cSub = 0xFF5F6368;
            cAccent = 0xFF0B57D0;
            cOnAccent = 0xFFFFFFFF;
            cStroke = 0xFFDADCE0;
            cOk = 0xFF1E8E3E;
            cBad = 0xFFD93025;
        }
    }

    @SuppressWarnings("deprecation")
    private void applyWindowColors() {
        Window window = getWindow();
        window.setStatusBarColor(cBg);
        window.setNavigationBarColor(cBg);
        int flags = window.getDecorView().getSystemUiVisibility();
        if (!dark) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        } else {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26) {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        window.getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        }
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private LinearLayout.LayoutParams lp(int width, int height, int topMargin) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, height);
        p.topMargin = dp(topMargin);
        return p;
    }

    private TextView makeText(String text, float sizeSp, int color, boolean bold, int gravity) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        tv.setGravity(gravity);
        tv.setLineSpacing(0f, 1.15f);
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }
        return tv;
    }

    private Button makeButton(String text, boolean primary) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextSize(15f);
        button.setTextColor(primary ? cOnAccent : cAccent);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(18), dp(12), dp(18), dp(12));
        button.setStateListAnimator(null);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? cAccent : cCard);
        bg.setCornerRadius(dp(14));
        if (!primary) {
            bg.setStroke(Math.max(1, dp(1)), cStroke);
        }
        button.setBackground(bg);
        return button;
    }

    private LinearLayout makeCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cCard);
        bg.setCornerRadius(dp(20));
        bg.setStroke(Math.max(1, dp(1)), cStroke);
        card.setBackground(bg);
        card.setElevation(dp(1));
        return card;
    }

    private View buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(cBg);
        scroll.setFillViewport(true);
        if (Build.VERSION.SDK_INT >= 35) {
            // Android 15+ draws app content edge-to-edge; pad it back below the system bars.
            scroll.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                v.setPadding(0, bars.top, 0, bars.bottom);
                return insets;
            });
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(26));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(icon, iconLp);

        TextView title = makeText("Blida Keyboard", 26f, cText, true, Gravity.CENTER);
        root.addView(title, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));

        TextView subtitle = makeText("لوحة مفاتيح عربية وإنجليزية فقط — AZERTY", 14f, cSub, false, Gravity.CENTER);
        root.addView(subtitle, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 4));

        // Step 1: enable.
        LinearLayout card1 = makeCard();
        card1.addView(makeText("١. تفعيل لوحة المفاتيح", 17f, cText, true, Gravity.START));
        card1.addView(makeText("فعّل «Blida Keyboard» من إعدادات لوحة المفاتيح في النظام.",
                14f, cSub, false, Gravity.START), lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        btnEnable = makeButton("فتح إعدادات التفعيل", true);
        btnEnable.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openImeSettings();
            }
        });
        card1.addView(btnEnable, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        statusEnable = makeText("الحالة: غير مفعّلة", 13f, cBad, true, Gravity.START);
        card1.addView(statusEnable, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        root.addView(card1, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 18));

        // Step 2: select.
        LinearLayout card2 = makeCard();
        card2.addView(makeText("٢. اختيار لوحة المفاتيح", 17f, cText, true, Gravity.START));
        card2.addView(makeText("بعد التفعيل، اختر «Blida Keyboard» كلوحة المفاتيح الحالية.",
                14f, cSub, false, Gravity.START), lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));
        btnSelect = makeButton("اختيار لوحة المفاتيح", true);
        btnSelect.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                selectPrompted = true;
                showPicker();
            }
        });
        card2.addView(btnSelect, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        statusSelect = makeText("الحالة: غير مختارة", 13f, cBad, true, Gravity.START);
        card2.addView(statusSelect, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 10));
        root.addView(card2, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));

        // Test field.
        LinearLayout card3 = makeCard();
        card3.addView(makeText("جرّب الكيبورد", 17f, cText, true, Gravity.START));
        EditText test = new EditText(this);
        test.setHint("اكتب هنا…");
        test.setTextSize(16f);
        test.setTextColor(cText);
        test.setHintTextColor(cSub);
        test.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        test.setGravity(Gravity.TOP | Gravity.START);
        test.setMinHeight(dp(96));
        test.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable fieldBg = new GradientDrawable();
        fieldBg.setColor(cBg);
        fieldBg.setCornerRadius(dp(14));
        fieldBg.setStroke(Math.max(1, dp(1)), cStroke);
        test.setBackground(fieldBg);
        card3.addView(test, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        card3.addView(makeText("اسحب يمينًا أو يسارًا على زر المسافة لتحريك المؤشر، واسحب على زر الحذف لحذف كلمات.",
                12f, cSub, false, Gravity.START), lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 8));
        root.addView(card3, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));

        Button theme = makeButton(dark ? "التبديل إلى الوضع النهاري" : "التبديل إلى الوضع الليلي", false);
        theme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.setDark(MainActivity.this, !dark);
                recreate();
            }
        });
        root.addView(theme, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 6));

        TextView footer = makeText("الإصدار 1.0.0 • Java فقط • بدون تبعيات خارجية\nاللغات: العربية وEnglish فقط — لا توجد طريقة لإضافة لغات أخرى.",
                12f, cSub, false, Gravity.CENTER);
        root.addView(footer, lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 14));
        return scroll;
    }

    private String ourImeId() {
        return getPackageName() + "/" + KeyboardImeService.class.getName();
    }

    private boolean isOurImeId(String id) {
        return id != null && id.startsWith(getPackageName() + "/")
                && id.contains("KeyboardImeService");
    }

    private boolean isImeEnabled() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm == null) {
            return false;
        }
        for (InputMethodInfo info : imm.getEnabledInputMethodList()) {
            if (isOurImeId(info.getId())) {
                return true;
            }
        }
        return false;
    }

    private boolean isImeSelected() {
        String current = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
        return isOurImeId(current);
    }

    private void updateStatus() {
        boolean enabled = isImeEnabled();
        boolean selected = isImeSelected();
        statusEnable.setText(enabled ? "الحالة: مفعّلة ✓" : "الحالة: غير مفعّلة");
        statusEnable.setTextColor(enabled ? cOk : cBad);
        btnEnable.setText(enabled ? "إعدادات لوحة المفاتيح" : "فتح إعدادات التفعيل");
        statusSelect.setText(selected ? "الحالة: مختارة ✓" : "الحالة: غير مختارة");
        statusSelect.setTextColor(selected ? cOk : cBad);
        btnSelect.setText(selected ? "تغيير لوحة المفاتيح" : "اختيار لوحة المفاتيح");
        if (!enabled && !enablePrompted) {
            enablePrompted = true;
            showEnableDialog();
        } else if (enabled && !selected && !selectPrompted) {
            selectPrompted = true;
            showSelectDialog();
        }
    }

    private void showEnableDialog() {
        new AlertDialog.Builder(this)
                .setTitle("تفعيل لوحة المفاتيح")
                .setMessage("ستفتح إعدادات لوحة المفاتيح. فعّل «Blida Keyboard» ثم ارجع إلى هنا لاختياره.")
                .setPositiveButton("فتح الإعدادات", (dialog, which) -> openImeSettings())
                .setNegativeButton("لاحقًا", null)
                .show();
    }

    private void showSelectDialog() {
        new AlertDialog.Builder(this)
                .setTitle("اختيار لوحة المفاتيح")
                .setMessage("اختر «Blida Keyboard» من قائمة لوحات المفاتيح.")
                .setPositiveButton("اختيار الآن", (dialog, which) -> showPicker())
                .setNegativeButton("لاحقًا", null)
                .show();
    }

    private void openImeSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, "تعذر فتح الإعدادات", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showPicker() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm == null) {
            return;
        }
        try {
            imm.showInputMethodPicker();
        } catch (Exception e) {
            Toast.makeText(this, "تعذر فتح قائمة اختيار الكيبورد", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statusEnable != null) {
            updateStatus();
        }
    }
}
