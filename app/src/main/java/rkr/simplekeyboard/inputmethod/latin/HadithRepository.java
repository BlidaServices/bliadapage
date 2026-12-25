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

public final class HadithRepository {
    public static final class Item {
        public final int number;
        public final String book;
        public final String text;
        public final String norm;
        public Item(int number, String book, String text, String norm) { this.number=number; this.book=book; this.text=text; this.norm=norm; }
    }
    public static final class Result { public final Item item; public final int score; public Result(Item i,int s){item=i;score=s;} }
    public static final class SearchResult { public final List<Result> items; public final int total; public SearchResult(List<Result> items,int total){this.items=items;this.total=total;} }
    public interface LoadCallback { void onLoaded(boolean ok, String error); }

    private static final String URL1 = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/ara-bukhari.json";
    private static final String URL2 = "https://cdn.jsdelivr.net/gh/fawazahmed0/hadith-api@1/editions/ara-muslim.json";
    private static final String CACHE_FILE = "hadith_cache_v1.json";
    private static HadithRepository sInstance;
    private final Context appContext;
    private final List<Item> items = new ArrayList<>();
    private boolean loading=false, loaded=false; private String loadError;

    public static synchronized HadithRepository get(Context c){ if(sInstance==null) sInstance=new HadithRepository(c.getApplicationContext()); return sInstance; }
    private HadithRepository(Context c){appContext=c;}
    public synchronized boolean isLoaded(){return loaded;} public synchronized boolean isLoading(){return loading;}

    public void ensureLoaded(final LoadCallback cb){
        synchronized(this){ if(loaded){ post(cb,true,null); return; } loading=true; }
        new Thread(() -> {
            boolean ok=false; String err=null;
            try { ok = loadFromCacheOrNetwork(); if(!ok) err="فشل تحميل الأحاديث"; } catch(Throwable t){ err=t.getMessage(); }
            synchronized(HadithRepository.this){ loading=false; loaded=ok; loadError=err; }
            post(cb, ok, err);
        }).start();
    }
    private void post(final LoadCallback cb, final boolean ok, final String err){ if(cb==null) return; new Handler(Looper.getMainLooper()).post(() -> cb.onLoaded(ok,err)); }

    private boolean loadFromCacheOrNetwork() throws Exception {
        File cache = new File(appContext.getFilesDir(), CACHE_FILE);
        if (cache.exists() && cache.length() > 50000) {
            try { if (parseCache(readFile(cache))) return true; } catch (Throwable ignored) {}
        }
        List<Item> list = new ArrayList<>(12000);
        boolean any=false;
        try { any |= parseEdition(download(URL1), "صحيح البخاري", list); } catch (Throwable ignored) {}
        try { any |= parseEdition(download(URL2), "صحيح مسلم", list); } catch (Throwable ignored) {}
        if (!any || list.size() < 100) return false;
        synchronized(this){ items.clear(); items.addAll(list); }
        try { writeFile(cache, exportCache(list)); } catch (Throwable ignored) {}
        return true;
    }

