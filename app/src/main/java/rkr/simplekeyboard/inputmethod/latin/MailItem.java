package rkr.simplekeyboard.inputmethod.latin;

public final class MailItem {
    public final String from;
    public final String subject;
    public final String bodyPreview;
    public final long receivedAt;

    public MailItem(final String from, final String subject, final String bodyPreview, final long receivedAt) {
        this.from = from;
        this.subject = subject;
        this.bodyPreview = bodyPreview;
        this.receivedAt = receivedAt;
    }
}
