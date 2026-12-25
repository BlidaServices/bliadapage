package rkr.simplekeyboard.inputmethod.latin;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class QuranRepository {
    public static final class Ayah {
        public final int surah;
        public final int ayah;
        public final String surahName;
        public final String surahNameNorm;
        public final String text;
        public final String norm;
        public final int[] map; // norm index -> original index
        public Ayah(int surah, int ayah, String surahName, String surahNameNorm, String text, String norm, int[] map) {
            this.surah = surah; this.ayah = ayah; this.surahName = surahName; this.surahNameNorm = surahNameNorm;
            this.text = text; this.norm = norm; this.map = map;
        }
    }

    public static final class MatchRange { public final int start; public final int end; public MatchRange(int s,int e){start=s;end=e;} }

    public static final class Result {
        public final Ayah ayah;
        public final int score;
        public final int firstPos;
        public final List<MatchRange> originalRanges;
        public Result(Ayah ayah, int score, int firstPos, List<MatchRange> originalRanges) {
            this.ayah = ayah; this.score = score; this.firstPos = firstPos; this.originalRanges = originalRanges;
        }
    }

    public static final class SurahResult {
        public final int surah;
        public final String name;
        public SurahResult(int surah, String name) { this.surah = surah; this.name = name; }
    }

    public static final class SearchResult {
        public final List<SurahResult> surahs;
        public final List<Result> ayahs;
        public final int totalAyahMatches;
        public final Ayah directRef;
        public SearchResult(List<SurahResult> surahs, List<Result> ayahs, int totalAyahMatches, Ayah directRef) {
            this.surahs = surahs; this.ayahs = ayahs; this.totalAyahMatches = totalAyahMatches; this.directRef = directRef;
        }
    }

    public interface LoadCallback { void onLoaded(boolean ok, String error); }
    public interface SearchCallback { void onResult(SearchResult result); }

    private static final String PRIMARY_URL = "https://cdn.jsdelivr.net/npm/quran-json@3.1.2/dist/quran.json";
    private static final String FALLBACK_URL = "https://api.alquran.cloud/v1/quran/quran-uthmani";
    private static final String CACHE_FILE = "quran_uthmani_cache.json";

    private static QuranRepository sInstance;
    private final Context appContext;
    private final List<Ayah> ayahs = new ArrayList<>();
    private final List<SurahResult> surahList = new ArrayList<>();
    private boolean loading = false;
    private boolean loaded = false;
    private String loadError = null;

    public static synchronized QuranRepository get(final Context context) {
        if (sInstance == null) sInstance = new QuranRepository(context.getApplicationContext());
        return sInstance;
    }
    private QuranRepository(Context c) { this.appContext = c; }

    public synchronized boolean isLoaded() { return loaded; }
    public synchronized boolean isLoading() { return loading; }
    public synchronized String getLoadError() { return loadError; }

    public void ensureLoaded(final LoadCallback cb) {
        synchronized (this) {
            if (loaded) { post(cb, true, null); return; }
            if (loading) { /* will call back via queue */ }
            loading = true;
        }
        new Thread(() -> {
            String err = null;
            boolean ok = false;
            try {
                ok = loadFromCacheOrNetwork();
                if (!ok) err = "فشل تحميل المصحف";
            } catch (Throwable t) {
                err = t.getMessage();
            }
            synchronized (QuranRepository.this) {
                loading = false; loaded = ok; loadError = err;
            }
            post(cb, ok, err);
        }).start();
    }

    private void post(final LoadCallback cb, final boolean ok, final String err) {
        if (cb == null) return;
        new Handler(Looper.getMainLooper()).post(() -> cb.onLoaded(ok, err));
    }

    private boolean loadFromCacheOrNetwork() throws Exception {
        File cache = new File(appContext.getFilesDir(), CACHE_FILE);
        if (cache.exists() && cache.length() > 100000) {
            try {
                String json = readFile(cache);
                if (parseAndIndex(json)) return true;
            } catch (Throwable ignored) { }
        }
        // network
        String json = null;
        try { json = download(PRIMARY_URL); } catch (Throwable ignored) {}
        boolean parsed = false;
        if (json != null) parsed = parsePrimary(json);
        if (!parsed) {
            try { json = download(FALLBACK_URL); } catch (Throwable ignored) {}
            if (json != null) parsed = parseFallback(json);
        }
        if (!parsed) return false;
        try { writeFile(cache, exportCacheJson()); } catch (Throwable ignored) {}
        return true;
    }

    private String exportCacheJson() throws Exception {
        // store compact cache: array of surahs [{n,name,a:[[n,t],...]}]
        JSONArray surahs = new JSONArray();
        int currentSurah = -1;
        JSONObject sObj = null;
        JSONArray arr = null;
        for (Ayah a : ayahs) {
            if (a.surah != currentSurah) {
                if (sObj != null) surahs.put(sObj);
                currentSurah = a.surah;
                sObj = new JSONObject();
                sObj.put("n", a.surah);
                sObj.put("name", a.surahName);
                arr = new JSONArray();
                sObj.put("a", arr);
            }
            JSONArray pair = new JSONArray();
            pair.put(a.ayah);
            pair.put(a.text);
            arr.put(pair);
        }
        if (sObj != null) surahs.put(sObj);
        return surahs.toString();
    }

    private boolean parseAndIndex(final String json) throws Exception {
        JSONArray surahs = new JSONArray(json);
        List<Ayah> list = new ArrayList<>(6236);
        List<SurahResult> sl = new ArrayList<>(114);
        for (int i = 0; i < surahs.length(); i++) {
            JSONObject s = surahs.getJSONObject(i);
            int sn = s.getInt("n");
            String name = s.optString("name", "");
            sl.add(new SurahResult(sn, name));
            JSONArray aArr = s.getJSONArray("a");
            String sNorm = normalize(name).norm;
            for (int j = 0; j < aArr.length(); j++) {
                JSONArray pair = aArr.getJSONArray(j);
                int an = pair.getInt(0);
                String text = pair.getString(1);
                NormResult nr = normalize(text);
                list.add(new Ayah(sn, an, name, sNorm, text, nr.norm, nr.map));
            }
        }
        if (list.size() < 1000) return false;
        synchronized (this) { ayahs.clear(); ayahs.addAll(list); surahList.clear(); surahList.addAll(sl); }
        return true;
    }
    private boolean parsePrimary(final String json) throws Exception {
        JSONArray root = new JSONArray(json);
        // detect if it's our cache format
        if (root.length() > 0 && root.getJSONObject(0).has("a")) return parseAndIndex(json);
        List<Ayah> list = new ArrayList<>(6236);
        List<SurahResult> sl = new ArrayList<>(114);
        for (int i = 0; i < root.length(); i++) {
            JSONObject s = root.getJSONObject(i);
            int sn = s.optInt("id", s.optInt("number", i + 1));
            String name = s.optString("name", s.optString("name_ar", ""));
            if (name.isEmpty()) name = s.optString("transliteration", "سورة " + sn);
            sl.add(new SurahResult(sn, name));
            String sNorm = normalize(name).norm;
            JSONArray verses = s.optJSONArray("verses");
            if (verses == null) verses = s.optJSONArray("array");
            if (verses == null) verses = s.optJSONArray("ayahs");
            if (verses == null) continue;
            for (int j = 0; j < verses.length(); j++) {
                Object vo = verses.get(j);
                int an; String text;
                if (vo instanceof JSONObject) {
                    JSONObject v = (JSONObject) vo;
                    an = v.optInt("id", v.optInt("numberInSurah", v.optInt("number", j + 1)));
                    text = v.optString("text", "");
                } else if (vo instanceof String) {
                    an = j + 1; text = (String) vo;
                } else continue;
                if (text == null || text.isEmpty()) continue;
                NormResult nr = normalize(text);
                list.add(new Ayah(sn, an, name, sNorm, text, nr.norm, nr.map));
            }
        }
        if (list.size() < 1000) return false;
        synchronized (this) { ayahs.clear(); ayahs.addAll(list); surahList.clear(); surahList.addAll(sl); }
        return true;
    }

    private boolean parseFallback(final String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONObject data = root.optJSONObject("data");
        if (data == null) return false;
        JSONArray surahs = data.optJSONArray("surahs");
        if (surahs == null) return false;
        List<Ayah> list = new ArrayList<>(6236);
        List<SurahResult> sl = new ArrayList<>(114);
        for (int i = 0; i < surahs.length(); i++) {
            JSONObject s = surahs.getJSONObject(i);
            int sn = s.optInt("number", i + 1);
            String name = s.optString("name", "سورة " + sn);
            // alquran.cloud name sometimes includes "سُورَةُ ..." prefix; keep as-is but also normalize
            sl.add(new SurahResult(sn, name));
            String sNorm = normalize(name).norm;
            JSONArray arr = s.optJSONArray("ayahs");
            if (arr == null) continue;
            for (int j = 0; j < arr.length(); j++) {
                JSONObject v = arr.getJSONObject(j);
                int an = v.optInt("numberInSurah", j + 1);
                String text = v.optString("text", "");
                if (text.isEmpty()) continue;
                NormResult nr = normalize(text);
                list.add(new Ayah(sn, an, name, sNorm, text, nr.norm, nr.map));
            }
        }
        if (list.size() < 1000) return false;
        synchronized (this) { ayahs.clear(); ayahs.addAll(list); surahList.clear(); surahList.addAll(sl); }
        return true;
    }

    public static final class NormResult { public final String norm; public final int[] map; NormResult(String n,int[] m){norm=n;map=m;} }

    public static NormResult normalize(final String input) {
        if (input == null || input.isEmpty()) return new NormResult("", new int[0]);
        final int len = input.length();
        StringBuilder sb = new StringBuilder(len);
        int[] tmp = new int[len];
        int out = 0;
        for (int i = 0; i < len; i++) {
            char c = input.charAt(i);
            // skip diacritics/tatweel/quranic annotation marks
            if (isSkippableMark(c)) continue;
            char m = mapChar(c);
            if (m == 0) continue; // dropped (isolated hamza)
            sb.append(m);
            tmp[out++] = i;
        }
        int[] map = new int[out];
        System.arraycopy(tmp, 0, map, 0, out);
        return new NormResult(sb.toString(), map);
    }

    private static boolean isSkippableMark(final char c) {
        // tashkeel
        if (c >= 0x064B && c <= 0x065F) return true;
        if (c == 0x0670) return true; // superscript alef
        if (c == 0x0640) return true; // tatweel
        // quranic annotation signs
        if (c >= 0x06D6 && c <= 0x06ED) return true;
        if (c >= 0x0610 && c <= 0x061A) return true;
        if (c >= 0x0653 && c <= 0x0656) return true; // maddah/hamza above/below small
        if (c == 0x06DF || c == 0x06E0 || c == 0x06E1 || c == 0x06E2) return true;
        if (c == 0x06E3 || c == 0x06E4 || c == 0x06E5 || c == 0x06E6) return true;
        if (c == 0x06E7 || c == 0x06E8 || c == 0x06EA || c == 0x06EB || c == 0x06EC) return true;
        return false;
    }

    private static char mapChar(final char c) {
        switch (c) {
            case 'أ': case 'إ': case 'آ': case 'ٱ': case 'ء':
                return (c == 'ء') ? 0 : 'ا'; // isolated hamza dropped, alef variants -> alef
            case 'ى': case 'ئ':
                return 'ي';
            case 'ة':
                return 'ه';
            case 'ؤ':
                return 'و';
            default:
                return c;
        }
    }
    private static int digitValue(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 0x0660 && c <= 0x0669) return c - 0x0660; // Arabic-Indic
        if (c >= 0x06F0 && c <= 0x06F9) return c - 0x06F0; // Extended Arabic-Indic
        return -1;
    }

    private static String normalizeDigits(final String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            int d = digitValue(s.charAt(i));
            if (d >= 0) sb.append((char)('0' + d)); else sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    public SearchResult search(final String query, final int maxResults) {
        final List<Ayah> snapshot;
        final List<SurahResult> surahSnap;
        synchronized (this) { snapshot = new ArrayList<>(ayahs); surahSnap = new ArrayList<>(surahList); }
        if (query == null) return new SearchResult(Collections.emptyList(), Collections.emptyList(), 0, null);
        final String raw = query.trim();
        if (raw.isEmpty()) return new SearchResult(Collections.emptyList(), Collections.emptyList(), 0, null);

        // direct ref 2:255 or 2/255 (Arabic-Indic supported)
        Ayah direct = null;
        final String digits = normalizeDigits(raw).replace(' ', '\0');
        java.util.regex.Matcher refM = java.util.regex.Pattern.compile("^([0-9]{1,3})\\s*[:/\\-]\\s*([0-9]{1,3})$").matcher(digits.trim());
        if (refM.matches()) {
            try {
                int sn = Integer.parseInt(refM.group(1));
                int an = Integer.parseInt(refM.group(2));
                for (Ayah a : snapshot) { if (a.surah == sn && a.ayah == an) { direct = a; break; } }
            } catch (Exception ignored) {}
        }

        final NormResult qnr = normalize(raw);
        final String qnorm = qnr.norm.trim();
        if (qnorm.isEmpty()) return new SearchResult(Collections.emptyList(), Collections.emptyList(), 0, direct);

        // split words (max 6)
        final List<String> words = new ArrayList<>();
        for (String w : qnorm.split("\\s+")) {
            if (w.isEmpty()) continue;
            words.add(w);
            if (words.size() >= 6) break;
        }
        if (words.isEmpty()) return new SearchResult(Collections.emptyList(), Collections.emptyList(), 0, direct);

        // surah name suggestions for single-word query
        final List<SurahResult> surahMatches = new ArrayList<>();
        if (words.size() == 1) {
            final String w0 = words.get(0);
            for (SurahResult s : surahSnap) {
                final String sn = s.name == null ? "" : normalize(s.name).norm;
                if (sn.contains(w0)) {
                    surahMatches.add(s);
                    if (surahMatches.size() >= 3) break;
                }
            }
        }

        final List<Result> results = new ArrayList<>();
        int total = 0;
        for (Ayah a : snapshot) {
            int firstPos = Integer.MAX_VALUE;
            int score = 0;
            boolean all = true;
            List<MatchRange> ranges = new ArrayList<>();
            for (String w : words) {
                int pos = a.norm.indexOf(w);
                if (pos < 0) { all = false; break; }
                // find all occurrences for this word for highlighting, but score from earliest
                int p = pos;
                boolean firstOfWord = true;
                while (p >= 0) {
                    int origStart = a.map[p];
                    int origEnd = a.map[Math.min(a.map.length - 1, p + w.length() - 1)] + 1;
                    ranges.add(new MatchRange(origStart, origEnd));
                    if (firstOfWord) {
                        if (p < firstPos) firstPos = p;
                        // word boundary bonus
                        if (p == 0 || Character.isWhitespace(a.norm.charAt(p - 1))) score += 3;
                        // ayah starts with this word (for first query word especially)
                        if (p == 0) score += 2;
                        score += Math.max(0, 200 - Math.min(200, p)); // earlier = better
                        firstOfWord = false;
                    }
                    p = a.norm.indexOf(w, p + 1);
                    if (ranges.size() > 80) break; // safety
                }
            }
            if (!all) continue;
            total++;
            // boost if ayah starts with first query word
            if (a.norm.startsWith(words.get(0))) score += 50;
            // merge ranges (original coords)
            List<MatchRange> merged = mergeRanges(ranges);
            results.add(new Result(a, score, firstPos, merged));
        }

        Collections.sort(results, new Comparator<Result>() {
            @Override public int compare(Result a, Result b) {
                if (b.score != a.score) return Integer.compare(b.score, a.score);
                if (a.firstPos != b.firstPos) return Integer.compare(a.firstPos, b.firstPos);
                if (a.ayah.surah != b.ayah.surah) return Integer.compare(a.ayah.surah, b.ayah.surah);
                return Integer.compare(a.ayah.ayah, b.ayah.ayah);
            }
        });
        if (results.size() > maxResults) {
            return new SearchResult(surahMatches, new ArrayList<>(results.subList(0, maxResults)), total, direct);
        }
        return new SearchResult(surahMatches, results, total, direct);
    }

    public List<Ayah> getSurahAyahs(final int surah) {
        final List<Ayah> snapshot;
        synchronized (this) { snapshot = new ArrayList<>(ayahs); }
        List<Ayah> out = new ArrayList<>();
        for (Ayah a : snapshot) if (a.surah == surah) out.add(a);
        return out;
    }

    private static List<MatchRange> mergeRanges(final List<MatchRange> ranges) {
        if (ranges.isEmpty()) return ranges;
        Collections.sort(ranges, new Comparator<MatchRange>() {
            @Override public int compare(MatchRange a, MatchRange b) { return Integer.compare(a.start, b.start); }
        });
        List<MatchRange> out = new ArrayList<>();
        MatchRange cur = ranges.get(0);
        for (int i = 1; i < ranges.size(); i++) {
            MatchRange n = ranges.get(i);
            if (n.start <= cur.end + 1) {
                cur = new MatchRange(cur.start, Math.max(cur.end, n.end));
            } else {
                out.add(cur); cur = n;
            }
        }
        out.add(cur);
        return out;
    }

    private static String download(final String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", "BlidaKeyboard/1.0");
        conn.setRequestProperty("Accept", "application/json");
        try {
            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) throw new RuntimeException("HTTP " + code);
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[8192]; int n;
            while ((n = br.read(buf)) >= 0) sb.append(buf, 0, n);
            br.close();
            if (code < 200 || code >= 300) throw new RuntimeException("HTTP " + code);
            return sb.toString();
        } finally { conn.disconnect(); }
    }

    private static String readFile(final File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            BufferedReader br = new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); String line;
            char[] buf = new char[8192]; int n;
            while ((n = br.read(buf)) >= 0) sb.append(buf, 0, n);
            br.close();
            return sb.toString();
        } finally { try { fis.close(); } catch (Exception ignored) {} }
    }

    private static void writeFile(final File f, final String s) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        try { fos.write(s.getBytes(StandardCharsets.UTF_8)); } finally { try { fos.close(); } catch (Exception ignored) {} }
    }
}
