package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import javax.mail.Address;
import javax.mail.BodyPart;
import javax.mail.FetchProfile;
import javax.mail.Folder;
import javax.mail.Message;
import javax.mail.Multipart;
import javax.mail.Session;
import javax.mail.Store;
import javax.mail.UIDFolder;
import javax.mail.internet.InternetAddress;
import javax.mail.search.ComparisonTerm;
import javax.mail.search.ReceivedDateTerm;

public final class ImapMailReader {
    public static final class Result {
        public final List<MailItem> items;
        public final String error; // null on success
        public Result(final List<MailItem> items, final String error) {
            this.items = items;
            this.error = error;
        }
    }

    private ImapMailReader() {}

    public static Result fetchRecent(final Context context) {
        final String email = GmailStore.getEmail(context);
        final String password = GmailStore.getPassword(context);
        String alias = ToolbarConfig.getLastDdgAlias(context);
        if (alias.isEmpty()) alias = GmailStore.getAlias(context);
        if (email.isEmpty() || password.isEmpty()) {
            return new Result(Collections.<MailItem>emptyList(), "Gmail غير مضبوط");
        }

        Store store = null;
        Folder folder = null;
        try {
            final Properties props = new Properties();
            props.put("mail.store.protocol", "imaps");
            props.put("mail.imaps.host", "imap.gmail.com");
            props.put("mail.imaps.port", "993");
            props.put("mail.imaps.ssl.enable", "true");
            props.put("mail.imaps.ssl.trust", "imap.gmail.com");
            props.put("mail.imaps.connectiontimeout", "10000");
            props.put("mail.imaps.timeout", "10000");

            final Session session = Session.getInstance(props);
            store = session.getStore("imaps");
            store.connect("imap.gmail.com", email, password);

            folder = store.getFolder("INBOX");
            folder.open(Folder.READ_ONLY);

            Message[] msgs;
            // last 48 hours, then filter more precisely
            final Date since = new Date(System.currentTimeMillis() - 48L * 60L * 60L * 1000L);
            try {
                msgs = folder.search(new ReceivedDateTerm(ComparisonTerm.GE, since));
            } catch (final Exception e) {
                // fallback: last 20 messages
                final int count = folder.getMessageCount();
                final int start = Math.max(1, count - 19);
                msgs = count == 0 ? new Message[0] : folder.getMessages(start, count);
            }

            final FetchProfile fp = new FetchProfile();
            fp.add(FetchProfile.Item.ENVELOPE);
            fp.add(FetchProfile.Item.FLAGS);
            fp.add("X-mailer");
            try { folder.fetch(msgs, fp); } catch (Exception ignored) {}

            final List<MailItem> out = new ArrayList<>();
            final long now = System.currentTimeMillis();
            final long maxAgeMs = 60L * 60L * 1000L; // last 60 minutes
            final String aliasLower = alias.toLowerCase(Locale.US).trim();

            // iterate newest first
            for (int i = msgs.length - 1; i >= 0 && out.size() < 20; i--) {
                final Message m = msgs[i];
                final Date received = m.getReceivedDate() != null ? m.getReceivedDate() : m.getSentDate();
                final long receivedAt = received != null ? received.getTime() : 0L;
                if (receivedAt > 0) {
                    final long age = now - receivedAt;
                    if (age < 0 || age > maxAgeMs) {
                        // skip old (but keep scanning? messages are by date; older will also be old)
                        if (age > maxAgeMs) continue;
                    }
                }

                final String from = formatFrom(m.getFrom());
                if (!matchesAliasFilter(from, m, aliasLower)) continue;

                final String subject = m.getSubject() == null ? "(بدون موضوع)" : m.getSubject();
                final String body = extractPreview(m, 20000);
                out.add(new MailItem(from, subject, body, receivedAt));

                // update last seen uid if available
                if (folder instanceof UIDFolder) {
                    try {
                        final long uid = ((UIDFolder) folder).getUID(m);
                        if (uid > 0) GmailStore.setLastSeenUid(context, uid);
                    } catch (Exception ignored) {}
                }
            }
            return new Result(out, null);
        } catch (final javax.mail.AuthenticationFailedException e) {
            return new Result(Collections.<MailItem>emptyList(), "فشل تسجيل الدخول. تأكد من بريد Gmail وكلمة مرور التطبيق (App Password) وتفعيل IMAP/2FA.");
        } catch (final Exception e) {
            final String msg = e.getMessage();
            return new Result(Collections.<MailItem>emptyList(), "تعذر الاتصال بالبريد" + (msg == null ? "" : " (" + safeErr(msg) + ")"));
        } finally {
            try { if (folder != null && folder.isOpen()) folder.close(false); } catch (Exception ignored) {}
            try { if (store != null) store.close(); } catch (Exception ignored) {}
        }
    }