    private boolean parseEdition(String json, String bookName, List<Item> out) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray arr = root.optJSONArray("hadiths");
        if (arr == null) return false;
        JSONObject meta = root.optJSONObject("metadata");
        String name = meta != null ? meta.optString("name", bookName) : bookName;
        // prefer Arabic short name
        if (name.toLowerCase().contains("bukhari")) name = "صحيح البخاري";
        else if (name.toLowerCase().contains("muslim")) name = "صحيح مسلم";
        else name = bookName;
        int before = out.size();
        for (int i=0;i<arr.length();i++){
            JSONObject h = arr.optJSONObject(i); if(h==null) continue;
            String text = h.optString("text","").trim();
            if (text.isEmpty()) continue;
            int num = h.optInt("hadithnumber", i+1);
            String norm = normalize(text);
            out.add(new Item(num, name, text, norm));
        }
        return out.size() > before;
    }

    private String exportCache(List<Item> list) throws Exception {
        JSONArray arr = new JSONArray();
        for (Item it : list) {
            JSONObject o = new JSONObject();
            o.put("n", it.number); o.put("b", it.book); o.put("t", it.text);
            arr.put(o);
        }
        return arr.toString();
    }
    private boolean parseCache(String json) throws Exception {
        JSONArray arr = new JSONArray(json);
        List<Item> list = new ArrayList<>(arr.length());
        for (int i=0;i<arr.length();i++){
            JSONObject o = arr.optJSONObject(i); if(o==null) continue;
            String text = o.optString("t",""); if(text.isEmpty()) continue;
            list.add(new Item(o.optInt("n",i+1), o.optString("b",""), text, normalize(text)));
        }
        if (list.size()<100) return false;
        synchronized(this){ items.clear(); items.addAll(list); }
        return true;
    }

    public static String normalize(final String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(input.length());
        for (int i=0;i<input.length();i++) {
            char c = input.charAt(i);
            if (isSkippableMark(c)) continue;
            char m = mapChar(c); if (m==0) continue;
            sb.append(m);
        }
        return sb.toString();
    }
    private static boolean isSkippableMark(char c){
        if (c>=0x064B && c<=0x065F) return true;
        if (c==0x0670||c==0x0640) return true;
        if (c>=0x06D6 && c<=0x06ED) return true;
        if (c>=0x0610 && c<=0x061A) return true;
        if (c>=0x0653 && c<=0x0656) return true;
        return false;
    }
    private static char mapChar(char c){
        switch(c){
            case 'أ': case 'إ': case 'آ': case 'ٱ': return 'ا';
            case 'ء': return 0;
            case 'ى': case 'ئ': return 'ي';
            case 'ة': return 'ه';
            case 'ؤ': return 'و';
            default: return c;
        }
    }

    public SearchResult search(String query, int maxResults) {
        final List<Item> snapshot; synchronized(this){ snapshot = new ArrayList<>(items); }
        if (query==null) return new SearchResult(Collections.<Result>emptyList(),0);
        String q = normalize(query).trim();
        if (q.isEmpty()) return new SearchResult(Collections.<Result>emptyList(),0);
        List<String> words = new ArrayList<>();
        for (String w : q.split("\\s+")) { if(!w.isEmpty()){ words.add(w); if(words.size()>=6) break; } }
        if (words.isEmpty()) return new SearchResult(Collections.<Result>emptyList(),0);
        List<Result> out = new ArrayList<>();
        int total=0;
        for (Item it : snapshot) {
            boolean all=true; int score=0; int firstPos=Integer.MAX_VALUE;
            for (String w: words){ int p = it.norm.indexOf(w); if(p<0){all=false; break;} if(p<firstPos) firstPos=p; if(p==0|| (p>0 && Character.isWhitespace(it.norm.charAt(p-1)))) score+=3; score+=Math.max(0,120-Math.min(120,p)); }
            if(!all) continue;
            total++; if(it.norm.startsWith(words.get(0))) score+=50;
            out.add(new Result(it, score));
        }
        Collections.sort(out, new Comparator<Result>(){ @Override public int compare(Result a, Result b){ return Integer.compare(b.score, a.score); } });
        if (out.size()>maxResults) out = new ArrayList<>(out.subList(0,maxResults));
        return new SearchResult(out,total);
    }

    private static String download(final String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent","BlidaKeyboard/1.0");
        conn.setRequestProperty("Accept","application/json");
        try {
            int code = conn.getResponseCode();
            InputStream is = (code>=200 && code<300) ? conn.getInputStream() : conn.getErrorStream();
            if (is==null) throw new RuntimeException("HTTP "+code);
            BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(); char[] buf=new char[8192]; int n; while((n=br.read(buf))>=0) sb.append(buf,0,n); br.close();
            if (code<200||code>=300) throw new RuntimeException("HTTP "+code);
            return sb.toString();
        } finally { conn.disconnect(); }
    }
    private static String readFile(File f) throws Exception {
        FileInputStream fis=new FileInputStream(f); try { BufferedReader br=new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8)); StringBuilder sb=new StringBuilder(); char[] buf=new char[8192]; int n; while((n=br.read(buf))>=0) sb.append(buf,0,n); br.close(); return sb.toString(); } finally { try{fis.close();}catch(Exception ignored){} }
    }
    private static void writeFile(File f, String s) throws Exception { FileOutputStream fos=new FileOutputStream(f); try{fos.write(s.getBytes(StandardCharsets.UTF_8));} finally { try{fos.close();}catch(Exception ignored){} } }
}
