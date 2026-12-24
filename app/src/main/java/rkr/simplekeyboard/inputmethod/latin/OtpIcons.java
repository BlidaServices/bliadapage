package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;

import rkr.simplekeyboard.inputmethod.R;

/** Maps OTP account names/issuers to bundled official service icons. */
public final class OtpIcons {
    private static final String[] KEYS = { "youtube", "gmail", "google", "github", "gitlab", "bitbucket", "facebook", "whatsapp", "telegram", "instagram", "threads", "twitter", "discord", "microsoft", "outlook", "hotmail", "xbox", "live.com", "icloud", "apple", "amazon", "aws", "netflix", "tiktok", "snapchat", "linkedin", "dropbox", "steam", "epic", "reddit", "twitch", "spotify", "protonmail", "protonvpn", "proton", "binance", "paypal", "signal", "zoom", "notion", "cloudflare", "digitalocean", "namecheap", "godaddy", "playstation", "nvidia", "rockstar", "ubisoft", "riot", "battle", "airbnb", "aliexpress", "alibaba", "booking", "uber", "deliveroo", "glovo", "payoneer", "wise", "revolut", "stripe", "shopify", "kaspersky" };
    private static final int[] ICONS = { R.drawable.ic_otp_youtube, R.drawable.ic_otp_gmail, R.drawable.ic_otp_google, R.drawable.ic_otp_github, R.drawable.ic_otp_gitlab, R.drawable.ic_otp_bitbucket, R.drawable.ic_otp_facebook, R.drawable.ic_otp_whatsapp, R.drawable.ic_otp_telegram, R.drawable.ic_otp_instagram, R.drawable.ic_otp_threads, R.drawable.ic_otp_x, R.drawable.ic_otp_discord, R.drawable.ic_otp_microsoft, R.drawable.ic_otp_microsoft, R.drawable.ic_otp_microsoft, R.drawable.ic_otp_microsoft, R.drawable.ic_otp_microsoft, R.drawable.ic_otp_icloud, R.drawable.ic_otp_apple, R.drawable.ic_otp_amazon, R.drawable.ic_otp_amazon, R.drawable.ic_otp_netflix, R.drawable.ic_otp_tiktok, R.drawable.ic_otp_snapchat, R.drawable.ic_otp_linkedin, R.drawable.ic_otp_dropbox, R.drawable.ic_otp_steam, R.drawable.ic_otp_epicgames, R.drawable.ic_otp_reddit, R.drawable.ic_otp_twitch, R.drawable.ic_otp_spotify, R.drawable.ic_otp_protonmail, R.drawable.ic_otp_protonvpn, R.drawable.ic_otp_proton, R.drawable.ic_otp_binance, R.drawable.ic_otp_paypal, R.drawable.ic_otp_signal, R.drawable.ic_otp_zoom, R.drawable.ic_otp_notion, R.drawable.ic_otp_cloudflare, R.drawable.ic_otp_digitalocean, R.drawable.ic_otp_namecheap, R.drawable.ic_otp_godaddy, R.drawable.ic_otp_playstation, R.drawable.ic_otp_nvidia, R.drawable.ic_otp_rockstargames, R.drawable.ic_otp_ubisoft, R.drawable.ic_otp_riotgames, R.drawable.ic_otp_battledotnet, R.drawable.ic_otp_airbnb, R.drawable.ic_otp_aliexpress, R.drawable.ic_otp_alibabadotcom, R.drawable.ic_otp_bookingdotcom, R.drawable.ic_otp_uber, R.drawable.ic_otp_deliveroo, R.drawable.ic_otp_glovo, R.drawable.ic_otp_payoneer, R.drawable.ic_otp_wise, R.drawable.ic_otp_revolut, R.drawable.ic_otp_stripe, R.drawable.ic_otp_shopify, R.drawable.ic_otp_kaspersky };

    private OtpIcons() {}

    public static int resolve(final Context context, final String name) {
        if (name == null) return R.drawable.ic_otp_default;
        final String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.equals("x") || n.startsWith("x ") || n.startsWith("x(") || n.contains(" x ") || n.endsWith("(x)")) {
            return R.drawable.ic_otp_x;
        }
        if (n.equals("ea") || n.startsWith("ea ") || n.startsWith("ea(") || n.contains("electronic arts")) {
            return R.drawable.ic_otp_ea;
        }
        if (n.equals("aws") || n.startsWith("aws ") || n.contains("(aws")) {
            return R.drawable.ic_otp_amazon;
        }
        for (int i = 0; i < KEYS.length; i++) {
            if (n.contains(KEYS[i])) return ICONS[i];
        }
        return R.drawable.ic_otp_default;
    }
}
