package dev.prakhar.metro;

import android.content.Context;
import android.graphics.Typeface;
import android.provider.Settings;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** Metro constants: the design system's tokens and flacwright's motion curves. Design canvas is 1280 x 720 units. */
final class M {
    static final Interpolator EASE = new PathInterpolator(.1f, .9f, .2f, 1f);      // fast start, long settle
    static final Interpolator EASE_OUT = new PathInterpolator(.7f, 0f, 1f, .5f);   // leaving the screen
    static final Interpolator EASE_IN = new PathInterpolator(.42f, 0f, 1f, 1f);
    static final int SMALL = 99, MEDIUM = 210, WIDE = 432, GAP = 12, MARGIN = 48;
    static final int CHROME = 0xff1f1f1f, SUBTLE = 0x99ffffff, STEEL = 0xff647687;
    static final String[] ACCENT_NAMES = {"lime", "green", "emerald", "teal", "cyan", "cobalt", "indigo", "violet", "pink", "magenta",
        "crimson", "red", "orange", "amber", "yellow", "brown", "olive", "steel", "mauve", "taupe"};
    static final int[] ACCENTS = {0xffa4c400, 0xff60a917, 0xff008a00, 0xff00aba9, 0xff1ba1e2, 0xff0050ef, 0xff6a00ff, 0xffaa00ff, 0xfff472d0, 0xffd80073,
        0xffa20025, 0xffe51400, 0xfffa6800, 0xfff0a30a, 0xffe3c800, 0xff825a2c, 0xff6d8764, 0xff647687, 0xff76608a, 0xff87794e};

    static Typeface light, semilight, regular, semibold;
    static float unit = 1.5f;
    static int dpi = 320;
    private static float animScale = 1f;

    static void init(Context c, int width) {
        unit = width / 1280f;
        dpi = c.getResources().getDisplayMetrics().densityDpi;
        if (light == null) {
            light = font(c, "Light");
            semilight = font(c, "Semilight");
            regular = font(c, "Regular");
            semibold = font(c, "Semibold");
        }
        readScale(c);
    }

    /** Segoe UI when this build has it (it is licensed, so it stays out of the repo); else Selawik, its free twin. */
    private static Typeface font(Context c, String weight) {
        try { return Typeface.createFromAsset(c.getAssets(), "fonts/SegoeUI-" + weight + ".ttf"); }
        catch (RuntimeException e) { return Typeface.createFromAsset(c.getAssets(), "fonts/Selawik-" + weight + ".ttf"); }
    }

    static void readScale(Context c) {
        animScale = Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
    }

    static float u(float v) { return v * unit; }
    static int px(float v) { return Math.round(v * unit); }

    /** The system animation scale speeds up other apps; Metro motion is already timed, so undo it. 0 still means no motion. */
    static long ms(long d) { return animScale <= 0 ? 0 : (long) (d / animScale); }
    static boolean still() { return animScale <= 0; }

    /** CSS perspective(units) as a View camera distance. */
    static void perspective(View v, float units) { v.setCameraDistance(u(units) * dpi / 72f); }
}
