package dev.prakhar.metro;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What the streaming apps publish for home screens: Android TV's own list of recommended shows.
 * Needs READ_TV_LISTINGS, granted over adb. Without it, or without a network, tiles just show their logos.
 */
final class Shows {
    static final Uri PROGRAMS = Uri.parse("content://android.media.tv/preview_program");
    private static final Uri CHANNELS = Uri.parse("content://android.media.tv/channel");
    private static final Uri NEXT = Uri.parse("content://android.media.tv/watch_next_program");
    private static final int PER_APP = 3, MAX_BYTES = 6 << 20;

    static final class Show {
        String app, channel, title, detail, art, link;
        boolean resume, main;
        int weight;
        float progress;
        Tile.Face face;
    }

    /** Everything the home screen shows from inside the apps. */
    static final class Content {
        final Map<String, List<Tile.Face>> live = new HashMap<>();
        final List<Show> resume = new ArrayList<>(), tonight = new ArrayList<>(), subs = new ArrayList<>(), trend = new ArrayList<>();
        /** Changes when a section would look different. */
        String signature() {
            StringBuilder b = new StringBuilder();
            for (List<Show> l : java.util.Arrays.asList(resume, tonight, subs, trend)) { b.append('|'); for (Show s : l) b.append(s.title).append(s.detail).append(s.art).append(s.link).append(','); }
            return b.toString();
        }
    }

    private static final String NETFLIX = "com.netflix.ninja", PRIME = "com.amazon.amazonvideo.livingroom", HOTSTAR = "in.startv.hotstar", SMARTTUBE = "org.smarttube.stable";

    private final Context c;
    private final android.content.SharedPreferences prefs;
    private final File dir;
    private final Map<String, Bitmap> made = new HashMap<>(); // one picture can be on a live tile and in a section
    private final Set<String> used = new HashSet<>();
    private boolean online;

    Shows(Context c) { this.c = c; prefs = c.getSharedPreferences("metro", 0); dir = new File(c.getCacheDir(), "art"); }

    /** Runs off the main thread. Offline it uses only pictures already saved, so it is quick enough to run before the first frame. */
    Content load(Set<String> packages, boolean online) {
        this.online = online;
        Content out = new Content();
        List<Show> all;
        try { all = query(packages); } catch (RuntimeException e) { return out; } // no listings on this device, or no permission
        dir.mkdirs();
        Map<String, List<Show>> by = new HashMap<>();
        for (Show s : all) { List<Show> l = by.get(s.app); if (l == null) by.put(s.app, l = new ArrayList<>()); l.add(s); }

        Set<String> seen = new HashSet<>();
        if (on("continue")) for (Show s : all) if (s.resume && out.resume.size() < 3 && seen.add(s.app + s.title) && ready(s, false)) out.resume.add(s);

        List<Show> subs = new ArrayList<>();
        for (Show s : by.getOrDefault(SMARTTUBE, Collections.emptyList())) if (s.channel.contains("subscri")) subs.add(s);
        subs.sort((a, b) -> Integer.compare(b.weight, a.weight));
        if (on("subscriptions")) for (Show s : subs) if (out.subs.size() < 6 && seen.add(s.app + s.title) && ready(s, false)) out.subs.add(s);

        Show pick = on("tonight") ? tonight(by, seen) : null;
        if (pick != null) { seen.add(pick.app + pick.title); out.tonight.add(pick); }

        if (on("trending")) { out.trend.addAll(top(by.get(PRIME), seen)); out.trend.addAll(top(by.get(HOTSTAR), seen)); }

        for (Map.Entry<String, List<Show>> e : by.entrySet()) {
            List<Tile.Face> faces = new ArrayList<>();
            for (Show s : pick(e.getValue())) { if (faces.size() == PER_APP) break; if (ready(s, false)) faces.add(s.face); }
            if (!faces.isEmpty()) out.live.put(e.getKey(), faces);
        }
        File[] old = dir.listFiles();
        if (online && old != null && !used.isEmpty()) for (File f : old) if (!used.contains(f.getName())) f.delete();
        return out;
    }

