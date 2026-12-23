package rkr.simplekeyboard.inputmethod.latin;

public final class TextStyle {
    private TextStyle() {}

    public static final String NORMAL = "normal";
    public static volatile String sCurrentStyle = "normal";
    public static final String BOLD = "bold";
    public static final String ITALIC = "italic";
    public static final String BOLD_ITALIC = "bold_italic";
    public static final String SCRIPT = "script";
    public static final String MONOSPACE = "monospace";
    public static final String SANS = "sans";
    public static final String SANS_BOLD = "sans_bold";
    public static final String DOUBLE = "double";

    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";

    private static final String[] BOLD_U = {"𝐀","𝐁","𝐂","𝐃","𝐄","𝐅","𝐆","𝐇","𝐈","𝐉","𝐊","𝐋","𝐌","𝐍","𝐎","𝐏","𝐐","𝐑","𝐒","𝐓","𝐔","𝐕","𝐖","𝐗","𝐘","𝐙"};
    private static final String[] BOLD_L = {"𝐚","𝐛","𝐜","𝐝","𝐞","𝐟","𝐠","𝐡","𝐢","𝐣","𝐤","𝐥","𝐦","𝐧","𝐨","𝐩","𝐪","𝐫","𝐬","𝐭","𝐮","𝐯","𝐰","𝐱","𝐲","𝐳"};
    private static final String[] ITALIC_U = {"𝐴","𝐵","𝐶","𝐷","𝐸","𝐹","𝐺","𝐻","𝐼","𝐽","𝐾","𝐿","𝑀","𝑁","𝑂","𝑃","𝑄","𝑅","𝑆","𝑇","𝑈","𝑉","𝑊","𝑋","𝑌","𝑍"};
    private static final String[] ITALIC_L = {"𝑎","𝑏","𝑐","𝑑","𝑒","𝑓","𝑔","ℎ","𝑖","𝑗","𝑘","𝑙","𝑚","𝑛","𝑜","𝑝","𝑞","𝑟","𝑠","𝑡","𝑢","𝑣","𝑤","𝑥","𝑦","𝑧"};
    private static final String[] BOLD_ITALIC_U = {"𝑨","𝑩","𝑪","𝑫","𝑬","𝑭","𝑮","𝑯","𝑰","𝑱","𝑲","𝑳","𝑴","𝑵","𝑶","𝑷","𝑸","𝑹","𝑺","𝑻","𝑼","𝑽","𝑾","𝑿","𝒀","𝒁"};
    private static final String[] BOLD_ITALIC_L = {"𝒂","𝒃","𝒄","𝒅","𝒆","𝒇","𝒈","𝒉","𝒊","𝒋","𝒌","𝒍","𝒎","𝒏","𝒐","𝒑","𝒒","𝒓","𝒔","𝒕","𝒖","𝒗","𝒘","𝒙","𝒚","𝒛"};
    private static final String[] SCRIPT_U = {"𝒜","ℬ","𝒞","𝒟","ℰ","ℱ","𝒢","ℋ","ℐ","𝒥","𝒦","ℒ","ℳ","𝒩","𝒪","𝒫","𝒬","ℛ","𝒮","𝒯","𝒰","𝒱","𝒲","𝒳","𝒴","𝒵"};
    private static final String[] SCRIPT_L = {"𝒶","𝒷","𝒸","𝒹","ℯ","𝒻","ℊ","𝒽","𝒾","𝒿","𝓀","𝓁","𝓂","𝓃","ℴ","𝓅","𝓆","𝓇","𝓈","𝓉","𝓊","𝓋","𝓌","𝓍","𝓎","𝓏"};
    private static final String[] MONO_U = {"𝙰","𝙱","𝙲","𝙳","𝙴","𝙵","𝙶","𝙷","𝙸","𝙹","𝙺","𝙻","𝙼","𝙽","𝙾","𝙿","𝚀","𝚁","𝚂","𝚃","𝚄","𝚅","𝚆","𝚇","𝚈","𝚉"};
    private static final String[] MONO_L = {"𝚊","𝚋","𝚌","𝚍","𝚎","𝚏","𝚐","𝚑","𝚒","𝚓","𝚔","𝚕","𝚖","𝚗","𝚘","𝚙","𝚚","𝚛","𝚜","𝚝","𝚞","𝚟","𝚠","𝚡","𝚢","𝚣"};
    private static final String[] SANS_U = {"𝖠","𝖡","𝖢","𝖣","𝖤","𝖥","𝖦","𝖧","𝖨","𝖩","𝖪","𝖫","𝖬","𝖭","𝖮","𝖯","𝖰","𝖱","𝖲","𝖳","𝖴","𝖵","𝖶","𝖷","𝖸","𝖹"};
    private static final String[] SANS_L = {"𝖺","𝖻","𝖼","𝖽","𝖾","𝖿","𝗀","𝗁","𝗂","𝗃","𝗄","𝗅","𝗆","𝗇","𝗈","𝗉","𝗊","𝗋","𝗌","𝗍","𝗎","𝗏","𝗐","𝗑","𝗒","𝗓"};
    private static final String[] SANS_BOLD_U = {"𝗔","𝗕","𝗖","𝗗","𝗘","𝗙","𝗚","𝗛","𝗜","𝗝","𝗞","𝗟","𝗠","𝗡","𝗢","𝗣","𝗤","𝗥","𝗦","𝗧","𝗨","𝗩","𝗪","𝗫","𝗬","𝗭"};
    private static final String[] SANS_BOLD_L = {"𝗮","𝗯","𝗰","𝗱","𝗲","𝗳","𝗴","𝗵","𝗶","𝗷","𝗸","𝗹","𝗺","𝗻","𝗼","𝗽","𝗾","𝗿","𝘀","𝘁","𝘂","𝘃","𝘄","𝘅","𝘆","𝘇"};
    private static final String[] DOUBLE_U = {"𝔸","𝔹","ℂ","𝔻","𝔼","𝔽","𝔾","ℍ","𝕀","𝕁","𝕂","𝕃","𝕄","ℕ","𝕆","ℙ","ℚ","ℝ","𝕊","𝕋","𝕌","𝕍","𝕎","𝕏","𝕐","ℤ"};
    private static final String[] DOUBLE_L = {"𝕒","𝕓","𝕔","𝕕","𝕖","𝕗","𝕘","𝕙","𝕚","𝕛","𝕜","𝕝","𝕞","𝕟","𝕠","𝕡","𝕢","𝕣","𝕤","𝕥","𝕦","𝕧","𝕨","𝕩","𝕪","𝕫"};

