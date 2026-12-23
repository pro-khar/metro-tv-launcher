package dev.prakhar.metro;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** The home screen: one panorama of tiles, driven by the remote. */
public final class Home extends Activity {
    private static final String[] HEADERS = {"watch", "apps", "system", "continue", "tonight", "subscriptions", "trending"};
    private static final int WATCH = 0, APPS = 1, FEED = 3; // from FEED on, sections stack below the home view
    private static final int GRID_TOP = 226, HEAD_TOP = 134;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Random random = new Random();
    private Apps apps;
    private FrameLayout root, strip, feed;
    private ImageView wall, drop;
    private TextView title, clock, toast;
    private Bits.Ring ring, low; // one for the home view, one for the sections below
    private Bits.Dots dots;
    private Bits.Corners corners;
    private Panel panel;
    private final List<List<Tile>> sections = new ArrayList<>();
    private final TextView[] heads = new TextView[HEADERS.length];
    private final float[] sectionX = new float[HEADERS.length], sectionY = new float[HEADERS.length];
    private Tile focus, editing, storage, memory;
    private float scroll, down, contentW;
    private String last; // where to return to in the home view
    private ValueAnimator scroller;
    private int accent;
    private boolean resumed, leaving, held, loading, pressed;
    private int screenW;

    static boolean isOk(int k) { return k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_BUTTON_A; }
    int accent() { return accent; }