    private boolean on(String part) { return prefs.getBoolean("show." + part, true); }

    private List<Show> top(List<Show> l, Set<String> seen) {
        List<Show> out = new ArrayList<>();
        if (l == null) return out;
        List<Show> in = new ArrayList<>(l);
        in.sort((a, b) -> Integer.compare(b.weight, a.weight));
        for (Show s : in) if (!s.resume && out.size() < 3 && !seen.contains(s.app + s.title) && ready(s, false)) { seen.add(s.app + s.title); out.add(s); }
        return out;
    }

    /** One pick a day: it stays put until tomorrow, or until the app stops listing it. */
    private Show tonight(Map<String, List<Show>> by, Set<String> seen) {
        List<Show> l = new ArrayList<>();
        for (String p : new String[]{NETFLIX, PRIME, HOTSTAR}) for (Show s : by.getOrDefault(p, Collections.emptyList())) if (!s.resume && !seen.contains(s.app + s.title)) l.add(s);
        if (l.isEmpty()) return null;
        long now = System.currentTimeMillis(), day = (now + java.util.TimeZone.getDefault().getOffset(now)) / 86400000L;
        if (prefs.getLong("tonight.day", 0) == day) {
            String was = prefs.getString("tonight.show", "");
            for (Show s : l) if (was.equals(s.app + s.title) && ready(s, true)) return s;
        }
        if (!online) return null; // choose once the pictures can be fetched
        Collections.shuffle(l, new java.util.Random(day));
        for (Show s : l.subList(0, Math.min(4, l.size()))) if (ready(s, true)) {
            prefs.edit().putLong("tonight.day", day).putString("tonight.show", s.app + s.title).apply();
            return s;
        }
        return null;
    }

    /** Makes the show's face. False when its picture can't be had. */
    private boolean ready(Show s, boolean big) {
        if (s.face != null && !big) return true;
        String name = Integer.toHexString(s.art.hashCode()) + "-" + s.art.length();
        Bitmap b = made.get(name + big);
        if (b == null) { b = art(s.art, new File(dir, name), big); if (b == null) return false; made.put(name + big, b); }
        used.add(name);
        Tile.Face f = new Tile.Face();
        f.art = b; f.name = s.title; f.progress = s.progress;
        String d = s.detail;
        if (d != null && s.resume) d = d.replaceFirst("(?i)^continue watching\\s*", "");
        f.small = big ? d : d != null && !d.isEmpty() && d.length() <= 60 ? d : s.resume ? "continue watching" : null;
        s.face = f;
        return true;
    }

    private List<Show> query(Set<String> packages) {
        // The app marks one row as its main one. Watch history stays off the home screen.
        Map<Long, String> names = new HashMap<>();
        Set<Long> main = new HashSet<>();
        try (Cursor q = c.getContentResolver().query(CHANNELS, new String[]{"_id", "display_name", "browsable"}, null, null, null)) {
            while (q != null && q.moveToNext()) {
                names.put(q.getLong(0), q.getString(1) == null ? "" : q.getString(1).toLowerCase(java.util.Locale.ROOT));
                if (q.getInt(2) == 1) main.add(q.getLong(0));
            }
        }
        List<Show> out = new ArrayList<>();
        try { read(NEXT, null, packages, names, main, out); } catch (RuntimeException e) { /* older devices have no such list */ }
        read(PROGRAMS, "channel_id", packages, names, main, out);
        return out;
    }

