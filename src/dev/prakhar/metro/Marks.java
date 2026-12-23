package dev.prakhar.metro;

/**
 * Turns an app's own artwork into a Windows-style tile: one flat colour and a white mark.
 * Plain arrays only, so it can be tried out on a computer as well as on the TV.
 */
final class Marks {
    /** A white shape: one byte of coverage per pixel. */
    static final class Mark {
        final int w, h; final byte[] a;
        Mark(int w, int h, byte[] a) { this.w = w; this.h = h; this.a = a; }
        float aspect() { return w / (float) h; }
    }

    private static int r(int p) { return p >> 16 & 255; }
    private static int g(int p) { return p >> 8 & 255; }
    private static int b(int p) { return p & 255; }
    private static float ramp(float v, float lo, float hi) { return v <= lo ? 0 : v >= hi ? 1 : (v - lo) / (hi - lo); }

    /** The strongest colour family in the icon, ignoring white, black and grey, dark enough to carry white. */
    static int color(int[] px) {
        float[] weight = new float[24];
        float[][] sum = new float[24][4];
        float seen = 0;
        for (int p : px) {
            float al = (p >>> 24) / 255f;
            if (al < .5f) continue;
            seen++;
            int r = r(p), g = g(p), b = b(p), max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), c = max - min;
            if (c < 40) continue;
            float hue = max == r ? ((g - b) / (float) c + 6) % 6 : max == g ? (b - r) / (float) c + 2 : (r - g) / (float) c + 4;
            int k = (int) (hue * 4) % 24;
            float w = c / 255f, w2 = w * w * w;
            weight[k] += w;
            sum[k][0] += r * w2; sum[k][1] += g * w2; sum[k][2] += b * w2; sum[k][3] += w2;
        }
        int best = -1; float top = 0;
        for (int k = 0; k < 24; k++) {
            float w = weight[k] + .6f * (weight[(k + 1) % 24] + weight[(k + 23) % 24]);
            if (weight[k] > 0 && w > top) { top = w; best = k; }
        }
        if (best < 0 || top < seen * .02f) return 0xff3c3c3c;
        float n = sum[best][3], r = sum[best][0] / n, g = sum[best][1] / n, b = sum[best][2] / n;
        while (contrast(r, g, b) < 3.3f) { r *= .96f; g *= .96f; b *= .96f; }
        return 0xff000000 | Math.round(r) << 16 | Math.round(g) << 8 | Math.round(b);
    }

    private static float contrast(float r, float g, float b) { return 1.05f / (.2126f * lin(r) + .7152f * lin(g) + .0722f * lin(b) + .05f); }
    private static float lin(float v) { v /= 255; return v <= .04045f ? v / 12.92f : (float) Math.pow((v + .055) / 1.055, 2.4); }

    /** Lifts the logo off its background. Null when the art has no clear logo (a photo, two-tone art). */
    static Mark lift(int[] px, int w, int h, boolean gold) {
        // What is behind the logo? Look along a frame just inside the edge.
        int in = Math.round(Math.min(w, h) * .05f), n = 0, clear = 0;
        int[] frame = new int[256];
        int[][] hist = new int[3][256];
        for (int i = 0; i < 64; i++) {
            float t = .2f + .6f * i / 63;
            frame[n++] = px[in * w + (int) (t * w)]; frame[n++] = px[(h - 1 - in) * w + (int) (t * w)];
            frame[n++] = px[(int) (t * h) * w + in]; frame[n++] = px[(int) (t * h) * w + w - 1 - in];
        }
        for (int p : frame) { if (p >>> 24 < 128) { clear++; continue; } hist[0][r(p)]++; hist[1][g(p)]++; hist[2][b(p)]++; }
        boolean none = clear > n / 2;
        int[] bg = new int[3];
        for (int c = 0; c < 3; c++) { int s = 0; for (int v = 0; v < 256; v++) { s += hist[c][v]; if (s * 2 >= n - clear) { bg[c] = v; break; } } }
        int off = 0, bgMin = 0;
        for (int p : frame) if (p >>> 24 >= 128) {
            if (far(p, bg) > 26) off++;
            bgMin = Math.max(bgMin, Math.min(r(p), Math.min(g(p), b(p))));
        }
        boolean flat = none || off < (n - clear) * .08f, light = !none && Math.min(bg[0], Math.min(bg[1], bg[2])) > 200;

        float lo = Math.max(90, Math.min(bgMin, 150) + 30), hi = lo + 80;
        if (!flat) { lo = Math.max(lo, 185); hi = lo + 50; } // on a gradient, only what is really white
        if (gold) { // white and gold lettering on busy art
            float[] a = new float[w * h];
            int right = 0;
            for (int i = 0; i < a.length; i++) {
                int p = px[i];
                float wh = ramp(Math.min(r(p), Math.min(g(p), b(p))), 110, 180);
                if (wh > .9f) right = Math.max(right, i % w);
                a[i] = (p >>> 24) / 255f * Math.max(wh, ramp(r(p), 170, 215) * ramp(g(p) - b(p), 45, 85) * ramp(g(p), 95, 130));
            }
            dropPast(a, w, right + 2);
            return crop(a, w, h);
        }
        float[] a = new float[w * h];
        float white = 0, shape = 0;
        for (int p : px) {
            float al = (p >>> 24) / 255f, wh = al * ramp(Math.min(r(p), Math.min(g(p), b(p))), lo, hi);
            white += wh;
            shape += none ? al : al * ramp(far(p, bg), 40, 110);
        }
        int size = w * h;
        boolean whiteLogo = !light && (flat ? white > shape * .5f : white > size * .012f);
        if (!whiteLogo && !flat) return null;
        for (int i = 0; i < size; i++) {
            int p = px[i];
            float al = (p >>> 24) / 255f, wh = light ? 0 : ramp(Math.min(r(p), Math.min(g(p), b(p))), lo, hi);
            a[i] = whiteLogo ? al * wh : (none ? al : al * ramp(far(p, bg), 40, 110)) * (1 - wh); // white details become holes
        }
        return crop(a, w, h);
    }

    private static int far(int p, int[] bg) { return Math.max(Math.abs(r(p) - bg[0]), Math.max(Math.abs(g(p) - bg[1]), Math.abs(b(p) - bg[2]))); }

    /** Clears every connected blob that runs past x: a glow at the edge of the art, not lettering. */
    private static void dropPast(float[] a, int w, int x) {
        int[] stack = new int[a.length];
        boolean[] seen = new boolean[a.length];
        for (int i = 0; i < a.length; i++) {
            if (i % w <= x || a[i] == 0 || seen[i]) continue;
            int n = 0; stack[n++] = i; seen[i] = true;
            while (n > 0) {
                int q = stack[--n], qx = q % w; a[q] = 0;
                int[] near = {qx > 0 ? q - 1 : -1, qx < w - 1 ? q + 1 : -1, q - w, q + w};
                for (int o : near) if (o >= 0 && o < a.length && !seen[o] && a[o] > .05f) { seen[o] = true; stack[n++] = o; }
            }
        }
    }

    private static Mark crop(float[] a, int w, int h) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1; float cover = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float v = a[y * w + x]; cover += v;
            if (v > .4f) { x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y); }
        }
        if (x1 < 0 || cover < w * h * .008f || (x1 - x0 > w * .97f && y1 - y0 > h * .97f)) return null;
        x0 = Math.max(0, x0 - 1); y0 = Math.max(0, y0 - 1); x1 = Math.min(w - 1, x1 + 1); y1 = Math.min(h - 1, y1 + 1);
        int cw = x1 - x0 + 1, ch = y1 - y0 + 1;
        byte[] out = new byte[cw * ch];
        for (int y = 0; y < ch; y++) for (int x = 0; x < cw; x++) out[y * cw + x] = (byte) Math.round(255 * a[(y + y0) * w + x + x0]);
        return new Mark(cw, ch, out);
    }

    /** Resizes to an exact width. Enlarging re-sharpens the edge to about one pixel, so small art still looks drawn. */
    static Mark fit(Mark m, int w) {
        int h = Math.max(1, Math.round(w * m.h / (float) m.w));
        float s = m.w / (float) w, k = Math.max(1, .9f / s);
        byte[] out = new byte[w * h];
        int taps = Math.max(1, (int) Math.ceil(s));
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float v = 0;
            if (taps == 1) v = cubic(m, (x + .5f) * s - .5f, (y + .5f) * s - .5f);
            else { for (int j = 0; j < taps; j++) for (int i = 0; i < taps; i++) v += at(m, (int) ((x + (i + .5f) / taps) * s), (int) ((y + (j + .5f) / taps) * s)); v /= taps * taps; }
            v = (v / 255f - .5f) * k + .5f;
            out[y * w + x] = (byte) Math.round(255 * Math.max(0, Math.min(1, v)));
        }
        return new Mark(w, h, out);
    }

    private static int at(Mark m, int x, int y) { return x < 0 || y < 0 || x >= m.w || y >= m.h ? 0 : m.a[y * m.w + x] & 255; }

    /** B-spline sampling: a little soft, which rounds off pixel steps before the edge is sharpened. */
    private static float cubic(Mark m, float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y); float fx = x - ix, fy = y - iy, v = 0;
        for (int j = -1; j <= 2; j++) { float wy = spline(j - fy); for (int i = -1; i <= 2; i++) v += at(m, ix + i, iy + j) * spline(i - fx) * wy; }
        return v;
    }
    private static float spline(float t) { t = Math.abs(t); return t < 1 ? (4 - 6 * t * t + 3 * t * t * t) / 6 : t < 2 ? (2 - t) * (2 - t) * (2 - t) / 6 : 0; }
}
