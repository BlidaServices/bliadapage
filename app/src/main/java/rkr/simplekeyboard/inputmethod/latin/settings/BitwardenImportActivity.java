package rkr.simplekeyboard.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import rkr.simplekeyboard.inputmethod.latin.BitwardenImport;
import rkr.simplekeyboard.inputmethod.latin.BitwardenVaultStore;

public class BitwardenImportActivity extends Activity {
    private static final int REQ_PICK = 1001;
    private TextView mStatus;
    private ListView mList;
    private final List<BitwardenImport.Login> mItems = new ArrayList<>();
    private ArrayAdapter<String> mAdapter;
    private final List<String> mRows = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12);
        root.setPadding(p, p, p, p);

        TextView title = new TextView(this);
        title.setText("Vault (Bitwarden / Local)");
        title.setTextSize(20);
        root.addView(title);

        mStatus = new TextView(this);
        mStatus.setPadding(0, dp(8), 0, dp(8));
        root.addView(mStatus);

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(buttons);

        Button add = new Button(this); add.setText("Add");
        Button imp = new Button(this); imp.setText("Import JSON");
        Button clear = new Button(this); clear.setText("Clear");
        buttons.addView(add, new LinearLayout.LayoutParams(0, -2, 1f));
        buttons.addView(imp, new LinearLayout.LayoutParams(0, -2, 1f));
        buttons.addView(clear, new LinearLayout.LayoutParams(0, -2, 1f));

        add.setOnClickListener(v -> showEditDialog(-1, null));
        imp.setOnClickListener(v -> pickFile());
        clear.setOnClickListener(v -> confirmClear());

        mList = new ListView(this);
        mAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, mRows);
        mList.setAdapter(mAdapter);
        mList.setOnItemClickListener((parent, view, position, id) -> showEditDialog(position, mItems.get(position)));
        mList.setOnItemLongClickListener((parent, view, position, id) -> { confirmDelete(position); return true; });
        root.addView(mList, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
        refresh();
    }

    private void refresh() {
        mItems.clear();
        mRows.clear();
        List<BitwardenImport.Login> all = BitwardenVaultStore.getLogins(this);
        mItems.addAll(all);
        int totp = 0;
        for (BitwardenImport.Login l : all) {
            String name = safe(l.name);
            String user = safe(l.username);
            String uri = safe(l.uri);
            boolean hasTotp = l.totp != null && !l.totp.trim().isEmpty() && !"null".equalsIgnoreCase(l.totp.trim());
            if (hasTotp) totp++;
            String label = !name.isEmpty() ? name : (!user.isEmpty() ? user : uri);
            if (label.isEmpty()) label = "Account";
            StringBuilder row = new StringBuilder();
            row.append(label);
            if (!user.isEmpty() && !user.equals(label)) row.append("\n").append(user);
            if (!uri.isEmpty()) row.append("\n").append(uri);
            row.append("\npass: ").append(l.password == null || l.password.isEmpty() ? "-" : "••••••");
            row.append("   totp: ").append(hasTotp ? "yes" : "-");
            mRows.add(row.toString());
        }
        mStatus.setText("Entries: " + all.size() + " | TOTP: " + totp + "\nTap to edit, long-press to delete.");
        mAdapter.notifyDataSetChanged();
        writeDebug(all);
    }

    private void writeDebug(List<BitwardenImport.Login> all) {
        try {
            StringBuilder dbg = new StringBuilder();
            for (BitwardenImport.Login l : all) {
                dbg.append("NAME=").append(l.name).append("\nUSER=").append(l.username).append("\nURI=").append(l.uri)
                        .append("\nTOTP=").append(l.totp == null || l.totp.trim().isEmpty() ? "" : "YES").append("\n---\n");
            }
            java.io.File dir = new java.io.File("/storage/emulated/0/Download/keyboard");
            if (!dir.exists()) dir.mkdirs();
            FileOutputStream fos = new FileOutputStream(new java.io.File(dir, "bw_debug.txt"));
            fos.write(dbg.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {}
    }

    private void showEditDialog(final int index, final BitwardenImport.Login existing) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = dp(12); box.setPadding(p, p, p, p);
        final EditText name = mk(box, "Name", existing == null ? "" : safe(existing.name));
        final EditText user = mk(box, "Username / Email", existing == null ? "" : safe(existing.username));
        final EditText pass = mk(box, "Password", existing == null ? "" : safe(existing.password));
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        final android.widget.CheckBox showPass = new android.widget.CheckBox(this);
        showPass.setText("Show password");
        showPass.setOnCheckedChangeListener((b, checked) -> {
            int sel = pass.getSelectionEnd();
            pass.setInputType(InputType.TYPE_CLASS_TEXT | (checked ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD : InputType.TYPE_TEXT_VARIATION_PASSWORD));
            pass.setSelection(Math.max(0, Math.min(sel, pass.getText() == null ? 0 : pass.getText().length())));
        });
        box.addView(showPass);
        final EditText uri = mk(box, "URI (https://... or package)", existing == null ? "" : safe(existing.uri));
        final EditText totp = mk(box, "TOTP secret (optional)", existing == null ? "" : safe(existing.totp));
        new AlertDialog.Builder(this)
                .setTitle(index < 0 ? "Add entry" : "Edit entry")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    try {
                        BitwardenImport.Login login = new BitwardenImport.Login(
                                s(name), s(user), s(pass), s(uri), s(totp));
                        if (index < 0) {
                            java.util.List<BitwardenImport.Login> all = new ArrayList<>(BitwardenVaultStore.getLogins(this));
                            all.add(0, login);
                            BitwardenVaultStore.saveLogins(this, all);
                        } else {
                            BitwardenVaultStore.updateLogin(this, index, login);
                        }
                        refresh();
                    } catch (Exception e) {
                        Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText mk(LinearLayout box, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        box.addView(e);
        return e;
    }

    private String s(EditText e) { return e.getText() == null ? "" : e.getText().toString().trim(); }
    private String safe(String v) { return v == null || "null".equalsIgnoreCase(v.trim()) ? "" : v.trim(); }

    private void confirmDelete(final int index) {
        new AlertDialog.Builder(this)
                .setTitle("Delete")
                .setMessage("Delete this entry?")
                .setPositiveButton("Delete", (d, w) -> {
                    try { BitwardenVaultStore.deleteLogin(this, index); refresh(); }
                    catch (Exception e) { Toast.makeText(this, "Failed", Toast.LENGTH_SHORT).show(); }
                })
                .setNegativeButton("Cancel", null)
                .show();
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
            Uri uri = data.getData();
            if (uri != null) askPasswordAndImport(uri);
        }
    }

    private void askPasswordAndImport(final Uri uri) {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("Export password");
        new AlertDialog.Builder(this)
                .setTitle("Bitwarden export password")
                .setMessage("Enter the password used when exporting the Bitwarden encrypted JSON.")
                .setView(input)
                .setPositiveButton("Import", (d, w) -> doImport(uri, input.getText() == null ? "" : input.getText().toString()))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void doImport(final Uri uri, final String password) {
        if (password.isEmpty()) { Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show(); return; }
        Toast.makeText(this, "Importing...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File tmp = copyToTemp(uri);
                final List<BitwardenImport.Login> logins = BitwardenImport.importFromFile(tmp, password);
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                // merge with existing? user asked to rely on bitwarden; import replaces
                BitwardenVaultStore.saveLogins(getApplicationContext(), logins);
                runOnUiThread(() -> { Toast.makeText(this, "Imported " + logins.size() + " logins", Toast.LENGTH_LONG).show(); refresh(); });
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
            try { byte[] buf = new byte[8192]; int n; while ((n = is.read(buf)) > 0) os.write(buf, 0, n); }
            finally { os.close(); }
        } finally { is.close(); }
        return f;
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle("Clear vault")
                .setMessage("Remove all saved entries from this device?")
                .setPositiveButton("Clear", (d, w) -> { BitwardenVaultStore.clear(getApplicationContext()); refresh(); })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
