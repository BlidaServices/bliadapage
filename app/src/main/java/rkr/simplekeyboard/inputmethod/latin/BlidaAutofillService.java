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

            // Try Bitwarden vault matches for login/password/OTP contexts.
            String webDomain = extractWebDomain(structure);
            String pkg = getPackageNameSafe(structure);
            boolean hasPassword = false;
            boolean hasUser = false;
            boolean hasOtp = false;
            for (Field f : fields) {
                if (isPasswordField(f)) hasPassword = true;
                if (isEmailField(f) || isUsernameField(f)) hasUser = true;
                if (isOtpField(f)) hasOtp = true;
            }

            boolean forceOtpByDomain = isGoogleAccountsDomain(webDomain) && !hasPassword;
            if (hasOtp || (!hasPassword && !hasUser && looksLikeOtpScreen(fields)) || forceOtpByDomain) {
                java.util.List<BitwardenImport.Login> matches = BitwardenVaultStore.findMatches(getApplicationContext(), webDomain, pkg);
                if (matches != null && !matches.isEmpty()) {
                    int added = 0;
                    for (BitwardenImport.Login login : matches) {
                        if (added >= 8) break;
                        if (login.totp == null || login.totp.isEmpty()) continue;
                        String code = makeTotpCode(login.totp);
                        if (code == null) continue;
                        Dataset.Builder d = new Dataset.Builder();
                        boolean anyD = false;
                        for (Field f : fields) {
                            if (isOtpField(f) || (!hasPassword && !hasUser && looksLikeSingleCodeField(f)) || (forceOtpByDomain && isOtpCandidateField(f))) {
                                anyD |= fillField(d, f, code, labelForLogin(login));
                            }
                        }
                        if (anyD) { response.addDataset(d.build()); added++; }
                    }
                    if (added > 0) {
                        callback.onSuccess(response.build());
                        return;
                    }
                }
            }

            if (hasPassword || hasUser) {
                java.util.List<BitwardenImport.Login> matches = BitwardenVaultStore.findMatches(getApplicationContext(), webDomain, pkg);
                if (matches != null && !matches.isEmpty()) {
                    int added = 0;
                    for (BitwardenImport.Login login : matches) {
                        if (added >= 8) break;
                        Dataset.Builder d = new Dataset.Builder();
                        boolean anyD = false;
                        // collect roles
                        java.util.List<Field> pwdFields = new java.util.ArrayList<>();
                        java.util.List<Field> userFields = new java.util.ArrayList<>();
                        for (Field f : fields) {
                            if (isOtpField(f)) continue;
                            boolean pwd = isPasswordField(f);
                            boolean user = !pwd && (isEmailField(f) || isUsernameField(f) || looksLikeUsernameField(f));
                            if (pwd) pwdFields.add(f);
                            else if (user) userFields.add(f);
                        }
                        // fallback: one unknown text field + password field => unknown is username
                        if (userFields.isEmpty() && !pwdFields.isEmpty()) {
                            for (Field f : fields) {
                                if (isOtpField(f) || isPasswordField(f)) continue;
                                if (isTextLikeField(f)) { userFields.add(f); break; }
                            }
                        }
                        // fallback: one unknown text field and no password field classified but only 1 field => username
                        if (userFields.isEmpty() && pwdFields.isEmpty()) {
                            for (Field f : fields) {
                                if (isOtpField(f)) continue;
                                if (isTextLikeField(f)) { userFields.add(f); break; }
                            }
                        }
                        for (Field f : pwdFields) {
                            if (login.password != null && !login.password.isEmpty()) anyD |= fillField(d, f, login.password, labelForLogin(login));
                        }
                        for (Field f : userFields) {
                            if (login.username != null && !login.username.isEmpty()) anyD |= fillField(d, f, login.username, labelForLogin(login));
                        }
                        if (anyD) { response.addDataset(d.build()); added++; }
                    }
                    if (added > 0) {
                        callback.onSuccess(response.build());
                        return;
                    }
                }
            }

            // For email fields, offer one fresh email.
            boolean hasEmail = false;
            for (Field f : fields) { if (isEmailField(f)) { hasEmail = true; break; } }

            if (hasEmail) {
                String alias = generateDdgAliasNow(); // real new alias
                if (alias == null || alias.isEmpty()) {
                    try { alias = ToolbarConfig.getLastDdgAlias(getApplicationContext()); } catch (Throwable ignored) {}
                }
                if (alias == null || alias.isEmpty()) {
                    alias = randomDuckAlias(); // fallback only when no real alias exists
                }
                Dataset.Builder d = new Dataset.Builder();
                boolean anyD=false;
                String sharedPasswordD=null;
                for (Field f: fields) {
                    anyD |= fillField(d, f, isEmailField(f) ? alias : (isPasswordField(f) ? (sharedPasswordD!=null?sharedPasswordD:(sharedPasswordD=randomPassword())) : generateFor(f)));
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
                any |= fillField(dataset, f, value);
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
        try {
            java.util.List<FillContext> contexts = request.getFillContexts();
            if (contexts == null || contexts.isEmpty()) { callback.onSuccess(); return; }
            AssistStructure structure = contexts.get(contexts.size() - 1).getStructure();
            if (structure == null) { callback.onSuccess(); return; }

            java.util.List<Field> fields = new java.util.ArrayList<>();
            for (int i = 0; i < structure.getWindowNodeCount(); i++) {
                collectFields(structure.getWindowNodeAt(i).getRootViewNode(), fields);
            }
            String username = "";
            String password = "";
            for (Field f : fields) {
                String val = f.value == null ? "" : f.value.trim();
                if (val.isEmpty()) continue;
                if (isPasswordField(f) && password.isEmpty()) password = val;
                else if ((isEmailField(f) || isUsernameField(f)) && username.isEmpty()) username = val;
            }
            if (username.isEmpty() && password.isEmpty()) { callback.onSuccess(); return; }
            String webDomain = extractWebDomain(structure);
            String pkg = getPackageNameSafe(structure);
            String uri = !webDomain.isEmpty() ? ("https://" + webDomain) : pkg;
            String name = !webDomain.isEmpty() ? webDomain : pkg;
            BitwardenImport.Login login = new BitwardenImport.Login(name, username, password, uri, "");
            BitwardenVaultStore.upsertLogin(getApplicationContext(), login);
            callback.onSuccess();
        } catch (Throwable t) {
            callback.onSuccess();
        }
    }

    private static final class Field {
        AutofillId id; String hint; int inputType; String label; String nodeHint; String nodeId; String value;
        Field(AutofillId id, String hint, int inputType, String label, String nodeHint, String nodeId, String value) {
            this.id=id; this.hint=hint; this.inputType=inputType; this.label=label; this.nodeHint=nodeHint; this.nodeId=nodeId; this.value=value;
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
        String htmlAuto = htmlAutocomplete(node);
        if (hint == null && htmlAuto != null) hint = htmlAuto;
        else if (hint != null && htmlAuto != null && !hint.contains(htmlAuto)) hint = hint + " " + htmlAuto;
        boolean important = (hint != null) || isRelevantInputType(inputType) || looksLikeField(node) || !nodeHint.isEmpty();
        if (id != null && important && node.getVisibility() == View.VISIBLE) {
            String label = labelFor(hint != null ? hint : (!nodeHint.isEmpty() ? nodeHint : null), inputType, node);
            String value = null;
            try {
                AutofillValue av = node.getAutofillValue();
                if (av != null && av.isText()) {
                    CharSequence cs = av.getTextValue();
                    if (cs != null) value = cs.toString();
                }
            } catch (Throwable ignored) {}
            out.add(new Field(id, hint, inputType, label, nodeHint, nodeIdStr, value));
        }
        for (int i = 0; i < node.getChildCount(); i++) collectFields(node.getChildAt(i), out);
    }

    private static String htmlAutocomplete(AssistStructure.ViewNode node) {
        try {
            android.view.ViewStructure.HtmlInfo html = node.getHtmlInfo();
            if (html == null) return null;
            java.util.List<android.util.Pair<String, String>> attrs = html.getAttributes();
            if (attrs == null) return null;
            for (android.util.Pair<String, String> a : attrs) {
                if (a == null) continue;
                String k = a.first == null ? "" : a.first.toLowerCase(Locale.ROOT);
                String v = a.second == null ? "" : a.second.toLowerCase(Locale.ROOT);
                if (k.equals("autocomplete") || k.equals("name") || k.equals("type")) {
                    if (v.contains("current-password") || v.equals("password")) return "password";
                    if (v.contains("new-password")) return "password";
                    if (v.contains("username")) return "username";
                    if (v.contains("email")) return "email";
                    if (v.contains("one-time-code") || v.contains("otp")) return "one_time_code";
                    if (v.contains("tel")) return "phone";
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String firstHint(String[] hints) {
        if (hints == null) return null;
        StringBuilder sb = new StringBuilder();
        for (String h : hints) {
            if (h == null || h.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(h.toLowerCase(Locale.ROOT));
        }
        return sb.length() == 0 ? null : sb.toString();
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

    private RemoteViews newPresentation(String display) {
        RemoteViews rv = new RemoteViews(getPackageName(), R.layout.autofill_dataset_item);
        rv.setTextViewText(R.id.autofill_text, display == null ? "" : display);
        return rv;
    }

    private boolean fillField(Dataset.Builder dataset, Field f, String value) {
        if (value == null) return false;
        String display = isPasswordField(f) ? "••••••••" : preview(value);
        RemoteViews rv = newPresentation(display);
        dataset.setValue(f.id, AutofillValue.forText(value), rv);
        return true;
    }

    private boolean fillField(Dataset.Builder dataset, Field f, String value, String displayLabel) {
        if (value == null) return false;
        String display;
        boolean codeLike = isOtpField(f) || looksLikeSingleCodeField(f) || isOtpCandidateField(f)
                || (value.matches("\\d{4,8}"));
        if (isPasswordField(f)) {
            display = (displayLabel == null || displayLabel.isEmpty() ? "Account" : displayLabel) + "  ••••••";
        } else if (codeLike) {
            String label = (displayLabel == null || displayLabel.isEmpty()) ? "Account" : displayLabel;
            display = label + " : " + preview(value);
        } else {
            // show value directly (email/username is self-explanatory)
            display = preview(value);
        }
        RemoteViews rv = newPresentation(display);
        dataset.setValue(f.id, AutofillValue.forText(value), rv);
        return true;
    }


    private static boolean isEmailField(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        String all = hint + " " + nh + " " + nid;
        return all.contains("email") || all.contains("e-mail")
                || all.contains("identifier") || all.contains("login") || all.contains("account")
                || all.contains("username")
                || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS;
    }

    private static boolean isOtpField(Field f) {
        String hint = f.hint == null ? "" : f.hint.toLowerCase(Locale.ROOT);
        String label = f.label == null ? "" : f.label.toLowerCase(Locale.ROOT);
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        String all = hint + " " + label + " " + nh + " " + nid;
        if (hint.contains("otp") || hint.contains("one_time_code") || hint.contains("onetimecode") || hint.contains("sms_otp") || hint.contains("2fa") || hint.contains("totp")) return true;
        if (all.contains("otp") || all.contains("totp") || all.contains("one_time") || all.contains("onetime") || all.contains("2fa")
                || all.contains("verification") || all.contains("verif") || all.contains("authenticator")
                || all.contains("رمز") || all.contains("كود") || all.contains("التحقق") || all.contains("توثيق")
                || all.contains("code") || all.contains("pin")) {
            // avoid normal password/username fields
            boolean looksPassword = all.contains("password") || all.contains("passcode_field");
            if (!looksPassword) return true;
        }
        return false;
    }

    private static String makeTotpCode(String totp) {
        try {
            if (totp == null) return null;
            String t = totp.trim();
            if (t.isEmpty()) return null;
            // Bitwarden may store raw base32 secret or otpauth:// URI
            if (t.toLowerCase(Locale.ROOT).startsWith("otpauth://")) {
                android.net.Uri uri = android.net.Uri.parse(t);
                String secret = uri.getQueryParameter("secret");
                if (secret == null || secret.isEmpty()) return null;
                String digitsStr = uri.getQueryParameter("digits");
                String periodStr = uri.getQueryParameter("period");
                int digits = digitsStr == null ? 6 : Integer.parseInt(digitsStr);
                int period = periodStr == null ? 30 : Integer.parseInt(periodStr);
                return OtpUtils.generateTotp(secret, System.currentTimeMillis(), period, digits);
            }
            // raw secret
            return OtpUtils.generateTotp(t, System.currentTimeMillis());
        } catch (Throwable e) {
            return null;
        }
    }

    private static boolean looksLikeOtpScreen(java.util.List<Field> fields) {
        int count = 0;
        for (Field f : fields) {
            if (looksLikeSingleCodeField(f)) count++;
        }
        return count >= 1 && count <= 2;
    }

    private static boolean isGoogleAccountsDomain(String webDomain) {
        if (webDomain == null) return false;
        String d = webDomain.toLowerCase(Locale.ROOT).trim();
        return d.equals("accounts.google.com") || d.endsWith(".google.com") || d.equals("google.com")
                || d.equals("github.com") || d.endsWith(".github.com");
    }

    private static boolean isOtpCandidateField(Field f) {
        if (f == null) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        if (cls != InputType.TYPE_CLASS_NUMBER && cls != InputType.TYPE_CLASS_TEXT && cls != 0) return false;
        String all = ((f.hint == null ? "" : f.hint) + " " + (f.nodeHint == null ? "" : f.nodeHint) + " " + (f.nodeId == null ? "" : f.nodeId) + " " + (f.label == null ? "" : f.label)).toLowerCase(Locale.ROOT);
        if (all.contains("password") || all.contains("search") || all.contains("email") || all.contains("username")) return false;
        return true;
    }

    private static boolean isTextLikeField(Field f) {
        if (f == null) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        return cls == InputType.TYPE_CLASS_TEXT || cls == 0;
    }

    private static boolean looksLikeUsernameField(Field f) {
        if (f == null) return false;
        String all = ((f.hint == null ? "" : f.hint) + " " + (f.nodeHint == null ? "" : f.nodeHint) + " " + (f.nodeId == null ? "" : f.nodeId)).toLowerCase(Locale.ROOT);
        return all.contains("user") || all.contains("login") || all.contains("email") || all.contains("account") || all.contains("identifier");
    }

    private static boolean looksLikeSingleCodeField(Field f) {
        if (f == null) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        if (cls != InputType.TYPE_CLASS_NUMBER && cls != InputType.TYPE_CLASS_TEXT && cls != 0) return false;
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        String hint = f.hint == null ? "" : f.hint;
        String all = hint + " " + nh + " " + nid + " " + (f.label == null ? "" : f.label.toLowerCase(Locale.ROOT));
        // exclude obvious non-otp
        if (all.contains("password") || all.contains("email") || all.contains("user") || all.contains("search") || all.contains("phone")) return false;
        // generic code-ish field on a page with matched account
        return cls == InputType.TYPE_CLASS_NUMBER || all.contains("code") || all.contains("otp") || all.contains("totp") || all.contains("pin") || all.contains("digit");
    }

    private static boolean isPasswordField(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        String all = hint + " " + nh + " " + nid;
        return all.contains("password") || all.contains("passwort")
                || variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    }

    private static String preview(String v) {
        if (v == null) return "";
        return v.length() > 18 ? v.substring(0, 18) + "…" : v;
    }

    private String generateDdgAliasNow() {
        try {
            final String token = ToolbarConfig.getDdgToken(getApplicationContext());
            if (token == null || token.isEmpty()) return null;
            final java.net.URL url = new java.net.URL("https://quack.duckduckgo.com/api/email/addresses");
            final java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(7000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36");
            conn.setDoOutput(true);
            conn.setFixedLengthStreamingMode(0);
            conn.getOutputStream().close();
            final int code = conn.getResponseCode();
            final java.io.InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            final java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
            if (is != null) {
                final byte[] buf = new byte[1024];
                int n; while ((n = is.read(buf)) > 0) baos.write(buf, 0, n); is.close();
            }
            conn.disconnect();
            if (code >= 200 && code < 300) {
                final org.json.JSONObject obj = new org.json.JSONObject(baos.toString("UTF-8"));
                final String addr = obj.optString("address", "");
                if (!addr.isEmpty()) {
                    final String email = addr.contains("@") ? addr : (addr + "@duck.com");
                    try { ToolbarConfig.setLastDdgAlias(getApplicationContext(), email); } catch (Throwable ignored) {}
                    try { GmailStore.setAlias(getApplicationContext(), email); } catch (Throwable ignored) {}
                    return email;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String labelForLogin(BitwardenImport.Login login) {
        String n = login.name == null ? "" : login.name.trim();
        if ("null".equalsIgnoreCase(n)) n = "";
        String u = login.username == null ? "" : login.username.trim();
        if ("null".equalsIgnoreCase(u)) u = "";
        if (!n.isEmpty()) return n;
        if (!u.isEmpty()) return u;
        String uri = login.uri == null ? "" : login.uri.trim();
        if ("null".equalsIgnoreCase(uri)) uri = "";
        if (!uri.isEmpty()) {
            String dom = uri.replace("https://","").replace("http://","").replace("www.","");
            if (dom.contains("/")) dom = dom.substring(0, dom.indexOf('/'));
            if (!dom.isEmpty()) return dom;
        }
        return "Account";
    }

    private static boolean isUsernameField(Field f) {
        String hint = f.hint == null ? "" : f.hint;
        String nh = f.nodeHint == null ? "" : f.nodeHint;
        String nid = f.nodeId == null ? "" : f.nodeId;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        return hint.contains("username") || nh.contains("username") || nid.contains("username")
                || nh.contains("login") || nid.contains("login")
                || variation == InputType.TYPE_TEXT_VARIATION_PERSON_NAME
                || variation == InputType.TYPE_TEXT_VARIATION_NORMAL && (nh.contains("user") || nid.contains("user"));
    }

    private static String extractWebDomain(AssistStructure structure) {
        try {
            for (int i = 0; i < structure.getWindowNodeCount(); i++) {
                String d = extractWebDomain(structure.getWindowNodeAt(i).getRootViewNode());
                if (d != null && !d.isEmpty()) return d;
            }
        } catch (Throwable ignored) {}
        return "";
    }

    private static String extractWebDomain(AssistStructure.ViewNode node) {
        if (node == null) return "";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                String d = node.getWebDomain();
                if (d != null && !d.isEmpty()) return d;
            }
        } catch (Throwable ignored) {}
        for (int i = 0; i < node.getChildCount(); i++) {
            String d = extractWebDomain(node.getChildAt(i));
            if (d != null && !d.isEmpty()) return d;
        }
        return "";
    }

    private static String getPackageNameSafe(AssistStructure structure) {
        try {
            android.content.ComponentName cn = structure.getActivityComponent();
            if (cn != null && cn.getPackageName() != null) return cn.getPackageName();
        } catch (Throwable ignored) {}
        return "";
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
