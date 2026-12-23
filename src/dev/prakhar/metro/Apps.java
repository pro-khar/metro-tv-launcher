package dev.prakhar.metro;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finds the installed TV apps and remembers how the owner arranged them. */
final class Apps {
    static final int WATCH = 0, APPS = 1;
    private static final String SMARTTUBE = "org.smarttube.stable";
    private static final String[] SECTION = {"watch", "apps"};
    // Streaming apps, in the order a new install shows them. Anything else that calls itself video or audio follows.
    private static final List<String> KNOWN = Arrays.asList("in.startv.hotstar", "org.smarttube.stable", "com.netflix.ninja", "com.sonyliv",
        "com.amazon.amazonvideo.livingroom", "com.google.android.youtube.tvmusic", "com.google.android.youtube.tv", "com.google.android.videos", "com.google.android.tv");
    private static final Set<String> WIDE = new HashSet<>(Arrays.asList("in.startv.hotstar", "com.google.android.youtube.tvmusic"));

    final SharedPreferences prefs;
    private final Context c;
    Bitmap mosaic;

    Apps(Context c) { this.c = c; prefs = c.getSharedPreferences("metro", 0); }

    Set<String> hidden() { return new HashSet<>(prefs.getStringSet("hidden", Collections.emptySet())); }
    /** Phone-style apps aren't on the home screen by themselves; pinning one adds it. */
    private Set<String> extra() { return new HashSet<>(prefs.getStringSet("pinned", Collections.emptySet())); }

    void pin(String key, boolean on) {
        Set<String> h = hidden(), x = extra();
        if (on) { h.remove(key); if (c.getPackageManager().getLeanbackLaunchIntentForPackage(key) == null) x.add(key); }
        else { h.add(key); x.remove(key); }
        prefs.edit().putStringSet("hidden", h).putStringSet("pinned", x).apply();
        changes++;
    }
    /** The words at the top, typed in launcher settings. Version 0.7 kept only a name, so an old one is carried over. */
    String greeting() {
        String name = prefs.getString("name", "");
        return prefs.getString("greeting", name.isEmpty() ? "hello" : "hello " + name.toLowerCase(java.util.Locale.getDefault()));
    }
    void greeting(String words) {
        android.content.SharedPreferences.Editor e = prefs.edit().remove("name");
        if (words.trim().isEmpty()) e.remove("greeting"); else e.putString("greeting", words.trim());
        e.apply(); changes++;
    }
    boolean on(String part) { return prefs.getBoolean("show." + part, true); }
    void turn(String part, boolean on) { prefs.edit().putBoolean("show." + part, on).apply(); changes++; }
    static int changes; // tells the home screen that the list changed something

    /** Every app that can be opened, by name, without colours or marks yet. */
    List<Tile> everything(Set<String> pinned, Set<String> removable) {
        PackageManager pm = c.getPackageManager();
        Map<String, ActivityInfo> tv = new LinkedHashMap<>(), all = new LinkedHashMap<>();
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, tv);
        all.putAll(tv); collect(pm, Intent.CATEGORY_LAUNCHER, all);
        Set<String> hidden = hidden(), extra = extra();
        List<Tile> out = new ArrayList<>();
        for (Map.Entry<String, ActivityInfo> e : all.entrySet()) {
            ActivityInfo a = e.getValue();
            Tile t = new Tile(e.getKey(), a.loadLabel(pm).toString().trim());
            t.size = M.SMALL; t.info = a;
            if (!hidden.contains(t.key) && (tv.containsKey(t.key) || tv.size() < 3 || extra.contains(t.key))) pinned.add(t.key);
            if ((a.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) removable.add(t.key);
            out.add(t);
        }
        out.sort((x, y) -> x.title.compareToIgnoreCase(y.title));
        return out;
    }
    void dress(Tile t) { dress(t, t.info, c.getPackageManager()); }

    void size(Tile t) { prefs.edit().putInt("size." + t.key, t.size).apply(); }

