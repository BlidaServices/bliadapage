package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;

import rkr.simplekeyboard.inputmethod.R;
import rkr.simplekeyboard.inputmethod.latin.BitwardenImport;
import rkr.simplekeyboard.inputmethod.latin.BitwardenVaultStore;

public class BitwardenImportActivity extends Activity {
    private static final int REQ_PICK = 1001;
    private TextView mStatus;
    private Uri mPickedUri;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(16);
        root.setPadding(p, p, p, p);

        TextView title = new TextView(this);
        title.setText("Bitwarden Vault (local)");
        title.setTextSize(20);
        root.addView(title);

        mStatus = new TextView(this);
        mStatus.setPadding(0, dp(12), 0, dp(12));
        root.addView(mStatus);

        android.widget.Button pick = new android.widget.Button(this);
        pick.setText("Import Bitwarden JSON");
        pick.setOnClickListener(v -> pickFile());
        root.addView(pick);

        android.widget.Button clear = new android.widget.Button(this);
        clear.setText("Clear imported vault");
        clear.setOnClickListener(v -> confirmClear());
        root.addView(clear);

        TextView note = new TextView(this);
        note.setPadding(0, dp(16), 0, 0);
        note.setText("Imports a Bitwarden password-protected encrypted JSON export. Data is decrypted with your export password and stored encrypted locally on this device (no sync).");
        root.addView(note);

        setContentView(root);
        refreshStatus();
    }

    private void refreshStatus() {
        int count = BitwardenVaultStore.getCount(this);
        int totp = 0;
        StringBuilder sample = new StringBuilder();
        try {
            java.util.List<rkr.simplekeyboard.inputmethod.latin.BitwardenImport.Login> all = BitwardenVaultStore.getLogins(this);
            int shown = 0;
            StringBuilder dbg = new StringBuilder();
            for (rkr.simplekeyboard.inputmethod.latin.BitwardenImport.Login l : all) {
                if (l.totp != null && !l.totp.trim().isEmpty()) {
                    totp++;
                    if (shown < 5) {
                        sample.append("\n[TOTP] ").append(l.name).append(" | ").append(l.username).append(" | ").append(l.uri);
                    }
                    shown++;
                }
                dbg.append("NAME=").append(l.name).append("\nUSER=").append(l.username).append("\nURI=").append(l.uri).append("\nTOTP=").append(l.totp == null || l.totp.trim().isEmpty() ? "" : "YES").append("\n---\n");
            }
            try {
                java.io.File dir = new java.io.File("/storage/emulated/0/Download/keyboard");
                if (!dir.exists()) dir.mkdirs();
                java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(dir, "bw_debug.txt"));
                fos.write(dbg.toString().getBytes("UTF-8"));
                fos.close();
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        mStatus.setText(count > 0 ? ("Imported logins: " + count + "\nWith TOTP: " + totp + "\nStored encrypted locally." + sample.toString()) : "No vault imported.");
    }

    private void pickFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        String[] mimes = {"application/json", "text/json", "application/octet-stream", "*/*"};
        i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        startActivityForResult(i, REQ_PICK);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK && resultCode == RESULT_OK && data != null) {
            mPickedUri = data.getData();
            if (mPickedUri != null) askPasswordAndImport();
        }
    }

    private void askPasswordAndImport() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Export password");
        new AlertDialog.Builder(this)
                .setTitle("Bitwarden export password")
                .setMessage("Enter the password used when exporting the Bitwarden encrypted JSON.")
                .setView(input)
                .setPositiveButton("Import", (d, w) -> doImport(input.getText() == null ? "" : input.getText().toString()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void doImport(final String password) {
        if (password.isEmpty()) { Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show(); return; }
        final Uri uri = mPickedUri;
        Toast.makeText(this, "Importing...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File tmp = copyToTemp(uri);
                final List<BitwardenImport.Login> logins = BitwardenImport.importFromFile(tmp, password);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                BitwardenVaultStore.saveLogins(getApplicationContext(), logins);
                runOnUiThread(() -> {
                    Toast.makeText(this, "Imported " + logins.size() + " logins", Toast.LENGTH_LONG).show();
                    refreshStatus();
                });
            } catch (final Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Import failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private File copyToTemp(Uri uri) throws Exception {
        File f = new File(getCacheDir(), "bw_import.json");
        InputStream is = getContentResolver().openInputStream(uri);
        if (is == null) throw new IllegalArgumentException("Cannot open file");
        try {
            FileOutputStream os = new FileOutputStream(f);
            try {
                byte[] buf = new byte[8192]; int n;
                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
            } finally { os.close(); }
        } finally { is.close(); }
        return f;
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Clear vault")
                .setMessage("Remove all imported Bitwarden logins from this device?")
                .setPositiveButton("Clear", (d, w) -> { BitwardenVaultStore.clear(getApplicationContext()); refreshStatus(); })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