    private void read(Uri from, String channel, Set<String> packages, Map<Long, String> names, Set<Long> main, List<Show> out) {
        String[] cols = {"package_name", "title", "short_description", "poster_art_uri", "intent_uri", "last_playback_position_millis", "duration_millis", channel == null ? "_id" : "weight", channel == null ? "_id" : channel};
        try (Cursor q = c.getContentResolver().query(from, cols, null, null, null)) {
            while (q != null && q.moveToNext()) {
                Show s = new Show();
                s.app = q.getString(0); s.title = q.getString(1); s.detail = q.getString(2); s.art = q.getString(3); s.link = q.getString(4);
                s.channel = channel == null ? "" : names.getOrDefault(q.getLong(8), "");
                if (!packages.contains(s.app) || s.channel.contains("history") || s.title == null || s.title.isEmpty() || s.art == null || !s.art.startsWith("https://")) continue;
                s.main = channel != null && main.contains(q.getLong(8));
                s.weight = channel == null ? 0 : q.getInt(7);
                s.resume = channel == null || s.link != null && s.link.contains("continueWatching");
                if (s.resume && q.getLong(6) > 0) s.progress = Math.min(1, q.getLong(5) / (float) q.getLong(6));
                out.add(s);
            }
        }
    }

    /** The show's own link, but only if it leads back into the app that published it. */
    static android.content.Intent open(Context c, Show s) {
        try {
            android.content.Intent i = android.content.Intent.parseUri(s.link, s.link.startsWith("intent:") ? android.content.Intent.URI_INTENT_SCHEME : 0);
            i.setSelector(null);
            i.setFlags(0);
            if (i.getComponent() != null ? !i.getComponent().getPackageName().equals(s.app) : false) return null;
            i.setPackage(s.app);
            return i.resolveActivity(c.getPackageManager()) == null ? null : i;
        } catch (java.net.URISyntaxException | RuntimeException e) { return null; }
    }

    /** What you were watching first, then a different few of the app's top picks each time. */
    private static List<Show> pick(List<Show> in) {
        List<Show> l = new ArrayList<>(in);
        boolean any = false;
        for (Show s : l) any |= s.main;
        if (any) l.removeIf(s -> !s.main);
        l.sort((a, b) -> a.resume != b.resume ? (a.resume ? -1 : 1) : Integer.compare(b.weight, a.weight));
        int resume = 0;
        while (resume < l.size() && l.get(resume).resume) resume++;
        List<Show> out = new ArrayList<>(l.subList(0, Math.min(1, resume)));
        List<Show> rest = new ArrayList<>(l.subList(resume, Math.min(l.size(), resume + 12)));
        Collections.shuffle(rest);
        out.addAll(rest);
        return out;
    }

    private Bitmap art(String url, File f, boolean big) {
        if (!f.exists() && (!online || !fetch(url, f))) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int h = M.px(big ? 480 : 217), w = h * 16 / 9;
        if (o.outWidth <= 0 || o.outHeight <= 0) { f.delete(); return null; }
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= w * 3 / 4 && o.outHeight / (o.inSampleSize * 2) >= h * 3 / 4) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap in = BitmapFactory.decodeFile(f.getPath(), o);
        if (in == null) { f.delete(); return null; }
        // Cut to 16:9, which also trims the black bars off YouTube's 4:3 stills.
        int iw = in.getWidth(), ih = in.getHeight(), cw = Math.min(iw, ih * 16 / 9), ch = Math.min(ih, iw * 9 / 16);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        new Canvas(out).drawBitmap(in, new Rect((iw - cw) / 2, (ih - ch) / 2, (iw + cw) / 2, (ih + ch) / 2), new Rect(0, 0, w, h), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG));
        in.recycle();
        return out;
    }

    private static boolean fetch(String url, File f) {
        File part = new File(f.getPath() + ".part");
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(6000); h.setReadTimeout(8000);
            if (h.getResponseCode() != 200) return false;
            int total = 0;
            try (InputStream in = h.getInputStream(); FileOutputStream o = new FileOutputStream(part)) {
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0; ) { total += n; if (total > MAX_BYTES) return false; o.write(b, 0, n); }
            }
            return part.renameTo(f);
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        } finally {
            part.delete();
            if (h != null) h.disconnect();
        }
    }
}