    void order(List<Tile> watch, List<Tile> apps) {
        SharedPreferences.Editor e = prefs.edit();
        for (int i = 0; i < 2; i++) {
            List<String> k = new ArrayList<>();
            for (Tile t : i == WATCH ? watch : apps) if (t.app) k.add(t.key);
            e.putString("order." + SECTION[i], TextUtils.join(",", k));
        }
        e.apply();
    }

    /** Runs off the main thread: decodes icons and banners at the size they are drawn. */
    List<List<Tile>> load() {
        PackageManager pm = c.getPackageManager();
        Map<String, ActivityInfo> found = new LinkedHashMap<>();
        collect(pm, Intent.CATEGORY_LEANBACK_LAUNCHER, found);
        if (found.size() < 3) collect(pm, Intent.CATEGORY_LAUNCHER, found); // not a TV build: show ordinary apps
        Set<String> hidden = hidden(), extra = extra();
        if (!extra.isEmpty()) {
            Map<String, ActivityInfo> phone = new LinkedHashMap<>();
            collect(pm, Intent.CATEGORY_LAUNCHER, phone);
            for (String k : extra) if (phone.containsKey(k) && !found.containsKey(k)) found.put(k, phone.get(k));
        }
        List<Tile> all = new ArrayList<>();
        Map<String, Integer> home = new LinkedHashMap<>();
        for (Map.Entry<String, ActivityInfo> e : found.entrySet()) {
            if (hidden.contains(e.getKey())) continue;
            ActivityInfo a = e.getValue();
            Tile t = new Tile(e.getKey(), a.loadLabel(pm).toString().trim());
            t.app = true;
            t.size = prefs.getInt("size." + t.key, WIDE.contains(t.key) ? M.WIDE : M.MEDIUM);
            dress(t, a, pm);
            all.add(t);
            int cat = a.applicationInfo.category;
            t.watch = KNOWN.contains(t.key) || cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO;
            home.put(t.key, KNOWN.contains(t.key) || cat == ApplicationInfo.CATEGORY_VIDEO || cat == ApplicationInfo.CATEGORY_AUDIO ? WATCH : APPS);
        }
        Collections.sort(all, (x, y) -> {
            int i = KNOWN.indexOf(x.key), j = KNOWN.indexOf(y.key);
            if (i != j) return Integer.compare(i < 0 ? 99 : i, j < 0 ? 99 : j);
            return x.title.compareToIgnoreCase(y.title);
        });
        mosaic = mosaic(all);

        List<List<Tile>> out = new ArrayList<>();
        out.add(new ArrayList<>()); out.add(new ArrayList<>());
        for (int i = 0; i < 2; i++) for (String k : prefs.getString("order." + SECTION[i], "").split(","))
            for (Tile t : all) if (t.key.equals(k)) { out.get(i).add(t); all.remove(t); break; }
        for (Tile t : all) out.get(home.get(t.key)).add(t);
        return out;
    }

    // Colours and symbols the artwork can't settle by itself. Every other app is worked out from its icon.
    private static int knownColor(String p) { return p.equals("com.android.vending") ? 0xff01875f : p.equals("com.sonyliv") ? 0xff4b1f8f : p.equals(SMARTTUBE) ? 0xffff0000 : 0; }
    private static int knownSymbol(String p) {
        switch (p) {
            case "com.netflix.ninja": return R.drawable.logo_netflix;
            case SMARTTUBE: case "com.google.android.youtube.tv": return R.drawable.logo_youtube;
            case "com.google.android.youtube.tvmusic": return R.drawable.logo_ytmusic;
            case "com.android.vending": return R.drawable.logo_googleplay;
            default: return 0;
        }
    }