    public static Result testConnection(final Context context) {
        final String email = GmailStore.getEmail(context);
        final String password = GmailStore.getPassword(context);
        if (email.isEmpty() || password.isEmpty()) {
            return new Result(Collections.<MailItem>emptyList(), "أدخل البريد وكلمة مرور التطبيق أولاً");
        }
        Store store = null;
        try {
            final Properties props = new Properties();
            props.put("mail.store.protocol", "imaps");
            props.put("mail.imaps.host", "imap.gmail.com");
            props.put("mail.imaps.port", "993");
            props.put("mail.imaps.ssl.enable", "true");
            props.put("mail.imaps.ssl.trust", "imap.gmail.com");
            props.put("mail.imaps.connectiontimeout", "10000");
            props.put("mail.imaps.timeout", "10000");
            final Session session = Session.getInstance(props);
            store = session.getStore("imaps");
            store.connect("imap.gmail.com", email, password);
            return new Result(Collections.<MailItem>emptyList(), null);
        } catch (final javax.mail.AuthenticationFailedException e) {
            return new Result(Collections.<MailItem>emptyList(), "فشل المصادقة: تحقق من App Password");
        } catch (final Exception e) {
            return new Result(Collections.<MailItem>emptyList(), "فشل الاتصال: " + safeErr(e.getMessage()));
        } finally {
            try { if (store != null) store.close(); } catch (Exception ignored) {}
        }
    }

    private static boolean matchesAliasFilter(final String from, final Message m, final String aliasLower) {
        try {
            if (aliasLower.isEmpty()) {
                return true;
            }
            final String needle = aliasLower;
            // Match exact generated alias in recipient-related headers.
            final String[] headerNames = {"To", "Delivered-To", "X-Original-To", "Envelope-To", "X-Forwarded-To", "Resent-To", "Cc"};
            for (final String hn : headerNames) {
                final String[] hdrs = m.getHeader(hn);
                if (hdrs == null) continue;
                for (final String h : hdrs) {
                    if (h != null && h.toLowerCase(Locale.US).contains(needle)) return true;
                }
            }
            // Also check Address objects for To recipients.
            try {
                final Address[] recipients = m.getRecipients(Message.RecipientType.TO);
                if (recipients != null) {
                    for (final Address a : recipients) {
                        if (a != null && a.toString().toLowerCase(Locale.US).contains(needle)) return true;
                    }
                }
            } catch (Exception ignored) {}
            // Fallback: sometimes alias appears in From route, but prefer recipient match.
            final String fromLower = from.toLowerCase(Locale.US);
            if (fromLower.contains(needle)) return true;
            return false;
        } catch (final Exception e) {
            return aliasLower.isEmpty();
        }
    }

    private static String formatFrom(final Address[] from) {
        if (from == null || from.length == 0) return "(غير معروف)";
        final Address a = from[0];
        if (a instanceof InternetAddress) {
            final InternetAddress ia = (InternetAddress) a;
            final String personal = ia.getPersonal();
            if (personal != null && !personal.trim().isEmpty()) return personal + " <" + ia.getAddress() + ">";
            return ia.getAddress();
        }
        return a.toString();
    }

    private static String extractPreview(final Message m, final int maxLen) {
        try {
            final String text = getText(m);
            if (text == null) return "";
            String t = text.replace("\r\n", "\n").replace('\r', '\n').trim();
            // collapse excessive blank lines
            t = t.replaceAll("\n{3,}", "\n\n");
            if (t.length() > maxLen) t = t.substring(0, maxLen) + "…";
            return t;
        } catch (final Exception e) {
            return "";
        }
    }

    private static String getText(final javax.mail.Part part) throws Exception {
        if (part.isMimeType("text/plain")) {
            final Object c = part.getContent();
            return c == null ? "" : c.toString();
        }
        if (part.isMimeType("text/html")) {
            final Object c = part.getContent();
            final String html = c == null ? "" : c.toString();
            return html.replaceAll("<[^>]+>", " ").replaceAll("&nbsp;", " ").replaceAll("\\s+", " ").trim();
        }
        if (part.isMimeType("multipart/*")) {
            final Multipart mp = (Multipart) part.getContent();
            String htmlFallback = null;
            for (int i = 0; i < mp.getCount(); i++) {
                final BodyPart bp = mp.getBodyPart(i);
                if (bp.isMimeType("text/plain")) {
                    final String t = getText(bp);
                    if (t != null && !t.trim().isEmpty()) return t;
                } else if (bp.isMimeType("text/html")) {
                    if (htmlFallback == null) htmlFallback = getText(bp);
                } else if (bp.isMimeType("multipart/*")) {
                    final String t = getText(bp);
                    if (t != null && !t.trim().isEmpty()) return t;
                }
            }
            return htmlFallback == null ? "" : htmlFallback;
        }
        return "";
    }

    private static String safeErr(final String msg) {
        if (msg == null) return "";
        // avoid leaking secrets; keep it short
        String s = msg.replaceAll("[A-Za-z0-9+/=]{16,}", "***");
        if (s.length() > 120) s = s.substring(0, 120);
        return s;
    }
}