    private final BroadcastReceiver packages = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { ui.removeCallbacks(reload); ui.postDelayed(reload, 1200); } };
    private final BroadcastReceiver time = new BroadcastReceiver() { @Override public void onReceive(Context c, Intent i) { tellTime(); } };
    private final Runnable reload = this::load;
    private final Runnable freshen = this::shows;
    private final android.database.ContentObserver listings = new android.database.ContentObserver(ui) {
        @Override public void onChange(boolean self) { ui.removeCallbacks(freshen); ui.postDelayed(freshen, 15000); } // apps write these in bursts
    };
    private boolean fetching;
    private long fresh;
    private int changes;
    private Shows.Content content = new Shows.Content();

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        screenW = Math.max(dm.widthPixels, dm.heightPixels);
        M.init(this, screenW);
        apps = new Apps(this);
        accent = apps.prefs.getInt("accent", 0xff0050ef);

        root = new FrameLayout(this);
        root.setClipChildren(false);
        wall = new ImageView(this);
        wall.setScaleType(ImageView.ScaleType.FIT_XY);
        wall.setAlpha(0f);
        root.addView(wall, new FrameLayout.LayoutParams((int) (screenW * 1.5f), M.px(540)));
        drop = new ImageView(this);
        drop.setScaleType(ImageView.ScaleType.FIT_XY);
        drop.setAlpha(0f);
        root.addView(drop, new FrameLayout.LayoutParams(-1, M.px(540)));
        title = Panel.label(this, hello(), M.light, 124, 0xffffffff);
        title.setLetterSpacing(-.02f); title.setSingleLine(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(M.px(1400), -2);
        lp.leftMargin = M.px(M.MARGIN - 8); lp.topMargin = M.px(-6);
        title.setPadding(0, 0, 0, M.px(24)); // room for descenders
        root.addView(title, lp);
        head(hello());
        strip = new FrameLayout(this);
        strip.setClipChildren(false);
        root.addView(strip, new FrameLayout.LayoutParams(screenW, -1));
        feed = new FrameLayout(this);
        feed.setClipChildren(false);
        root.addView(feed, new FrameLayout.LayoutParams(screenW, -1));
        clock = Panel.label(this, "", M.semilight, 42, 0xffffffff);
        lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.RIGHT);
        lp.rightMargin = M.px(M.MARGIN); lp.topMargin = M.px(30);
        root.addView(clock, lp);
        dots = new Bits.Dots(this);
        lp = new FrameLayout.LayoutParams(-1, M.px(6), Gravity.CENTER_VERTICAL);
        root.addView(dots, lp);
        toast = Panel.label(this, "", M.semibold, 22, 0xffffffff);
        toast.setPadding(M.px(M.MARGIN), M.px(20), M.px(M.MARGIN), M.px(22));
        toast.setVisibility(View.GONE);
        root.addView(toast, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        panel = new Panel(this);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));
        ring = new Bits.Ring(this); low = new Bits.Ring(this);
        corners = new Bits.Corners(this);
        setContentView(root);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED); f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        try { getContentResolver().registerContentObserver(Shows.PROGRAMS, true, listings); } catch (RuntimeException e) { /* no listings on this device */ }
        tellTime();
        load();
    }

    @Override protected void onDestroy() { super.onDestroy(); unregisterReceiver(packages); getContentResolver().unregisterContentObserver(listings); ui.removeCallbacksAndMessages(null); }

    @Override protected void onResume() {
        super.onResume();
        M.readScale(this);
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED); f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(time, f);
        tellTime();
        resumed = true;
        accent = apps.prefs.getInt("accent", 0xff0050ef); // it may have just been changed in launcher settings
        for (List<Tile> l : sections) for (Tile t : l) if (t.color == 0) t.view.invalidate();
        if (changes != Apps.changes) {
            head(hello());
            if (!sections.isEmpty()) build(sections.get(WATCH), sections.get(APPS), content);
            ui.removeCallbacks(reload); ui.postDelayed(reload, 900);
        }
        if (!sections.isEmpty()) { measureSystem(); enter(); if (android.os.SystemClock.elapsedRealtime() - fresh > 30 * 60000) ui.postDelayed(freshen, 3000); }
    }

    @Override protected void onPause() {
        super.onPause();
        resumed = false; held = pressed = false;
        done();
        unregisterReceiver(time);
        ui.removeCallbacks(live); ui.removeCallbacks(freshen);
    }

    @Override protected void onStop() { super.onStop(); dots.run(false); ui.removeCallbacks(giveUp); }

    /** Home pressed while already home: go back to the start. */
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        panel.close(); done();
        if (!sections.isEmpty() && !leaving) first();
    }

    private void tellTime() {
        Date d = new Date();
        clock.setText(DateFormat.getTimeFormat(this).format(d).toLowerCase(Locale.getDefault()));
    }

    // ---------------------------------------------------------------- content
    private void load() {
        if (loading) { ui.postDelayed(reload, 500); return; }
        loading = true;
        changes = Apps.changes;
        new Thread(() -> {
            List<List<Tile>> s = apps.load();
            Shows.Content found = new Shows(this).load(streaming(s), false);
            ui.post(() -> { loading = false; if (!isDestroyed()) { liven(s.get(0), found); liven(s.get(1), found); build(s.get(0), s.get(1), found); } });
        }, "apps").start();
    }

    private static java.util.Set<String> streaming(List<List<Tile>> s) {
        java.util.Set<String> keys = new java.util.HashSet<>();
        for (List<Tile> l : s) for (Tile t : l) if (t.watch) keys.add(t.key);
        return keys;
    }

    private static void liven(List<Tile> l, Shows.Content found) {
        for (Tile t : l) {
            List<Tile.Face> f = found.live.get(t.key);
            if (f == null) continue; // nothing new: keep what is there
            Tile.Face front = t.faces.get(0);
            t.faces.clear(); t.faces.add(front); t.faces.addAll(f);
            if (t.view != null) t.view.invalidate();
        }
    }

    /** Tiles that open a show instead of an app. */
    private List<Tile> tiles(String part, List<Shows.Show> shows, List<Tile> watch, List<Tile> others) {
        List<Tile> out = new ArrayList<>();
        if (!apps.on(part)) return out;
        for (Shows.Show s : shows) {
            Tile app = null;
            for (Tile t : watch) if (t.key.equals(s.app)) app = t;
            for (Tile t : others) if (t.key.equals(s.app)) app = t;
            if (app == null) continue;
            Tile t = new Tile("show." + s.app + "." + s.title, s.title);
            t.size = M.WIDE; t.feed = true; t.tall = part.equals("tonight"); t.color = app.color; t.tiny = app.tiny;
            t.faces.add(s.face);
            t.open = () -> { Intent i = s.link == null ? null : Shows.open(this, s); launch(i != null ? i : apps.intent(new Tile(s.app, ""))); };
            out.add(t);
        }
        return out;
    }

    private void build(List<Tile> watch, List<Tile> others, Shows.Content found) {
        content = found;
        boolean again = !sections.isEmpty();
        String keep = focus != null ? focus.key : null;
        done();
        for (List<Tile> old : sections) for (Tile t : old) if (t.view != null) t.view.stop();
        strip.removeAllViews(); feed.removeAllViews();
        sections.clear();
        others.removeIf(t -> !t.app);
        Tile every = sys("go.apps", "all apps", 0, () -> launch(new Intent(this, AllApps.class)));
        Tile.Face list = new Tile.Face(); list.glyph = getDrawable(R.drawable.ic_list); every.faces.add(list);
        others.add(every);
        sections.add(watch); sections.add(others); sections.add(system());
        sections.add(tiles("continue", found.resume, watch, others)); sections.add(tiles("tonight", found.tonight, watch, others));
        sections.add(tiles("subscriptions", found.subs, watch, others)); sections.add(tiles("trending", found.trend, watch, others));
        for (List<Tile> l : sections) for (Tile t : l) {
            if (t.app) t.open = () -> launch(apps.intent(t));
            t.view = new TileView(this, this, t);
            t.view.setOnClickListener(v -> { if (!leaving) { focus(t, true); t.open.run(); } });
            (t.feed ? feed : strip).addView(t.view);
        }
        for (int k = 0; k < HEADERS.length; k++) {
            heads[k] = Panel.label(this, HEADERS[k], M.light, 72, 0xffffffff);
            heads[k].setLetterSpacing(-.01f);
            heads[k].setPadding(0, 0, M.px(6), M.px(16));
            M.perspective(heads[k], 1100);
            (k < FEED ? strip : feed).addView(heads[k], new FrameLayout.LayoutParams(-2, -2));
        }
        strip.addView(ring, new FrameLayout.LayoutParams(-1, -1)); feed.addView(low, new FrameLayout.LayoutParams(-1, -1));
        strip.addView(corners, new FrameLayout.LayoutParams(-1, -1));
        measureSystem();
        place(false);
        wall.setImageBitmap(apps.mosaic);
        wall.animate().alpha(1).setDuration(M.ms(1200)).start();
        focus = null;
        for (List<Tile> l : sections) for (Tile t : l) if (t.key.equals(keep)) focus = t;
        if (focus == null) for (List<Tile> l : sections) if (!l.isEmpty()) { focus = l.get(0); break; }
        focus(focus, false);
        if (resumed && !leaving) { if (again) ui.postDelayed(live, 4000); else enter(); }
        if (again) { rim().animate().cancel(); rim().setAlpha(1); }
        ui.removeCallbacks(freshen); ui.postDelayed(freshen, 1500); // after the entrance has played
    }

    /** Puts the apps' own shows on their live tiles. */
    private void shows() {
        ui.removeCallbacks(freshen);
        if (fetching || !resumed) { fresh = fetching ? fresh : 0; if (fetching) ui.postDelayed(freshen, 5000); return; }
        fetching = true;
        java.util.Set<String> keys = streaming(sections);
        new Thread(() -> {
            Shows.Content found = new Shows(this).load(keys, true);
            ui.post(() -> {
                fetching = false;
                fresh = android.os.SystemClock.elapsedRealtime();
                if (isDestroyed() || sections.isEmpty()) return;
                if (loading || leaving || editing != null || panel.isOpen() || !resumed) { fresh = 0; ui.removeCallbacks(freshen); if (resumed) ui.postDelayed(freshen, 5000); return; }
                liven(sections.get(WATCH), found); liven(sections.get(APPS), found);
                if (!found.signature().equals(content.signature())) { build(sections.get(WATCH), sections.get(APPS), found); ui.removeCallbacks(freshen); }
                ui.postDelayed(freshen, 30 * 60000L);
            });
        }, "shows").start();
    }

    private Tile sys(String key, String title, int color, Runnable open) { Tile t = new Tile(key, title); t.color = color; t.open = open; return t; }
    private static Tile.Face big(String text, int count, String small) { Tile.Face f = new Tile.Face(); f.text = text; f.count = count; f.small = small; return f; }

    private List<Tile> system() {
        List<Tile> l = new ArrayList<>();
        Tile t = sys("sys.settings", "settings", 0, () -> launch(new Intent(Settings.ACTION_SETTINGS)));
        Tile.Face f = new Tile.Face(); f.glyph = getDrawable(R.drawable.ic_settings); t.faces.add(f);
        l.add(t);
        t = sys("sys.network", "network", 0, () -> launch(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        t.faces.add(big("wi-fi", -1, null));
        l.add(t);
        memory = sys("sys.memory", "memory", M.STEEL, () -> launch(new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)));
        memory.slide = true; l.add(memory);
        storage = sys("sys.storage", "storage", M.STEEL, () -> launch(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)));
        l.add(storage);
        t = sys("go.launcher", "launcher settings", 0, () -> launch(new Intent(this, Prefs.class)));
        f = new Tile.Face(); f.glyph = getDrawable(R.drawable.ic_start); t.faces.add(f);
        l.add(t);
        return l;
    }

    private void measureSystem() {
        if (storage == null) return;
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        double gb = 1e9;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
        storage.faces.clear();
        storage.faces.add(big(String.format(Locale.US, "%.1f", s.getAvailableBytes() / gb), -1, "GB free"));
        storage.faces.add(big(null, (int) (100 - 100 * s.getAvailableBytes() / Math.max(1, s.getTotalBytes())), "percent used"));
        memory.faces.clear();
        memory.faces.add(big(null, (int) (m.availMem >> 20), "MB free"));
        memory.faces.add(big(null, (int) (100 - 100 * m.availMem / Math.max(1, m.totalMem)), "percent used"));
    }

    // ---------------------------------------------------------------- layout
    /** Packs tiles column by column into four small rows. With glide, tiles travel to their new places. */
    private void place(boolean glide) {
        int step = M.SMALL + M.GAP;
        float x0 = M.MARGIN;
        for (int k = 0; k < FEED; k++) {
            boolean[][] used = new boolean[200][4];
            int cols = 0;
            for (Tile t : sections.get(k)) {
                t.section = k;
                int w = t.cols(), h = t.rows();
                spot:
                for (int c = 0; ; c++) for (int r = 0; r + h <= 4; r += h) {
                    boolean free = true;
                    for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) free &= !used[c + i][r + j];
                    if (!free) continue;
                    for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) used[c + i][r + j] = true;
                    float ox = t.at.left, oy = t.at.top; boolean had = t.at.width() > 0;
                    float left = M.u(x0 + c * step), top = M.u(GRID_TOP + r * step);
                    t.at.set(left, top, left + M.u(t.size), top + M.u(h == 1 ? M.SMALL : M.MEDIUM));
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Math.round(t.at.width()), Math.round(t.at.height()));
                    lp.leftMargin = Math.round(left); lp.topMargin = Math.round(top);
                    t.view.setLayoutParams(lp);
                    if (glide && had && (ox != left || oy != top)) {
                        t.view.setTranslationX(ox - left + t.view.getTranslationX());
                        t.view.setTranslationY(oy - top + t.view.getTranslationY());
                        t.view.animate().translationX(0).translationY(0).setStartDelay(0).setDuration(M.ms(350)).setInterpolator(M.EASE).start();
                    }
                    cols = Math.max(cols, c + w);
                    break spot;
                }
            }
            sectionX[k] = x0;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) heads[k].getLayoutParams();
            lp.leftMargin = M.px(x0 - 4); lp.topMargin = M.px(HEAD_TOP - 9);
            heads[k].setLayoutParams(lp);
            boolean any = !sections.get(k).isEmpty();
            heads[k].setVisibility(any ? View.VISIBLE : View.GONE);
            if (any) x0 += Math.max(cols * step - M.GAP, 250) + 48;
        }
        contentW = M.u(x0);
        strip.getLayoutParams().width = Math.max(screenW, (int) contentW);
        strip.requestLayout();
        stack();
    }

    private static final int SHOW_W = 386, SHOW_H = 217; // three across, at the shape the pictures come in

    /** The sections below: one under another, three shows to a row. Empty ones take no room. */
    private void stack() {
        float y = 744; // just past the bottom edge, so the home view looks complete by itself
        for (int k = FEED; k < sections.size(); k++) {
            List<Tile> l = sections.get(k);
            heads[k].setVisibility(l.isEmpty() ? View.GONE : View.VISIBLE);
            if (l.isEmpty()) continue;
            sectionY[k] = y;
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) heads[k].getLayoutParams();
            lp.leftMargin = M.px(M.MARGIN - 4); lp.topMargin = M.px(y - 9);
            heads[k].setLayoutParams(lp);
            y += GRID_TOP - HEAD_TOP + 28; // room under the g in tonight
            int col = 0; Tile before = null; float h = SHOW_H;
            for (Tile t : l) {
                t.section = k;
                if (before != null && (col == 3 || before.tiny != t.tiny)) { col = 0; y += h + M.GAP; } // each app starts its own row
                float w = t.tall ? 3 * SHOW_W + 2 * M.GAP : SHOW_W, x = M.MARGIN + col * (SHOW_W + M.GAP);
                h = t.tall ? 440 : SHOW_H;
                t.at.set(M.u(x), M.u(y), M.u(x + w), M.u(y + h));
                lp = new FrameLayout.LayoutParams(Math.round(t.at.width()), Math.round(t.at.height()));
                lp.leftMargin = Math.round(t.at.left); lp.topMargin = Math.round(t.at.top);
                t.view.setLayoutParams(lp);
                before = t; col++;
            }
            y += h + 40;
        }
        feed.getLayoutParams().height = Math.max(M.px(720), M.px(y));
        feed.requestLayout();
    }

    private Bits.Ring rim() { return focus != null && focus.feed ? low : ring; }

    private void focus(Tile t, boolean glide) {
        if (t == null) return;
        boolean crossed = focus != null && focus.feed != t.feed;
        focus = t;
        if (!t.feed) last = t.key;
        rim().to(t.at, glide && !crossed);
        if (crossed) {
            Bits.Ring other = t.feed ? ring : low;
            other.animate().alpha(0).setStartDelay(0).setDuration(M.ms(120)).start();
            rim().animate().alpha(1).setStartDelay(glide ? M.ms(150) : 0).setDuration(M.ms(200)).start();
        }
        if (!panel.isOpen()) t.view.requestFocus();
        if (t.feed) { scrollTo(scroll, M.u(sectionY[t.section] - 26), glide); ui.removeCallbacks(backdrop); ui.postDelayed(backdrop, 420); return; }
        float want = M.u(sectionX[t.section] - M.MARGIN), room = screenW - M.u(96);
        if (t.at.right - want > room) want = t.at.right - room;
        want = Math.max(0, Math.min(want, Math.max(0, contentW - screenW)));
        scrollTo(want, 0, glide);
        ui.removeCallbacks(backdrop); ui.postDelayed(backdrop, 420); // once the ring has settled
    }

    /** The chosen show's picture fades in behind the heading; the wall of apps comes back for everything else. */
    private final Runnable backdrop = this::backdrop;
    private android.graphics.Bitmap behind;

    private void backdrop() {
        if (focus == null || focus.view == null || leaving) return;
        android.graphics.Bitmap art = focus.feed ? focus.view.art() : null; // the home view keeps its wall of apps
        if (art == behind) return;
        behind = art;
        drop.animate().cancel();
        if (art == null) { wall.setVisibility(View.VISIBLE); drop.animate().alpha(0).setDuration(M.ms(400)).setInterpolator(null).withEndAction(() -> drop.setImageBitmap(null)).start(); return; }
        android.graphics.Bitmap b = shaded(art, focus.key.contains("smarttube")); // video stills are full of lettering: soften them
        Runnable in = () -> { drop.setImageBitmap(b); drop.animate().alpha(1).setDuration(M.ms(500)).setInterpolator(null).withEndAction(() -> wall.setVisibility(View.INVISIBLE)).start(); };
        if (drop.getAlpha() == 0) in.run();
        else { wall.setVisibility(View.VISIBLE); drop.animate().alpha(0).setDuration(M.ms(180)).setInterpolator(null).withEndAction(in).start(); }
    }

    /** Darkened once, in a small bitmap, so showing it costs one plain draw. */
    private static android.graphics.Bitmap shaded(android.graphics.Bitmap art, boolean soft) {
        int w = 640, h = 270;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        android.graphics.Rect all = new android.graphics.Rect(0, 0, w, h), part = new android.graphics.Rect(0, art.getHeight() * 14 / 100, art.getWidth(), art.getHeight() * 89 / 100); // below any badge
        if (soft) { // shrink in steps, then stretch back
            android.graphics.Bitmap s = art;
            for (int k : new int[]{160, 64, 28}) s = android.graphics.Bitmap.createScaledBitmap(s, k, k * 9 / 16, true);
            s = android.graphics.Bitmap.createScaledBitmap(s, 112, 63, true);
            part.set(0, 0, 112, 47); art = s;
        }
        c.drawBitmap(art, part, all, p);
        p.setShader(new android.graphics.LinearGradient(0, 0, 0, h, new int[]{0x80000000, 0xa6000000, 0xf2000000, 0xff000000}, new float[]{0, .35f, .72f, 1}, android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        return b;
    }

    private void first() { for (List<Tile> l : sections) if (!l.isEmpty()) { focus(l.get(0), true); return; } }

    private void scrollTo(float x, float y, boolean glide) {
        if (scroller != null) scroller.cancel();
        if (!glide || M.still()) { scrolled(x, y); return; }
        if (x == scroll && y == down) return;
        final float x0 = scroll, y0 = down;
        scroller = ValueAnimator.ofFloat(0, 1).setDuration(M.ms(550));
        scroller.setInterpolator(M.EASE);
        scroller.addUpdateListener(a -> { float t = (float) a.getAnimatedValue(); scrolled(x0 + (x - x0) * t, y0 + (y - y0) * t); });
        scroller.start();
    }

    /** Sideways, three layers at three speeds: tiles, title, wall. Downwards, everything but the wall and clock. */
    private void scrolled(float x, float y) {
        scroll = x; down = y;
        strip.setTranslationX(-x); strip.setTranslationY(-y);
        feed.setTranslationY(-y);
        title.setTranslationX(-x * .42f); title.setTranslationY(-y);
        wall.setTranslationX(-Math.min(x * .16f, screenW * .5f));
    }

    // ---------------------------------------------------------------- arriving and leaving
    private boolean visible(Tile t) {
        if (t.at.bottom < down || t.at.top > down + M.u(720)) return false;
        return t.feed || t.at.right > scroll - M.u(20) && t.at.left < scroll + screenW;
    }

    private List<Tile> onScreen() {
        List<Tile> l = new ArrayList<>();
        for (List<Tile> s : sections) for (Tile t : s) if (visible(t)) l.add(t);
        Collections.sort(l, (a, b) -> a.at.left != b.at.left ? Float.compare(a.at.left, b.at.left) : Float.compare(a.at.top, b.at.top));
        return l;
    }

    private void swing(View v, int i) {
        v.animate().cancel();
        v.setPivotX(-M.u(40)); v.setPivotY(v.getLayoutParams().height > 0 ? v.getLayoutParams().height / 2f : M.u(40));
        v.animate().rotationY(0).alpha(1).translationX(0).setStartDelay(M.ms(Math.min(i, 14) * 35L)).setDuration(M.ms(550)).setInterpolator(M.EASE).withEndAction(() -> v.setLayerType(View.LAYER_TYPE_NONE, null)).start();
    }

    private static void poise(View v) {
        v.setLayerType(View.LAYER_TYPE_HARDWARE, null); // turning a finished picture is far cheaper than redrawing it tilted
        v.setRotationX(0); v.setRotationY(-72); v.setAlpha(0); v.setTranslationX(M.u(40)); v.setTranslationY(0); v.setScaleX(1); v.setScaleY(1);
    }

    /** Hides the pieces, lets the window settle while pictures load to the GPU, then starts the motion. */
    private void enter() {
        leaving = false;
        dots.run(false);
        ui.removeCallbacks(live); ui.removeCallbacks(giveUp); ui.removeCallbacks(feather);
        title.animate().cancel(); title.setAlpha(0);
        ring.animate().cancel(); ring.setAlpha(0); low.animate().cancel(); low.setAlpha(0);
        for (TextView h : heads) { h.animate().cancel(); poise(h); }
        for (List<Tile> s : sections) for (Tile t : s) {
            t.view.stop();
            if (!visible(t)) { still(t.view); continue; }
            poise(t.view);
            for (Tile.Face f : t.faces) { if (f.icon != null) f.icon.prepareToDraw(); if (f.mark != null) f.mark.prepareToDraw(); if (f.art != null) f.art.prepareToDraw(); }
        }
        root.postOnAnimation(() -> root.postOnAnimation(() -> ui.postDelayed(feather, 60)));
    }

    private final Runnable feather = this::feather;

    /** Turnstile feather: each piece swings in around its left edge, one after another. */
    private void feather() {
        if (!resumed || leaving) return;
        for (TextView h : heads) h.buildLayer();
        for (Tile t : onScreen()) t.view.buildLayer();
        float rest = -scroll * .42f;
        title.setTranslationX(rest + M.u(220));
        title.animate().translationX(rest).alpha(1).setStartDelay(0).setDuration(M.ms(900)).setInterpolator(M.EASE).start();
        clock.animate().alpha(1).setStartDelay(0).setDuration(M.ms(400)).start();
        for (int k = 0; k < heads.length; k++) swing(heads[k], k * 3);
        int i = 2;
        for (Tile t : onScreen()) { swing(t.view, i); t.view.countUp(i * 35L); i++; }
        rim().animate().alpha(1).setStartDelay(M.ms(450)).setDuration(M.ms(250)).start();
        ui.postDelayed(live, 4000);
    }

    private static void still(View v) { v.setLayerType(View.LAYER_TYPE_NONE, null); v.setRotationY(0); v.setRotationX(0); v.setAlpha(1); v.setTranslationX(0); v.setTranslationY(0); v.setScaleX(1); v.setScaleY(1); }

    private void swingOut(View v, long delay) {
        v.animate().cancel();
        v.setRotationX(0); v.setPivotX(-M.u(40)); v.setPivotY(v.getHeight() / 2f);
        v.animate().rotationY(78).alpha(0).translationX(-M.u(10)).setStartDelay(M.ms(delay)).setDuration(M.ms(200)).setInterpolator(M.EASE_OUT).withLayer().withEndAction(null).start();
    }

    /** Everything turns away, the chosen tile last, then the app opens. */
    private void launch(Intent i) {
        if (leaving) return;
        if (i == null || i.resolveActivity(getPackageManager()) == null) { say("That app can't be opened. It may have been removed or turned off."); return; }
        leaving = true;
        ui.removeCallbacks(live);
        int n = 0;
        for (Tile t : onScreen()) if (t != focus) swingOut(t.view, Math.min(n++, 8) * 18L);
        for (TextView h : heads) swingOut(h, 40);
        title.animate().alpha(0).setStartDelay(0).setDuration(M.ms(200)).start();
        clock.animate().alpha(0).setStartDelay(0).setDuration(M.ms(200)).start();
        rim().animate().alpha(0).setStartDelay(0).setDuration(M.ms(120)).start();
        swingOut(focus.view, 220);
        ui.postDelayed(() -> {
            if (!resumed) { leaving = false; return; }
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
                overridePendingTransition(0, 0);
                dots.run(true);
                ui.postDelayed(giveUp, 12000);
            } catch (RuntimeException e) { enter(); say("That app didn't open. Try again."); }
        }, M.still() ? 0 : 430);
    }

    private final Runnable giveUp = () -> { if (resumed && leaving) enter(); };

    // ---------------------------------------------------------------- live tiles: one turns at a time
    private final Runnable live = new Runnable() {
        @Override public void run() {
            ui.removeCallbacks(this);
            if (!resumed || leaving) return;
            if (editing == null && !panel.isOpen() && !pressed && (scroller == null || !scroller.isRunning())) {
                List<Tile> l = onScreen();
                l.removeIf(t -> t.faces.size() < 2 || t.size == M.SMALL);
                if (!l.isEmpty()) l.get(random.nextInt(l.size())).view.next();
            }
            ui.postDelayed(this, 2600 + random.nextInt(2000));
        }
    };

    // ---------------------------------------------------------------- remote control
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean dir = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!dir && !isOk(k) && k != KeyEvent.KEYCODE_BACK && k != KeyEvent.KEYCODE_MENU) return super.dispatchKeyEvent(e);
        if (panel.isOpen()) { panel.key(e); return true; }
        if (leaving || focus == null) return true;
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (editing != null) { if (down) edit(k, e.getRepeatCount()); else pressed = false; return true; }
        if (dir) { if (down) go(k); return true; }
        if (k == KeyEvent.KEYCODE_BACK) { if (down && e.getRepeatCount() == 0) first(); return true; }
        if (k == KeyEvent.KEYCODE_MENU) { if (down && editing == null) lift(focus); return true; }
        if (down) {
            if (e.getRepeatCount() == 0) { held = false; pressed = true; press(focus.view, true); }
            else if (!held && pressed && editing == null && focus.app && (e.isLongPress() || e.getEventTime() - e.getDownTime() > 500)) { held = true; press(focus.view, false); lift(focus); }
        } else if (pressed) {
            pressed = false;
            press(focus.view, false);
            if (!held) focus.open.run();
        }
        return true;
    }

    /** Pushed in under the thumb, back out in 100ms. */
    private void press(View v, boolean in) {
        if (v.getRotationY() != 0 || v.getRotationX() != 0) return;
        v.setPivotX(v.getWidth() / 2f); v.setPivotY(v.getHeight() / 2f);
        float s = in ? .94f : 1;
        v.animate().scaleX(s).scaleY(s).setStartDelay(0).setDuration(M.ms(100)).setInterpolator(null).withEndAction(null).start();
    }

    private Tile toward(int k, boolean appsOnly) {
        Tile best = null; float score = Float.MAX_VALUE;
        RectF a = focus.at;
        for (List<Tile> s : sections) for (Tile t : s) {
            if (t == focus || t.feed != focus.feed || appsOnly && !t.app) continue;
            RectF b = t.at;
            boolean across = k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
            float gap = k == KeyEvent.KEYCODE_DPAD_RIGHT ? b.left - a.right : k == KeyEvent.KEYCODE_DPAD_LEFT ? a.left - b.right
                : k == KeyEvent.KEYCODE_DPAD_DOWN ? b.top - a.bottom : a.top - b.bottom;
            if (gap < -1) continue;
            float miss = across ? Math.max(b.top - a.bottom, a.top - b.bottom) : Math.max(b.left - a.right, a.left - b.right);
            if (miss > 0 && across == t.feed) continue; // above: no sideways drift going up or down. Below: none going left or right
            float skew = across ? Math.abs(b.top - a.top) : Math.abs(b.left - a.left);
            float v = t.feed ? gap * 10 + Math.max(0, miss) + skew * .2f : gap + Math.max(0, miss) * 4 + skew * .2f;
            if (v < score) { score = v; best = t; }
        }
        return best;
    }

    private void go(int k) {
        Tile t = toward(k, false);
        if (t == null && k == KeyEvent.KEYCODE_DPAD_DOWN && !focus.feed) { // off the bottom of the home view
            float x = focus.at.left - scroll;
            for (int s = FEED; s < sections.size() && t == null; s++) {
                float top = sections.get(s).isEmpty() ? 0 : sections.get(s).get(0).at.top;
                for (Tile o : sections.get(s)) if (o.at.top == top && (t == null || Math.abs(o.at.left - x) < Math.abs(t.at.left - x))) t = o;
            }
        } else if (t == null && k == KeyEvent.KEYCODE_DPAD_UP && focus.feed) {
            for (int s = 0; s < FEED; s++) for (Tile o : sections.get(s)) if (t == null || o.key.equals(last)) t = o;
        }
        if (t != null) focus(t, true);
    }

    // ---------------------------------------------------------------- changing a tile, on the tile
    /** Long greetings shrink to stop short of the clock, and stay on the same baseline. */
    private void head(String s) {
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, M.u(124));
        float size = 124 * Math.min(1, M.u(980) / Math.max(1, title.getPaint().measureText(s)));
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, M.u(size));
        title.setPadding(0, M.px((124 - size) * 1.05f), 0, M.px(24));
        title.setText(s);
    }
    private String hello() { return apps.on("greeting") ? apps.greeting() : ""; }
    private static final String[] SAYS = {"move", "unpin", "app info", "resize"};

    /** The tile stays; the others sink back; four round buttons appear on its corners. */
    private void lift(Tile t) {
        if (!t.app) return;
        pressed = false;
        editing = t;
        for (List<Tile> l : sections) for (Tile o : l) if (o != t) {
            o.view.setPivotX(o.at.width() / 2); o.view.setPivotY(o.at.height() / 2);
            o.view.animate().alpha(.4f).scaleX(.9f).scaleY(.9f).setStartDelay(0).setDuration(M.ms(300)).setInterpolator(M.EASE).start();
        }
        t.view.stop();
        t.view.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(0).setDuration(M.ms(150)).setInterpolator(M.EASE).start();
        t.view.bringToFront(); corners.bringToFront();
        ring.animate().alpha(0).setStartDelay(0).setDuration(M.ms(120)).start();
        corners.shrinks = t.size == M.WIDE;
        corners.show(t.at);
        choose(Bits.Corners.MOVE);
    }

    private void choose(int i) {
        corners.at = i;
        corners.invalidate();
        head(corners.carrying ? "moving" : SAYS[i]); // the heading says what the button does, the tile stays clean
        editing.view.announceForAccessibility(SAYS[i]);
    }

    private void edit(int k, int repeat) {
        boolean ok = isOk(k), back = k == KeyEvent.KEYCODE_BACK;
        if ((ok || back) && repeat > 0) return;
        if (corners.carrying) {
            if (ok || back) { corners.carrying = false; apps.order(sections.get(WATCH), sections.get(APPS)); choose(Bits.Corners.MOVE); }
            else shift(k);
            return;
        }
        int i = corners.at;
        if (back || k == KeyEvent.KEYCODE_MENU) done();
        else if (k == KeyEvent.KEYCODE_DPAD_LEFT) choose(i & 2);
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) choose(i | 1);
        else if (k == KeyEvent.KEYCODE_DPAD_UP) choose(i & 1);
        else if (k == KeyEvent.KEYCODE_DPAD_DOWN) choose(i | 2);
        else if (ok) {
            Tile t = editing;
            if (i == Bits.Corners.MOVE) { corners.carrying = true; choose(i); }
            else if (i == Bits.Corners.SIZE) {
                t.size = t.size == M.MEDIUM ? M.WIDE : t.size == M.WIDE ? M.SMALL : M.MEDIUM; // the same round as on the phone
                corners.shrinks = t.size == M.WIDE;
                apps.size(t); place(true); focus(t, true); corners.follow(t.at); t.view.invalidate();
            } else if (i == Bits.Corners.HIDE) {
                Tile near = toward(KeyEvent.KEYCODE_DPAD_LEFT, true);
                if (near == null) near = toward(KeyEvent.KEYCODE_DPAD_RIGHT, true);
                done(); apps.pin(t.key, false); say(t.title + " is off the home screen. Find it in all apps.");
                if (near != null) focus(near, true);
                load();
            } else { done(); launch(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + t.key))); }
        }
    }

    private void shift(int k) {
        Tile to = toward(k, true);
        if (to == null) return;
        List<Tile> from = sections.get(editing.section), into = sections.get(to.section);
        int i = into.indexOf(to);
        from.remove(editing);
        into.add(Math.min(i, into.size()), editing);
        place(true);
        focus(editing, true);
        corners.follow(editing.at);
    }

    /** Puts everything back as it was, with any changes kept. */
    private void done() {
        if (editing == null) return;
        head(hello());
        editing = null;
        corners.carrying = false;
        corners.hide();
        apps.order(sections.get(WATCH), sections.get(APPS));
        for (List<Tile> l : sections) for (Tile o : l) o.view.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(0).setDuration(M.ms(300)).setInterpolator(M.EASE).start();
        ring.animate().alpha(1).setStartDelay(0).setDuration(M.ms(200)).start();
    }

    // ---------------------------------------------------------------- the strip that slides down from the top
    private final Runnable untoast = () -> toast(null, false);
    private void say(String s) { toast(s, false); ui.postDelayed(untoast, 5000); }

    private void toast(String s, boolean stay) {
        ui.removeCallbacks(untoast);
        toast.animate().cancel();
        if (s == null) { toast.animate().translationY(-M.u(90)).setDuration(M.ms(450)).setInterpolator(M.EASE).withEndAction(() -> toast.setVisibility(View.GONE)).start(); return; }
        toast.setText(s); toast.setBackgroundColor(accent);
        toast.setVisibility(View.VISIBLE); toast.setTranslationY(-M.u(90));
        toast.animate().translationY(0).setDuration(M.ms(450)).setInterpolator(M.EASE).withEndAction(null).start();
    }
}