    /** Gives an app its colour, its wordmark for the front and its symbol for the back. */
    private void dress(Tile t, ActivityInfo a, PackageManager pm) {
        Drawable icon = a.loadIcon(pm), banner = a.loadBanner(pm);
        if (banner == null) banner = a.applicationInfo.loadBanner(pm);
        if (t.key.equals(SMARTTUBE)) banner = c.getDrawable(R.drawable.youtube_wordmark); // SmartTube stands in for YouTube
        boolean gold = t.key.equals("com.sonyliv");
        int[] px = pixels(icon, 192, 192);
        t.color = knownColor(t.key) != 0 ? knownColor(t.key) : Marks.color(px);
        Marks.Mark sym = Marks.lift(px, 192, 192, gold), word = null;
        if (banner != null) {
            boolean fine = banner.getIntrinsicWidth() > 400;
            int w = fine ? 640 : 320, h = fine ? 360 : 180;
            word = Marks.lift(pixels(banner, w, h), w, h, gold);
        }
        Tile.Face symbol = new Tile.Face();
        if (knownSymbol(t.key) != 0) symbol.glyph = c.getDrawable(knownSymbol(t.key));
        else if (sym != null) symbol.mark = white(sym, M.px(100), M.px(92));
        else symbol.icon = bitmap(icon, M.px(96), M.px(96));
        t.tiny = symbol;

        if (word != null) {
            boolean wide = word.aspect() >= 1.9f;
            Tile.Face f = new Tile.Face(); f.mark = white(word, M.px(M.WIDE * .6f), M.px(M.MEDIUM * .5f)); f.word = wide || gold;
            t.faces.add(f);
            if (!wide) t.tiny = f;
            else if (symbol.glyph != null || sym != null && sym.aspect() <= 2.2f) t.faces.add(symbol); // else it would be the same lettering twice
        } else t.faces.add(symbol);
    }

    private static int[] pixels(Drawable d, int w, int h) {
        Bitmap b = bitmap(d, w, h);
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        b.recycle();
        return px;
    }

    private static Bitmap white(Marks.Mark m, int maxW, int maxH) {
        m = Marks.fit(m, Math.max(1, Math.round(Math.min(maxW, maxH * m.aspect()))));
        Bitmap b = Bitmap.createBitmap(m.w, m.h, Bitmap.Config.ALPHA_8);
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.allocate(b.getRowBytes() * m.h);
        for (int y = 0; y < m.h; y++) { buf.position(y * b.getRowBytes()); buf.put(m.a, y * m.w, m.w); }
        buf.rewind();
        b.copyPixelsFromBuffer(buf);
        return b;
    }

    private void collect(PackageManager pm, String category, Map<String, ActivityInfo> into) {
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
            String p = r.activityInfo.packageName;
            if (!p.equals(c.getPackageName()) && !into.containsKey(p)) into.put(p, r.activityInfo);
        }
    }

    Intent intent(Tile t) {
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(t.key);
        return i != null ? i : pm.getLaunchIntentForPackage(t.key);
    }

    private static Bitmap bitmap(Drawable d, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        return b;
    }

    /** The faded wall behind the title: the apps' own colours and marks, painted once into one small bitmap. */
    private static Bitmap mosaic(List<Tile> apps) {
        if (apps.size() < 4) return null;
        int cw = 160, ch = 90, cols = 8, rows = 4;
        Bitmap b = Bitmap.createBitmap(cw * cols, ch * rows, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        android.graphics.RectF r = new android.graphics.RectF();
        for (int y = 0; y < rows; y++) for (int x = 0; x < cols; x++) {
            Tile t = apps.get((y * 5 + x) % apps.size());
            p.setColor(t.color);
            c.drawRect(x * cw, y * ch, x * cw + cw, y * ch + ch, p);
            Bitmap m = t.faces.get(0).mark;
            if (m == null) continue;
            float s = Math.min(cw * .62f / m.getWidth(), ch * .5f / m.getHeight()), w = m.getWidth() * s, h = m.getHeight() * s;
            r.set(x * cw + (cw - w) / 2, y * ch + (ch - h) / 2, x * cw + (cw + w) / 2, y * ch + (ch + h) / 2);
            p.setColor(0x59ffffff);
            c.drawBitmap(m, null, r, p);
        }
        p.setColor(0xff000000);
        p.setShader(new LinearGradient(0, 0, 0, ch * rows, new int[]{0xbe000000, 0xe6000000, 0xff000000}, new float[]{0, .34f, .78f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, cw * cols, ch * rows, p);
        return b;
    }
}
