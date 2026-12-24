package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.OtpStore;
import rkr.simplekeyboard.inputmethod.latin.OtpUtils;

public final class OtpAccountsActivity extends Activity {
    private static final int REQ_IMPORT = 1001;
    private LinearLayout mList;

    @Override
    protected void onCreate(final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final ScrollView scroll = new ScrollView(this);
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        final TextView title = new TextView(this);
        title.setText(R.string.toolbar_otp_title);
        title.setTextSize(20);
        root.addView(title);

        mList = new LinearLayout(this);
        mList.setOrientation(LinearLayout.VERTICAL);
        root.addView(mList);

        final Button addBtn = new Button(this);
        addBtn.setText(R.string.toolbar_otp_add);
        addBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { showAddDialog(); }
        });
        root.addView(addBtn, lpTop(12));

        final Button importBtn = new Button(this);
        importBtn.setText(R.string.toolbar_otp_import);
        importBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(final View v) { openImport(); }
        });
        root.addView(importBtn, lpTop(8));

        final TextView hint = new TextView(this);
        hint.setText(R.string.toolbar_otp_import_hint);
        hint.setPadding(0, dp(8), 0, 0);
        root.addView(hint);

        scroll.addView(root);
        setContentView(scroll);
        render();
    }

    private void render() {
        mList.removeAllViews();
        final List<OtpStore.Account> accounts = OtpStore.getAccounts(this);
        if (accounts.isEmpty()) {
            final TextView empty = new TextView(this);
            empty.setText(R.string.toolbar_otp_empty);
            empty.setPadding(0, dp(12), 0, dp(12));
            mList.addView(empty);
            return;
        }
        for (int i = 0; i < accounts.size(); i++) {
            final int index = i;
            final OtpStore.Account a = accounts.get(i);
            final LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(56));
            row.setPadding(0, dp(6), 0, dp(6));

            final android.widget.ImageView icon = new android.widget.ImageView(this);
            icon.setImageResource(rkr.simplekeyboard.inputmethod.latin.OtpIcons.resolve(this, a.name));
            final android.graphics.drawable.GradientDrawable badge = new android.graphics.drawable.GradientDrawable();
            badge.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            badge.setColor(0x22888888);
            icon.setBackground(badge);
            icon.setPadding(dp(8), dp(8), dp(8), dp(8));
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            row.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42)));

            final TextView name = new TextView(this);
            name.setText(OtpUtils.displayName(a.name));
            name.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16);
            final LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            nlp.setMarginStart(dp(14));
            name.setLayoutParams(nlp);
            row.addView(name);

            final Button del = new Button(this);
            del.setText(R.string.toolbar_otp_manage);
            del.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(final View v) {
                    OtpStore.deleteAccount(OtpAccountsActivity.this, index);
                    Toast.makeText(OtpAccountsActivity.this, R.string.toolbar_otp_deleted, Toast.LENGTH_SHORT).show();
                    render();
                }
            });
            row.addView(del, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            mList.addView(row);
        }
    }

    private void showAddDialog() {
        final LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        container.setPadding(pad, dp(8), pad, 0);
        final EditText nameInput = new EditText(this);
        nameInput.setHint(R.string.toolbar_otp_name);
        container.addView(nameInput);
        final EditText secretInput = new EditText(this);
        secretInput.setHint(R.string.toolbar_otp_secret);
        secretInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        container.addView(secretInput);

        new AlertDialog.Builder(this)
                .setTitle(R.string.toolbar_otp_add)
                .setView(container)
                .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
                    @Override public void onClick(final DialogInterface dialog, final int which) {
                        final String name = nameInput.getText().toString().trim();
                        final String secret = secretInput.getText().toString().trim().replace(" ", "");
                        if (name.isEmpty() || secret.isEmpty()) return;
                        final String code = OtpUtils.generateTotp(secret, System.currentTimeMillis());
                        if (code == null) {
                            Toast.makeText(OtpAccountsActivity.this, R.string.toolbar_otp_invalid, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        OtpStore.addAccount(OtpAccountsActivity.this, name, secret);
                        Toast.makeText(OtpAccountsActivity.this, R.string.toolbar_otp_added, Toast.LENGTH_SHORT).show();
                        render();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void openImport() {
        final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        final String[] mimes = {"application/json", "text/plain", "text/*", "application/*"};
        intent.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        try {
            startActivityForResult(intent, REQ_IMPORT);
        } catch (final Exception e) {
            final Intent i2 = new Intent(Intent.ACTION_GET_CONTENT);
            i2.addCategory(Intent.CATEGORY_OPENABLE);
            i2.setType("*/*");
            try {
                startActivityForResult(Intent.createChooser(i2, getString(R.string.toolbar_otp_import)), REQ_IMPORT);
            } catch (final Exception e2) {
                Toast.makeText(this, R.string.toolbar_otp_import_failed, Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_IMPORT || resultCode != RESULT_OK || data == null) return;
        final Uri uri = data.getData();
        if (uri == null) return;
        try {
            final String content = readText(uri);
            final int count = importFromText(content);
            if (count > 0) {
                Toast.makeText(this, getString(R.string.toolbar_otp_imported, count), Toast.LENGTH_SHORT).show();
                render();
            } else {
                Toast.makeText(this, R.string.toolbar_otp_import_none, Toast.LENGTH_LONG).show();
            }
        } catch (final Exception e) {
            Toast.makeText(this, R.string.toolbar_otp_import_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private String readText(final Uri uri) throws Exception {
        final InputStream is = getContentResolver().openInputStream(uri);
        if (is == null) return "";
        try {
            final BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
            final StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } finally {
            try { is.close(); } catch (Exception ignored) {}
        }
    }

    private int importFromText(final String text) {
        if (text == null) return 0;
        final String trimmed = text.trim();
        int count = 0;

        // Try JSON formats
        try {
            if (trimmed.startsWith("{")) {
                final JSONObject root = new JSONObject(trimmed);
                count += importFromJson(root);
                if (count > 0) return count;
            } else if (trimmed.startsWith("[")) {
                final JSONArray arr = new JSONArray(trimmed);
                count += importFromJsonArray(arr);
                if (count > 0) return count;
            }
        } catch (final Exception ignored) {
        }

        // otpauth:// lines or URIs in text
        count += importOtpauthLines(trimmed);
        return count;
    }

    private int importFromJson(final JSONObject root) {
        int count = 0;
        // Ente Auth plain: {encryptedData:null, services:[...]} or codes
        if (root.has("services")) {
            count += importEnteServices(root.optJSONArray("services"));
        }
        if (root.has("codes")) {
            count += importEnteServices(root.optJSONArray("codes"));
        }
        // Aegis: {db:{entries:[...]}}
        final JSONObject db = root.optJSONObject("db");
        if (db != null && db.has("entries")) {
            count += importAegisEntries(db.optJSONArray("entries"));
        }
        // Bitwarden: {items:[{login:{totp:"..."},name:"..."}]}
        if (root.has("items")) {
            count += importBitwardenItems(root.optJSONArray("items"));
        }
        // Proton Authenticator: {entries:[{content:{uri:"otpauth://",name:"..."}}]}
        if (root.has("entries")) {
            count += importProtonEntries(root.optJSONArray("entries"));
        }
        // Generic accounts array
        if (count == 0 && root.has("accounts")) {
            count += importGenericAccounts(root.optJSONArray("accounts"));
        }
        return count;
    }

    private int importFromJsonArray(final JSONArray arr) {
        int count = 0;
        if (arr == null) return 0;
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            // generic {name,secret} or {issuer,secret}
            final String secret = firstNonEmpty(o, "secret", "totpSecret", "key");
            final String name = firstNonEmpty(o, "name", "label", "issuer", "account");
            if (!secret.isEmpty() && isValidSecret(secret)) {
                OtpStore.addAccount(this, name.isEmpty() ? ("Account " + (i + 1)) : name, secret);
                count++;
            } else {
                final String uri = firstNonEmpty(o, "uri", "otpAuthUri", "otpauth");
                if (uri.startsWith("otpauth://")) count += importOtpauthUri(uri);
            }
        }
        return count;
    }

    private int importEnteServices(final JSONArray arr) {
        int count = 0;
        if (arr == null) return 0;
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final String secret = firstNonEmpty(o, "secret", "code", "key");
            final String issuer = firstNonEmpty(o, "issuer", "name");
            final String name = firstNonEmpty(o, "name", "account", "email");
            final String label = !issuer.isEmpty() && !name.isEmpty() && !issuer.equals(name)
                    ? issuer + " (" + name + ")" : (!name.isEmpty() ? name : issuer);
            if (!secret.isEmpty() && isValidSecret(secret)) {
                OtpStore.addAccount(this, label.isEmpty() ? ("Account " + (i + 1)) : label, secret);
                count++;
            } else {
                final String uri = firstNonEmpty(o, "uri", "otpAuthUri");
                if (uri.startsWith("otpauth://")) count += importOtpauthUri(uri);
            }
        }
        return count;
    }

    private int importAegisEntries(final JSONArray arr) {
        int count = 0;
        if (arr == null) return 0;
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final String type = o.optString("type", "totp");
            if (!"totp".equalsIgnoreCase(type)) continue;
            final JSONObject info = o.optJSONObject("info");
            final String secret = info != null ? info.optString("secret", "") : "";
            final String issuer = o.optString("issuer", "");
            final String name = o.optString("name", "");
            final String label = !issuer.isEmpty() ? (issuer + (name.isEmpty() ? "" : " (" + name + ")")) : name;
            if (!secret.isEmpty() && isValidSecret(secret)) {
                OtpStore.addAccount(this, label.isEmpty() ? ("Account " + (i + 1)) : label, secret);
                count++;
            }
        }
        return count;
    }

    private int importBitwardenItems(final JSONArray arr) {
        int count = 0;
        if (arr == null) return 0;
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final JSONObject login = o.optJSONObject("login");
            if (login == null) continue;
            final String totp = login.optString("totp", "").trim();
            final String name = o.optString("name", "Account");
            if (totp.startsWith("otpauth://")) {
                count += importOtpauthUri(totp);
            } else if (!totp.isEmpty() && isValidSecret(totp)) {
                OtpStore.addAccount(this, name, totp);
                count++;
            }
        }
        return count;
    }

    private int importProtonEntries(final JSONArray arr) {
        int count = 0;
        if (arr == null) return 0;
        for (int i = 0; i < arr.length(); i++) {
            final JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            final JSONObject content = o.optJSONObject("content");
            if (content == null) continue;
            final String uri = content.optString("uri", "");
            final String name = content.optString("name", "Account");
            if (uri.startsWith("otpauth://")) {
                count += importOtpauthUri(uri);
            } else {
                final String secret = content.optString("secret", "");
                if (!secret.isEmpty() && isValidSecret(secret)) {
                    OtpStore.addAccount(this, name, secret);
                    count++;
                }
            }
        }
        return count;
    }

    private int importGenericAccounts(final JSONArray arr) {
        return importFromJsonArray(arr);
    }

    private int importOtpauthLines(final String text) {
        int count = 0;
        final String[] lines = text.split("\\r?\\n");
        for (final String raw : lines) {
            final String line = raw.trim();
            if (line.startsWith("otpauth://")) {
                count += importOtpauthUri(line);
            } else if (line.startsWith("otpauth-migration://")) {
                // Not supported without protobuf parser; skip.
            }
        }
        // also try to find otpauth:// inside text
        if (count == 0) {
            int idx = 0;
            while (true) {
                final int start = text.indexOf("otpauth://", idx);
                if (start < 0) break;
                int end = text.length();
                for (int i = start; i < text.length(); i++) {
                    final char c = text.charAt(i);
                    if (Character.isWhitespace(c) || c == '"' || c == '\'' || c == '<') { end = i; break; }
                }
                count += importOtpauthUri(text.substring(start, end));
                idx = end;
            }
        }
        return count;
    }

    private int importOtpauthUri(final String uriStr) {
        try {
            final Uri uri = Uri.parse(uriStr);
            final String type = uri.getHost(); // totp/hotp
            if (!"totp".equalsIgnoreCase(type)) return 0;
            final String secret = uri.getQueryParameter("secret");
            if (secret == null || !isValidSecret(secret)) return 0;
            String label = uri.getPath();
            if (label == null) label = "";
            if (label.startsWith("/")) label = label.substring(1);
            try { label = Uri.decode(label); } catch (Exception ignored) {}
            final String issuer = uri.getQueryParameter("issuer");
            if ((label.isEmpty() || !label.contains(":")) && issuer != null && !issuer.isEmpty()) {
                label = issuer + (label.isEmpty() ? "" : " (" + label + ")");
            }
            if (label.isEmpty()) label = "Account";
            OtpStore.addAccount(this, label, secret);
            return 1;
        } catch (final Exception e) {
            return 0;
        }
    }

    private static boolean isValidSecret(final String secret) {
        if (secret == null) return false;
        final String s = secret.trim().replace(" ", "");
        if (s.isEmpty()) return false;
        return OtpUtils.generateTotp(s, System.currentTimeMillis()) != null;
    }

    private static String firstNonEmpty(final JSONObject o, final String... keys) {
        for (final String k : keys) {
            final String v = o.optString(k, "").trim();
            if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) return v;
        }
        return "";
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
