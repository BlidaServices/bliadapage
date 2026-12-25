package rkr.simplekeyboard.inputmethod.latin;

import android.app.assist.AssistStructure;
import android.os.Build;
import android.os.CancellationSignal;
import android.service.autofill.AutofillService;
import android.service.autofill.Dataset;
import android.service.autofill.FillCallback;
import android.service.autofill.FillContext;
import android.service.autofill.FillRequest;
import android.service.autofill.FillResponse;
import android.service.autofill.SaveCallback;
import android.service.autofill.SaveRequest;
import android.text.InputType;
import android.view.View;
import android.view.autofill.AutofillId;
import android.view.autofill.AutofillValue;
import android.widget.RemoteViews;

import rkr.simplekeyboard.inputmethod.R;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class BlidaAutofillService extends AutofillService {

    private static final SecureRandom RNG = new SecureRandom();
    private static android.content.Context sContext;

    @Override
    public void onFillRequest(FillRequest request, CancellationSignal cancellationSignal, FillCallback callback) {
        sContext = getApplicationContext();
        try {
            List<FillContext> contexts = request.getFillContexts();
            if (contexts == null || contexts.isEmpty()) { callback.onSuccess(null); return; }
            AssistStructure structure = contexts.get(contexts.size() - 1).getStructure();
            if (structure == null) { callback.onSuccess(null); return; }

            List<Field> fields = new ArrayList<>();
            for (int i = 0; i < structure.getWindowNodeCount(); i++) {
                collectFields(structure.getWindowNodeAt(i).getRootViewNode(), fields);
            }
            if (fields.isEmpty()) { callback.onSuccess(null); return; }

            FillResponse.Builder response = new FillResponse.Builder();

            // OTP fields: offer one dataset per stored account.
            boolean hasOtp = false;
            for (Field f : fields) { if (isOtpField(f)) { hasOtp = true; break; } }
            if (hasOtp) {
                java.util.List<OtpStore.Account> accounts = OtpStore.getAccounts(getApplicationContext());
                for (OtpStore.Account a : accounts) {
                    final String code = OtpUtils.generateTotp(a.secret, System.currentTimeMillis());
                    if (code == null) continue;
                    Dataset.Builder d = new Dataset.Builder();
                    boolean anyD = false;
                    for (Field f : fields) {
                        if (isOtpField(f)) {
                            anyD |= fillField(d, f, code, OtpUtils.displayName(a.name));
                        } else if (isPasswordField(f)) {
                            // don't fill passwords in OTP screens
                        } else {
                            // leave other fields alone
                        }
                    }
                    if (anyD) response.addDataset(d.build());
                }
                if (!accounts.isEmpty()) {
                    callback.onSuccess(response.build());
                    return;
                }
                // no accounts: fall through to normal behavior
            }

            // For email fields, offer one fresh email.
            boolean hasEmail = false;
            for (Field f : fields) { if (isEmailField(f)) { hasEmail = true; break; } }

            if (hasEmail) {
                String fresh = randomDuckAlias();
                Dataset.Builder d = new Dataset.Builder();
                boolean anyD=false;
                String sharedPasswordD=null;
                for (Field f: fields) {
                    anyD |= fillField(d, f, isEmailField(f) ? fresh : (isPasswordField(f) ? (sharedPasswordD!=null?sharedPasswordD:(sharedPasswordD=randomPassword())) : generateFor(f)));
                }
                if (anyD) response.addDataset(d.build());
                callback.onSuccess(response.build());
                return;
            }

            Dataset.Builder dataset = new Dataset.Builder();
            boolean any = false;
            String sharedPassword = null;
            for (Field f : fields) {
                String value;
                if (isPasswordField(f)) {
                    if (sharedPassword == null) sharedPassword = randomPassword();
                    value = sharedPassword;
                } else {
                    value = generateFor(f);
                }
                if (value == null) continue;
                RemoteViews rv = newPresentation(f.label, preview(value));
                dataset.setValue(f.id, AutofillValue.forText(value), rv);
                any = true;
            }
            if (!any) { callback.onSuccess(null); return; }
            response.addDataset(dataset.build());
            callback.onSuccess(response.build());
        } catch (Throwable t) {
            callback.onSuccess(null);
        }
    }

    @Override
    public void onSaveRequest(SaveRequest request, SaveCallback callback) {
        // No storage by design.
        callback.onSuccess();
    }

    private static final class Field {
        AutofillId id; String hint; int inputType; String label; String nodeHint; String nodeId;
        Field(AutofillId id, String hint, int inputType, String label, String nodeHint, String nodeId) {
            this.id=id; this.hint=hint; this.inputType=inputType; this.label=label; this.nodeHint=nodeHint; this.nodeId=nodeId;
        }
    }

    private void collectFields(AssistStructure.ViewNode node, List<Field> out) {
        if (node == null) return;
        AutofillId id = node.getAutofillId();
        String[] hints = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) hints = node.getAutofillHints();
        int inputType = node.getInputType();
        String hint = firstHint(hints);
        CharSequence nh = node.getHint();
        String nodeHint = nh == null ? "" : nh.toString().toLowerCase(Locale.ROOT);
        String nodeIdStr = "";
        try { CharSequence idEntry = node.getIdEntry(); if (idEntry != null) nodeIdStr = idEntry.toString().toLowerCase(Locale.ROOT); } catch (Throwable ignored) {}
        boolean important = (hint != null) || isRelevantInputType(inputType) || looksLikeField(node) || !nodeHint.isEmpty();
        if (id != null && important && node.getVisibility() == View.VISIBLE) {
            String label = labelFor(hint != null ? hint : (!nodeHint.isEmpty() ? nodeHint : null), inputType, node);
            out.add(new Field(id, hint, inputType, label, nodeHint, nodeIdStr));
        }
        for (int i = 0; i < node.getChildCount(); i++) collectFields(node.getChildAt(i), out);
    }

    private static String firstHint(String[] hints) {
        if (hints == null) return null;
        for (String h : hints) if (h != null && !h.trim().isEmpty()) return h.toLowerCase(Locale.ROOT);
        return null;
    }

    private static boolean isRelevantInputType(int inputType) {
        int cls = inputType & InputType.TYPE_MASK_CLASS;
        if (cls == InputType.TYPE_CLASS_TEXT) return true;
        if (cls == InputType.TYPE_CLASS_PHONE) return true;
        if (cls == InputType.TYPE_CLASS_NUMBER) return true;
        return false;
    }

    private static boolean looksLikeField(AssistStructure.ViewNode node) {
        CharSequence hint = node.getHint();
        if (hint != null && hint.length() > 0) return true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            CharSequence desc = node.getContentDescription();
            if (desc != null && desc.length() > 0) return false;
        }
        return node.getClassName() != null && node.getClassName().toString().toLowerCase(Locale.ROOT).contains("edit");
    }

    private static String labelFor(String hint, int inputType, AssistStructure.ViewNode node) {
        CharSequence nodeHint = node.getHint();
        String nodeHintStr = nodeHint == null ? "" : nodeHint.toString().toLowerCase(Locale.ROOT);
        String nodeId = "";
        try { CharSequence idEntry = node.getIdEntry(); if (idEntry != null) nodeId = idEntry.toString().toLowerCase(Locale.ROOT); } catch (Throwable ignored) {}
        if (hint != null) {
            if (hint.contains("email")) return "Email";
            if (hint.contains("username") || hint.contains("identifier") || hint.contains("login") || hint.contains("account")) {
                if (nodeHintStr.contains("phone") || nodeId.contains("phone")) return "Phone";
                return "Email";
            }
            if (hint.contains("password")) return "Password";
            if (hint.contains("phone")) return "Phone";
            if (hint.contains("name")) return "Name";
            if (hint.contains("postal") || hint.contains("address")) return "Address";
            if (hint.contains("city")) return "City";
            if (hint.contains("country")) return "Country";
        }
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        int cls = inputType & InputType.TYPE_MASK_CLASS;
        if (cls == InputType.TYPE_CLASS_PHONE) return "Phone";
        if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return "Email";
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) return "Password";
        if (variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME) return "Name";
        if (variation == InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS) return "Address";
        CharSequence h = node.getHint();
        if (h != null) return h.toString();
        return "Field";
    }

    private String generateFor(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        int inputType = f.inputType;
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        int cls = inputType & InputType.TYPE_MASK_CLASS;

        boolean emailLike = hint.contains("email") || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS
                || hint.contains("identifier") || hint.contains("login") || hint.contains("account")
                || hint.contains("email_or_phone") || hint.contains("emailorphone");
        if (emailLike) return randomEmail();
        if (hint.contains("password") || variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
            return randomPassword();
        if (hint.contains("phone") || cls == InputType.TYPE_CLASS_PHONE)
            return randomPhone();
        if (hint.contains("username")) {
            // many login forms label email as username (Google/Facebook/Quora etc.)
            return randomEmail();
        }
        if (hint.contains("name") || variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME)
            return randomName();
        if (hint.contains("postal") || hint.contains("address") || variation == InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS)
            return randomAddress();
        if (hint.contains("city")) return "Algiers";
        if (hint.contains("country")) return "Algeria";
        // Unknown text field: don't fill.
        return null;
    }

    private RemoteViews newPresentation(String label, String value) {
        RemoteViews rv = new RemoteViews(getPackageName(), R.layout.autofill_dataset_item);
        rv.setTextViewText(R.id.autofill_text, value);
        return rv;
    }

    private boolean fillField(Dataset.Builder dataset, Field f, String value) {
        if (value == null) return false;
        RemoteViews rv = newPresentation(f.label, preview(value));
        dataset.setValue(f.id, AutofillValue.forText(value), rv);
        return true;
    }

    private boolean fillField(Dataset.Builder dataset, Field f, String value, String displayLabel) {
        if (value == null) return false;
        RemoteViews rv = newPresentation(displayLabel, value);
        dataset.setValue(f.id, AutofillValue.forText(value), rv);
        return true;
    }

    private static boolean isOtpField(Field f) {
        String hint = f.hint == null ? "" : f.hint.toLowerCase(Locale.ROOT);
        String label = f.label == null ? "" : f.label.toLowerCase(Locale.ROOT);
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        // autofill hint values
        if (hint.contains("otp") || hint.contains("one_time_code") || hint.contains("onetimecode") || hint.contains("sms_otp") || hint.contains("2fa") || hint.contains("verification")) return true;
        // node hint / id
        String all = nh + " " + nid + " " + label;
        if (all.contains("otp") || all.contains("one_time") || all.contains("onetime") || all.contains("smscode") || all.contains("2fa")
                || all.contains("verification") || all.contains("verif") || all.contains("authenticator")
                || all.contains("رمز") || all.contains("كود") || all.contains("التحقق") || all.contains("توثيق")) {
            return cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_TEXT || cls == 0;
        }
        // generic "code" but only for numeric-ish/short-code contexts
        if ((nh.contains("code") || nid.contains("code")) && (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_TEXT)) return true;
        return false;
    }

    private static boolean isEmailField(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        return hint.contains("email")
                || hint.contains("identifier") || hint.contains("login") || hint.contains("account")
                || hint.contains("username")
                || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    }

    private static boolean isPasswordField(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        return hint.contains("password")
                || variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    }

    private static String preview(String v) {
        if (v == null) return "";
        return v.length() > 18 ? v.substring(0, 18) + "…" : v;
    }

    private static String randomDuckAlias() {
        return randomUsername() + "@duck.com";
    }

    private static String randomEmail() {
        try {
            String alias = ToolbarConfig.getLastDdgAlias(sContext);
            if (alias != null && !alias.isEmpty()) return alias;
        } catch (Throwable ignored) {}
        return randomUsername() + "@duck.com";
    }
    private static String randomUsername() {
        String[] a = {"user","nova","pixel","swift","cloud","delta","echo","fox"};
        String[] b = {"dz","one","pro","x","io","app","lab","dev"};
        return a[RNG.nextInt(a.length)] + b[RNG.nextInt(b.length)] + (100 + RNG.nextInt(900));
    }
    private static String randomName() {
        String[] first = {"Amine","Sara","Yacine","Nadia","Karim","Lina","Rami","Meriem"};
        String[] last = {"Benali","Haddad","Brahimi","Mansour","Ziani","Kaci"};
        return first[RNG.nextInt(first.length)] + " " + last[RNG.nextInt(last.length)];
    }
    private static String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#%*?";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 14; i++) sb.append(chars.charAt(RNG.nextInt(chars.length())));
        return sb.toString();
    }
    private static String randomPhone() {
        StringBuilder sb = new StringBuilder("07");
        for (int i = 0; i < 8; i++) sb.append(RNG.nextInt(10));
        return sb.toString();
    }
    private static String randomAddress() {
        return (10 + RNG.nextInt(200)) + " Rue " + randomName().split(" ")[1];
    }
}
