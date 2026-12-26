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

            // Classify fields by their role (password / user / OTP).
            String webDomain = extractWebDomain(structure);
            String pkg = getPackageNameSafe(structure);

            List<Field> pwdFields = new ArrayList<>();
            List<Field> userFields = new ArrayList<>();
            partitionLoginFields(fields, pwdFields, userFields);

            boolean hasPassword = !pwdFields.isEmpty();
            boolean hasUser = !userFields.isEmpty();
            boolean hasExplicitOtp = false;
            int codeLikeCount = 0;
            for (Field f : fields) {
                if (isOtpField(f)) hasExplicitOtp = true;
                if (looksLikeSingleCodeField(f)) codeLikeCount++;
            }
            boolean otpOnlyScreen = !hasPassword && !hasUser && codeLikeCount >= 1 && codeLikeCount <= 2;
            boolean forcedOtpDomain = isGoogleAccountsDomain(webDomain) && !hasPassword && !hasUser;
            boolean otpRoute = (hasExplicitOtp || otpOnlyScreen || forcedOtpDomain) && !hasPassword;

            List<BitwardenImport.Login> matches = BitwardenVaultStore.findMatches(getApplicationContext(), webDomain, pkg);
            final String dbgFields = describeFields(fields, pwdFields, userFields);
            debugFill(webDomain, pkg, dbgFields, "start hasPassword=" + hasPassword + " hasUser=" + hasUser
                    + " explicitOtp=" + hasExplicitOtp + " otpOnly=" + otpOnlyScreen + " forcedOtp=" + forcedOtpDomain
                    + " matches=" + (matches == null ? 0 : matches.size()), 0);

            if (otpRoute && matches != null && !matches.isEmpty()) {
                int added = 0;
                for (BitwardenImport.Login login : matches) {
                    if (added >= 8) break;
                    if (login.totp == null || login.totp.isEmpty()) continue;
                    String code = makeTotpCode(login.totp);
                    if (code == null) continue;
                    Dataset.Builder d = new Dataset.Builder();
                    boolean anyOtp = false;
                    for (Field f : fields) {
                        boolean otpTarget = isOtpField(f)
                                || (otpOnlyScreen && looksLikeSingleCodeField(f))
                                || (forcedOtpDomain && isOtpCandidateField(f));
                        if (otpTarget) {
                            anyOtp |= fillField(d, f, code, labelForLogin(login));
                        } else if (hasUser && userFields.contains(f)
                                && login.username != null && !login.username.isEmpty()) {
                            fillField(d, f, login.username, labelForLogin(login));
                        }
                    }
                    if (anyOtp) { response.addDataset(d.build()); added++; }
                }
                if (added > 0) {
                    debugFill(webDomain, pkg, dbgFields, "branch=otp", added);
                    callback.onSuccess(response.build());
                    return;
                }
            }

            if ((hasPassword || hasUser) && matches != null && !matches.isEmpty()) {
                int added = 0;
                for (BitwardenImport.Login login : matches) {
                    if (added >= 8) break;
                    Dataset.Builder d = new Dataset.Builder();
                    boolean anyD = false;
                    for (Field f : pwdFields) {
                        if (login.password != null && !login.password.isEmpty()) {
                            anyD |= fillField(d, f, login.password, labelForLogin(login));
                        }
                    }
                    for (Field f : userFields) {
                        if (login.username != null && !login.username.isEmpty()) {
                            anyD |= fillField(d, f, login.username, labelForLogin(login));
                        }
                    }
                    // Also offer the TOTP for an explicit OTP field on the same login screen.
                    if (hasExplicitOtp && login.totp != null && !login.totp.isEmpty()) {
                        String code = makeTotpCode(login.totp);
                        if (code != null) {
                            for (Field f : fields) {
                                if (isOtpField(f)) {
                                    anyD |= fillField(d, f, code, labelForLogin(login));
                                }
                            }
                        }
                    }
                    if (anyD) { response.addDataset(d.build()); added++; }
                }
                if (added > 0) {
                    debugFill(webDomain, pkg, dbgFields, "branch=login", added);
                    callback.onSuccess(response.build());
                    return;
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
                    if (isOtpField(f)) continue;
                    String value;
                    if (isEmailField(f)) {
                        value = alias;
                    } else if (isPasswordField(f)) {
                        if (sharedPasswordD == null) sharedPasswordD = randomPassword();
                        value = sharedPasswordD;
                    } else {
                        value = generateFor(f);
                    }
                    anyD |= fillField(d, f, value);
                }
                if (anyD) response.addDataset(d.build());
                debugFill(webDomain, pkg, dbgFields, "branch=email", anyD ? 1 : 0);
                callback.onSuccess(response.build());
                return;
            }

            Dataset.Builder dataset = new Dataset.Builder();
            boolean any = false;
            String sharedPassword = null;
            for (Field f : fields) {
                if (isOtpField(f)) continue;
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
            if (!any) { debugFill(webDomain, pkg, dbgFields, "branch=none", 0); callback.onSuccess(null); return; }
            response.addDataset(dataset.build());
            debugFill(webDomain, pkg, dbgFields, "branch=generic", 1);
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
                if (isOtpField(f)) continue;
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
        String nodeHint = normalizeId(nh);
        String nodeIdStr = "";
        try { nodeIdStr = normalizeId(node.getIdEntry()); } catch (Throwable ignored) {}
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

    private static String normalizeId(CharSequence raw) {
        if (raw == null) return "";
        String src = raw.toString();
        StringBuilder out = new StringBuilder(src.length() + 8);
        for (int i = 0; i < src.length(); i++) {
            char c = src.charAt(i);
            if (i > 0 && Character.isUpperCase(c) && !Character.isUpperCase(src.charAt(i - 1))) {
                out.append(' ');
            }
            if (c == ':' || c == '/' || c == '-' || c == '.' || c == '_' || c == '#') {
                out.append(' ');
            } else {
                out.append(Character.toLowerCase(c));
            }
        }
        return out.toString().trim();
    }

    private static String htmlAutocomplete(AssistStructure.ViewNode node) {
        try {
            android.view.ViewStructure.HtmlInfo html = node.getHtmlInfo();
            if (html == null) return null;
            java.util.List<android.util.Pair<String, String>> attrs = html.getAttributes();
            if (attrs == null) return null;
            StringBuilder ac = new StringBuilder();
            StringBuilder type = new StringBuilder();
            StringBuilder nm = new StringBuilder();
            for (android.util.Pair<String, String> a : attrs) {
                if (a == null) continue;
                String k = a.first == null ? "" : a.first.toLowerCase(Locale.ROOT);
                String v = a.second == null ? "" : a.second.toLowerCase(Locale.ROOT);
                if (k.equals("autocomplete")) {
                    ac.append(' ').append(v);
                } else if (k.equals("type")) {
                    type.append(' ').append(v);
                } else if (k.equals("name") || k.equals("id")) {
                    nm.append(' ').append(normalizeId(a.second));
                }
            }
            String acs = ac.toString();
            String tys = type.toString();
            String nms = nm.toString();
            if (tys.contains("password")) return "password";
            if (acs.contains("one-time-code") || acs.contains("one time code")) return "one_time_code";
            // type=tel/email/number is more trustworthy than a stray autocomplete attribute.
            if (hasToken(tys, "tel")) return "phone";
            if (tys.contains("email")) return "email";
            if (hasToken(tys, "number")) return "number";
            if (hasToken(nms, "password") || nms.contains("password") || hasToken(nms, "passwd") || hasToken(nms, "pwd")) return "password";
            if (acs.contains("new-password") || acs.contains("new password")) {
                // Many sites put autocomplete="new-password" on username/phone fields
                // to disable autofill. Keep it as a weak token; role logic decides.
                if (!tys.contains("number") && !tys.contains("search") && !tys.contains("url")) return "new_password";
            }
            if (acs.contains("current-password") || acs.contains("password")) {
                if (!tys.contains("number") && !tys.contains("search") && !tys.contains("url")) return "current_password";
            }
            if (acs.contains("email")) return "email";
            if (acs.contains("username")) return "username";
            if (acs.contains("tel")) return "phone";
            if (hasToken(nms, "otp") || hasToken(nms, "totp") || hasToken(nms, "onetimecode") || hasToken(nms, "2fa")) return "one_time_code";
            if (hasToken(nms, "email") || hasToken(nms, "mail") || hasToken(nms, "emailaddress")) return "email";
            if (hasToken(nms, "username") || hasToken(nms, "userid") || hasToken(nms, "login") || hasToken(nms, "identifier") || hasToken(nms, "account")) return "username";
            if (hasToken(nms, "phone") || hasToken(nms, "mobile") || hasToken(nms, "tel")) return "phone";
        } catch (Throwable ignored) {}
        return null;
    }

    private static String low(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private static boolean hasToken(String s, String token) {
        if (s == null || token == null || token.isEmpty()) return false;
        int from = 0;
        while (true) {
            int i = s.indexOf(token, from);
            if (i < 0) return false;
            boolean left = i == 0 || !Character.isLetterOrDigit(s.charAt(i - 1));
            int end = i + token.length();
            boolean right = end >= s.length() || !Character.isLetterOrDigit(s.charAt(end));
            if (left && right) return true;
            from = i + 1;
        }
    }

    private static boolean containsAny(String s, String... needles) {
        if (s == null) return false;
        for (String n : needles) {
            if (n != null && !n.isEmpty() && s.contains(n)) return true;
        }
        return false;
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
            if (hint.contains("phone") || hasToken(hint, "tel")) return "Phone";
            if (hint.contains("password")) return "Password";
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
        if (isOtpField(f)) return null;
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


    private static String describeFields(List<Field> fields, List<Field> pwd, List<Field> user) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            Field f = fields.get(i);
            sb.append("  [").append(i).append("] hint=").append(f.hint)
                    .append(" nodeHint=").append(f.nodeHint)
                    .append(" nodeId=").append(f.nodeId)
                    .append(" label=").append(f.label)
                    .append(" inputType=0x").append(Integer.toHexString(f.inputType))
                    .append(" pwd=").append(pwd.contains(f))
                    .append(" user=").append(user.contains(f))
                    .append(" otp=").append(isOtpField(f))
                    .append(" phone=").append(isPhoneField(f))
                    .append(" num=").append(isNumericField(f))
                    .append(" codeLike=").append(looksLikeSingleCodeField(f))
                    .append("\n");
        }
        return sb.toString();
    }

    private static void debugFill(String webDomain, String pkg, String fieldsDesc, String branch, int datasets) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("time=").append(System.currentTimeMillis()).append("\n");
            sb.append("domain=").append(webDomain).append(" pkg=").append(pkg).append("\n");
            sb.append(branch).append(" datasets=").append(datasets).append("\n");
            sb.append(fieldsDesc);
            java.io.File dir = new java.io.File("/storage/emulated/0/Download/keyboard");
            if (!dir.exists()) dir.mkdirs();
            java.io.FileOutputStream fos = new java.io.FileOutputStream(new java.io.File(dir, "autofill_debug.txt"));
            fos.write(sb.toString().getBytes("UTF-8"));
            fos.close();
        } catch (Throwable ignored) {}
    }

    private static boolean isEmailField(Field f) {
        if (f == null) return false;
        if (isPasswordField(f) || isOtpField(f) || isPhoneField(f)) return false;
        return hasStrongUserSignal(f);
    }

    private static boolean hasHardPasswordSignal(Field f) {
        if (f == null) return false;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD) return true;
        String hint = low(f.hint);
        boolean weakNew = hint.contains("new_password") || hint.contains("newpassword")
                || hint.contains("new-password") || hint.contains("new password");
        boolean weakCurrent = hint.contains("current_password") || hint.contains("currentpassword")
                || hint.contains("current-password") || hint.contains("current password");
        String hintStripped = hint.replace("new_password", "").replace("newpassword", "")
                .replace("new-password", "").replace("new password", "")
                .replace("current_password", "").replace("currentpassword", "")
                .replace("current-password", "").replace("current password", "");
        if (hintStripped.contains("password") || hintStripped.contains("passwd") || hintStripped.contains("passcode")
                || containsAny(hintStripped, "كلمة المرور", "كلمة السر", "الرقم السري", "باسورد")) return true;
        String ids = low(f.nodeHint) + " " + low(f.nodeId);
        if (ids.contains("password") || ids.contains("passwd") || ids.contains("passcode")
                || containsAny(ids, "كلمة المرور", "كلمة السر", "الرقم السري", "باسورد")) return true;
        if (hasToken(ids, "pwd") || hasToken(ids, "pass")) return true;
        // autocomplete=new-password/current-password alone is a weak signal:
        // ignore it on phone/email/username shaped fields (used by sites to block autofill).
        if (weakNew || weakCurrent) {
            int inputClass = f.inputType & InputType.TYPE_MASK_CLASS;
            // Numeric / phone fields are often usernames (CCP, account number...)
            // that just carry autocomplete="new-password" to block autofill.
            if (inputClass == InputType.TYPE_CLASS_PHONE || inputClass == InputType.TYPE_CLASS_NUMBER) return false;
            if (hasStrongUserSignal(f) || isPhoneField(f) || hasToken(low(f.hint), "number")) return false;
            return true;
        }
        return false;
    }

    private static boolean isVisiblePasswordVariation(Field f) {
        return (f.inputType & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
    }

    private static boolean hasStrongUserSignal(Field f) {
        if (f == null) return false;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return true;
        String hint = low(f.hint);
        if (hint.contains("username") || hint.contains("email") || hint.contains("emailaddress")
                || hint.contains("identifier") || hint.contains("login")
                || containsAny(hint, "البريد", "الايميل", "الإيميل", "ايميل", "المستخدم", "اسم المستخدم",
                        "ccp", "compte", "numero", "numéro", "matricule", "identifiant")) return true;
        String ids = low(f.nodeHint) + " " + low(f.nodeId);
        if (ids.contains("username") || ids.contains("email") || ids.contains("identifier")
                || ids.contains("login") || ids.contains("account")
                || containsAny(ids, "البريد", "الايميل", "الإيميل", "ايميل", "المستخدم", "اسم المستخدم",
                        "ccp", "compte", "numero", "numéro", "matricule", "identifiant")) return true;
        String[] toks = {"username", "email", "mail", "user", "login", "identifier", "account"};
        for (String t : toks) {
            if (hasToken(ids, t)) return true;
        }
        return false;
    }

    private static boolean isPhoneField(Field f) {
        if (f == null) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        if (cls == InputType.TYPE_CLASS_PHONE) return true;
        String hint = low(f.hint);
        if (hint.contains("phone") || hint.contains("telephone") || hasToken(hint, "tel") || hint.contains("mobile")) return true;
        String ids = low(f.nodeHint) + " " + low(f.nodeId);
        return hasToken(ids, "phone") || hasToken(ids, "telephone") || hasToken(ids, "mobile")
                || hasToken(ids, "tel") || hasToken(ids, "cellphone") || ids.contains("phonenumber");
    }

    private static boolean isPasswordField(Field f) {
        if (f == null) return false;
        if (hasHardPasswordSignal(f)) return true;
        // Some apps use textVisiblePassword for username/email fields to disable
        // suggestions. Only treat it as a password when there is no user signal.
        return isVisiblePasswordVariation(f) && !hasStrongUserSignal(f) && !isOtpField(f);
    }

    private static boolean isOtpField(Field f) {
        if (f == null) return false;
        String hint = low(f.hint);
        String label = low(f.label);
        String ids = low(f.nodeHint) + " " + low(f.nodeId);
        String combined = ids + " " + label;

        // Explicit OTP / one-time-code hints (autofill hints or HTML autocomplete).
        if (hint.contains("otp") || hint.contains("one_time_code") || hint.contains("onetimecode")
                || hint.contains("one-time-code") || hint.contains("smsotp") || hint.contains("sms_otp")
                || hint.contains("totp") || hint.contains("2fa") || hint.contains("mfa")
                || hint.contains("twofactor") || hint.contains("two_factor")) return true;

        if (hasHardPasswordSignal(f)) return false;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return false;
        if ((f.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_PHONE) return false;

        // "code" / "pin" words that are not OTP.
        if (containsAny(combined, "zip", "postal", "postcode", "country", "promo", "coupon",
                "invite", "referral", "currency", "color", "colour", "barcode", "language",
                "airport", "area code", "areacode", "dial", "phone", "mobile", "telephone")) return false;
        if (hasToken(combined, "area") || hasToken(combined, "tel")) return false;

        boolean arabicOtp = containsAny(combined, "رمز", "كود", "توثيق", "التحقق") || containsAny(combined, "تحقق");
        boolean codeToken = hasToken(ids, "code") || hasToken(ids, "codes") || hasToken(label, "code")
                || hasToken(ids, "pin") || hasToken(label, "pin")
                || containsAny(ids, "verificationcode", "verifycode", "verifcode", "securitycode",
                        "authcode", "smscode", "emailcode", "onetimecode");
        boolean otpWord = containsAny(ids, "otp", "totp", "one_time", "onetime", "onetimecode",
                "2fa", "mfa", "twofactor", "two_factor", "authenticator")
                || codeToken || arabicOtp;
        if (!otpWord) return false;

        // A strong user/email field is not OTP unless its id/hint explicitly says code/otp.
        if (hasStrongUserSignal(f) && !containsAny(ids, "code", "otp", "totp", "pin", "verification", "verify", "verif", "token", "auth") && !arabicOtp) {
            return false;
        }
        return true;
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
        if (isPasswordField(f) || hasStrongUserSignal(f) || isPhoneField(f) || isOtpField(f)) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        if (cls != InputType.TYPE_CLASS_NUMBER && cls != InputType.TYPE_CLASS_TEXT && cls != 0) return false;
        int variation = f.inputType & InputType.TYPE_MASK_VARIATION;
        if (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) return false;
        String all = low(f.hint) + " " + low(f.nodeHint) + " " + low(f.nodeId) + " " + low(f.label);
        if (containsAny(all, "search", "query", "find", "email", "user", "login", "account", "identifier")) return false;
        return true;
    }

    private static boolean isTextLikeField(Field f) {
        if (f == null) return false;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        return cls == InputType.TYPE_CLASS_TEXT || cls == 0;
    }

    private static boolean isNumericField(Field f) {
        if (f == null) return false;
        return (f.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER;
    }

    private static boolean looksLikeUsernameField(Field f) {
        if (f == null) return false;
        if (isPasswordField(f) || isOtpField(f) || isPhoneField(f)) return false;
        return hasStrongUserSignal(f);
    }

    private static boolean looksLikeSingleCodeField(Field f) {
        if (f == null) return false;
        if (hasHardPasswordSignal(f)) return false;
        if (hasStrongUserSignal(f) || isPhoneField(f)) return false;
        if (isOtpField(f)) return true;
        int cls = f.inputType & InputType.TYPE_MASK_CLASS;
        if (cls != InputType.TYPE_CLASS_NUMBER && cls != InputType.TYPE_CLASS_TEXT && cls != 0) return false;
        String all = low(f.hint) + " " + low(f.nodeHint) + " " + low(f.nodeId) + " " + low(f.label);
        if (containsAny(all, "password", "email", "user", "search", "phone", "mobile", "tel",
                "zip", "postal", "country", "area", "promo", "coupon", "invite", "referral",
                "age", "price", "amount", "quantity", "card", "cvv", "cvc", "expiry", "birth", "date")) return false;
        return cls == InputType.TYPE_CLASS_NUMBER;
    }

    private static boolean isUsernameField(Field f) {
        if (f == null) return false;
        if (isPasswordField(f) || isOtpField(f) || isPhoneField(f)) return false;
        return hasStrongUserSignal(f);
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


    private static void partitionLoginFields(List<Field> fields, List<Field> pwdOut, List<Field> userOut) {
        List<Field> fallbackCandidates = new ArrayList<>();
        List<Field> phoneOrNumeric = new ArrayList<>();
        for (Field f : fields) {
            if (isOtpField(f)) continue;
            if (isPasswordField(f)) { pwdOut.add(f); continue; }
            if (isEmailField(f) || isUsernameField(f)) { userOut.add(f); continue; }
            if (isPhoneField(f) || isNumericField(f)) phoneOrNumeric.add(f);
            if (isTextLikeField(f) || isPhoneField(f) || isNumericField(f)) fallbackCandidates.add(f);
        }
        // Usernames are often phone numbers / account numbers presented as a
        // numeric or tel field just before the password (e.g. CCP login).
        // Fill those too whenever a password field exists.
        if (!pwdOut.isEmpty()) {
            int firstPwdIdx = fields.indexOf(pwdOut.get(0));
            for (Field f : phoneOrNumeric) {
                int idx = fields.indexOf(f);
                if (idx >= 0 && idx < firstPwdIdx && !userOut.contains(f)) userOut.add(f);
            }
        }
        // If we still found no classified username/email field, treat the closest
        // text/phone/number field before the password as the username.
        if (userOut.isEmpty() && !pwdOut.isEmpty()) {
            int firstPwdIdx = fields.indexOf(pwdOut.get(0));
            Field before = null;
            for (Field f : fallbackCandidates) {
                if (fields.indexOf(f) < firstPwdIdx) { before = f; break; }
            }
            Field best = before != null ? before : (fallbackCandidates.isEmpty() ? null : fallbackCandidates.get(0));
            if (best != null) userOut.add(best);
        }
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