    public static String transform(final String style, final int codePoint) {
        if (style == null || NORMAL.equals(style)) return null;
        final char c = (char) codePoint;
        final int up = UPPER.indexOf(c);
        final int lo = LOWER.indexOf(c);
        if (up < 0 && lo < 0) return null;
        final String[] arr = pick(style, up >= 0);
        if (arr == null) return null;
        return arr[up >= 0 ? up : lo];
    }

    private static String[] pick(final String style, final boolean upper) {
        switch (style) {
            case BOLD: return upper ? BOLD_U : BOLD_L;
            case ITALIC: return upper ? ITALIC_U : ITALIC_L;
            case BOLD_ITALIC: return upper ? BOLD_ITALIC_U : BOLD_ITALIC_L;
            case SCRIPT: return upper ? SCRIPT_U : SCRIPT_L;
            case MONOSPACE: return upper ? MONO_U : MONO_L;
            case SANS: return upper ? SANS_U : SANS_L;
            case SANS_BOLD: return upper ? SANS_BOLD_U : SANS_BOLD_L;
            case DOUBLE: return upper ? DOUBLE_U : DOUBLE_L;
            default: return null;
        }
    }

    public static String label(final String style) {
        if (style == null) return "Normal";
        switch (style) {
            case BOLD: return "Bold";
            case ITALIC: return "Italic";
            case BOLD_ITALIC: return "Bold italic";
            case SCRIPT: return "Script";
            case MONOSPACE: return "Monospace";
            case SANS: return "Sans";
            case SANS_BOLD: return "Sans bold";
            case DOUBLE: return "Double-struck";
            default: return "Normal";
        }
    }

    public static final String[] STYLES = {NORMAL, BOLD, ITALIC, BOLD_ITALIC, SCRIPT, MONOSPACE, SANS, SANS_BOLD, DOUBLE};
}
