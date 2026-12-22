package com.blida.keyboard;

import android.graphics.RectF;

import java.util.ArrayList;
import java.util.List;

/** Builds the fixed AZERTY (English) and Arabic layouts. No other languages exist. */
final class Layouts {
    static final int CODE_TEXT = 0;
    static final int CODE_SHIFT = 1;
    static final int CODE_BACKSPACE = 2;
    static final int CODE_ENTER = 3;
    static final int CODE_SYMBOLS = 4;
    static final int CODE_LANGUAGE = 5;
    static final int CODE_SPACE = 6;

    static final String[] WESTERN_DIGITS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"};
    static final String[] ARABIC_DIGITS = {"١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩", "٠"};

    static final class Key {
        int code = CODE_TEXT;
        String text = "";
        String label = "";
        String[] alts;
        float weight = 1f;
        boolean special;
        boolean letter;
        int icon;
        final RectF rect = new RectF();
    }

    static final class Row {
        final List<Key> keys = new ArrayList<>();
        float heightWeight = 1f;

        Row add(Key key) {
            keys.add(key);
            return this;
        }

        Row addAll(List<Key> more) {
            keys.addAll(more);
            return this;
        }
    }

    private Layouts() {
    }

    private static Key textKey(String text, String label) {
        Key key = new Key();
        key.text = text;
        key.label = label;
        return key;
    }

    private static Key letterKey(String text, String label) {
        Key key = textKey(text, label);
        key.letter = true;
        return key;
    }

    private static Key specialKey(int code, String label, int icon, float weight) {
        Key key = new Key();
        key.code = code;
        key.label = label;
        key.icon = icon;
        key.weight = weight;
        key.special = true;
        return key;
    }

    private static Row numberRow() {
        Row row = new Row();
        // Gboard keeps the number row slightly shorter than the letter rows.
        row.heightWeight = 0.84f;
        for (int i = 0; i < 10; i++) {
            Key key = textKey(WESTERN_DIGITS[i], WESTERN_DIGITS[i]);
            key.alts = new String[]{ARABIC_DIGITS[i]};
            row.add(key);
        }
        return row;
    }

    private static Row letters(Row row, String chars, boolean upper) {
        for (int i = 0; i < chars.length(); i++) {
            String ch = String.valueOf(chars.charAt(i));
            String shown = upper ? ch.toUpperCase(java.util.Locale.ROOT) : ch;
            row.add(letterKey(shown, shown));
        }
        return row;
    }

    static List<Row> build(String lang, boolean symbols, int shiftState) {
        boolean arabic = "ar".equals(lang);
        boolean upper = shiftState > 0;
        List<Row> rows = new ArrayList<>();

        // The number row is always Western digits, in both languages.
        rows.add(numberRow());

        if (symbols) {
            rows.add(symbolRow("@#$%&*-+()"));
            rows.add(symbolRow("[]{}<>/\\|~"));
            Row r3 = symbolRow("!?'\":;=_^`");
            r3.add(specialKey(CODE_BACKSPACE, "", R.drawable.ic_backspace, 1.5f));
            rows.add(r3);
        } else if (arabic) {
            rows.add(letters(new Row(), "ضصثقفغعهخح", false));
            rows.add(arabicRow2());
            Row r3 = arabicRow3();
            r3.add(specialKey(CODE_BACKSPACE, "", R.drawable.ic_backspace, 1.5f));
            rows.add(r3);
        } else {
            rows.add(letters(new Row(), "azertyuiop", upper));
            rows.add(letters(new Row(), "qsdfghjklm", upper));
            Row r3 = new Row();
            r3.add(specialKey(CODE_SHIFT, "", R.drawable.ic_shift, 1.5f));
            r3.addAll(letters(new Row(), "wxcvbn", upper).keys);
            r3.add(letterKey("'", "'"));
            r3.add(specialKey(CODE_BACKSPACE, "", R.drawable.ic_backspace, 1.5f));
            rows.add(r3);
        }

        // Bottom row: symbols, language, comma, space, period, enter.
        Row bottom = new Row();
        bottom.add(specialKey(CODE_SYMBOLS, symbols ? "ABC" : "?123", 0, 1.7f));
        bottom.add(specialKey(CODE_LANGUAGE, "", R.drawable.ic_language, 1.2f));

        Key comma = textKey(arabic ? "،" : ",", arabic ? "،" : ",");
        comma.alts = arabic ? new String[]{"؛"} : new String[]{";", ":"};
        bottom.add(comma);

        Key space = specialKey(CODE_SPACE, "", 0, 4.2f);
        space.special = false;
        bottom.add(space);

        Key period = textKey(".", ".");
        period.alts = arabic ? new String[]{"؟", "!"} : new String[]{"?", "!"};
        bottom.add(period);

        bottom.add(specialKey(CODE_ENTER, "", R.drawable.ic_enter, 1.5f));
        rows.add(bottom);
        return rows;
    }

    private static Row arabicRow2() {
        Row row = letters(new Row(), "شسيبلاتنمك", false);
        setAlts(row, 'ل', new String[]{"لا"});
        setAlts(row, 'ا', new String[]{"أ", "إ", "آ"});
        setAlts(row, 'ي', new String[]{"ئ", "ء"});
        return row;
    }

    private static Row arabicRow3() {
        Row row = letters(new Row(), "ذدجرزطظوىة", false);
        setAlts(row, 'و', new String[]{"ؤ"});
        setAlts(row, 'ة', new String[]{"ه"});
        return row;
    }

    private static void setAlts(Row row, char ch, String[] alts) {
        for (Key key : row.keys) {
            if (key.text != null && key.text.length() == 1 && key.text.charAt(0) == ch) {
                key.alts = alts;
                return;
            }
        }
    }

    private static Row symbolRow(String chars) {
        Row row = new Row();
        for (int i = 0; i < chars.length(); i++) {
            String ch = String.valueOf(chars.charAt(i));
            row.add(textKey(ch, ch));
        }
        return row;
    }
}
