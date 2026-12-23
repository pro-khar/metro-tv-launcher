package dev.prakhar.metro;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.KeyEvent;
import android.view.View;

/** Launcher settings: what the home screen shows on the left, the accent colour on the right. */
public final class Prefs extends Page {
    private static final String[] KEYS = {"greeting", "name", "continue", "tonight", "subscriptions", "trending"};
    private static final String[] ABOUT = {"at the top of the home screen", "who the greeting says hello to", "shows you're partway through", "one pick a day", "new videos from SmartTube", "top picks from Prime Video and JioHotstar"};
    private static final int TOP = 206, ROW = 74, LEFT_W = 540;
    private static final int COLS = 5, RIGHT = 684, STEP = M.SMALL + M.GAP;

    private int row, swatch;
    private boolean colours; // which side has the focus
    private View view;
    private android.widget.EditText box; // only there while typing a name

    @Override String heading() { return "launcher settings"; }

    @Override View content() {
        for (int i = 0; i < M.ACCENTS.length; i++) if (M.ACCENTS[i] == accent) swatch = i;
        return view = new View(this) {
            private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            { setFocusable(true); setDefaultFocusHighlightEnabled(false); }

            private void text(android.graphics.Typeface f, float size, int color) { p.setTypeface(f); p.setTextSize(size); p.setColor(color); }

            @Override protected void onDraw(Canvas c) {
                c.save(); c.scale(M.u(1), M.u(1));
                text(M.semilight, 36, 0xffffffff);
                c.drawText("home screen", 46, 180, p);
                c.drawText("accent colour", RIGHT - 2, 180, p);
                float x = RIGHT + p.measureText("accent colour") + 14;
                p.setColor(accent); c.drawText(M.ACCENT_NAMES[swatch], x, 180, p);

                for (int i = 0; i < KEYS.length; i++) {
                    float y = TOP + i * ROW;
                    boolean on = apps.on(KEYS[i]);
                    text(M.semilight, 27, 0xffffffff); c.drawText(KEYS[i], 60, y + 34, p);
                    text(M.regular, 15, M.SUBTLE); c.drawText(ABOUT[i], 60, y + 57, p);
                    if (!colours && i == row) frame(c, 48, y, 48 + LEFT_W, y + ROW - 8);
                    if (KEYS[i].equals("name")) {
                        String n = apps.name().isEmpty() ? "add a name" : apps.name();
                        text(M.regular, 18, apps.name().isEmpty() ? M.SUBTLE : 0xffffffff);
                        if (!typing) c.drawText(n, 48 + LEFT_W - 16 - p.measureText(n), y + 42, p);
                        continue;
                    }
                    // The phone's switch: a frame, a filled bar, a block at one end.
                    float r = 48 + LEFT_W - 16, l = r - 72, t = y + 21, b = t + 30;
                    text(M.regular, 18, 0xffffffff); String s = on ? "on" : "off"; c.drawText(s, l - 14 - p.measureText(s), y + 42, p);
                    p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2.5f); c.drawRect(l, t, r, b, p);
                    p.setStyle(Paint.Style.FILL); p.setColor(on ? accent : 0xff4d4d4d); c.drawRect(l + 5, t + 5, r - 5, b - 5, p);
                    float k = on ? r - 12 : l - 3;
                    p.setColor(0xff000000); c.drawRect(k - 4, t - 4, k + 19, b + 4, p);
                    p.setColor(0xffffffff); c.drawRect(k, t - 4, k + 15, b + 4, p);
                }
                for (int i = 0; i < M.ACCENTS.length; i++) {
                    float l = RIGHT + i % COLS * STEP, t = TOP + i / COLS * STEP;
                    p.setColor(M.ACCENTS[i]); c.drawRect(l, t, l + M.SMALL, t + M.SMALL, p);
                    if (M.ACCENTS[i] == accent) { p.setStyle(Paint.Style.STROKE); p.setColor(0xffffffff); p.setStrokeWidth(7); c.drawLine(l + 30, t + 52, l + 44, t + 66, p); c.drawLine(l + 41.5f, t + 66, l + 70, t + 35, p); p.setStyle(Paint.Style.FILL); }
                    if (colours && i == swatch) frame(c, l - 6, t - 6, l + M.SMALL + 6, t + M.SMALL + 6);
                }
                c.restore();
            }

            private void frame(Canvas c, float l, float t, float r, float b) {
                p.setStyle(Paint.Style.STROKE); p.setColor(0xffffffff); p.setStrokeWidth(3); c.drawRect(l, t, r, b, p); p.setStyle(Paint.Style.FILL);
            }
        };
    }

    @Override void key(int k) {
        if (!colours) {
            if (k == KeyEvent.KEYCODE_DPAD_UP && row > 0) row--;
            else if (k == KeyEvent.KEYCODE_DPAD_DOWN && row < KEYS.length - 1) row++;
            else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) { colours = true; }
        } else if (k == KeyEvent.KEYCODE_DPAD_LEFT) { if (swatch % COLS == 0) colours = false; else swatch--; }
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT) { if (swatch % COLS < COLS - 1) swatch++; }
        else if (k == KeyEvent.KEYCODE_DPAD_UP) { if (swatch >= COLS) swatch -= COLS; }
        else if (k == KeyEvent.KEYCODE_DPAD_DOWN && swatch < M.ACCENTS.length - COLS) swatch += COLS;
        view.setContentDescription(colours ? M.ACCENT_NAMES[swatch] : KEYS[row] + (KEYS[row].equals("name") ? ", " + apps.name() : apps.on(KEYS[row]) ? ", on" : ", off"));
        view.invalidate();
    }

    @Override void ok() {
        if (colours) { accent = M.ACCENTS[swatch]; apps.prefs.edit().putInt("accent", accent).apply(); }
        else if (KEYS[row].equals("name")) { type(); return; }
        else apps.turn(KEYS[row], !apps.on(KEYS[row]));
        view.invalidate();
    }

    /** A text box over the name row. Done, Enter and Back all keep what was typed. */
    private void type() {
        box = new android.widget.EditText(this) {
            @Override public boolean onKeyPreIme(int k, KeyEvent e) {
                if (k != KeyEvent.KEYCODE_BACK) return super.onKeyPreIme(k, e);
                if (e.getAction() == KeyEvent.ACTION_UP) typed();
                return true;
            }
        };
        box.setSingleLine(true);
        box.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PERSON_NAME | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        box.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
        box.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(16)}); // longer runs under the clock
        box.setTypeface(M.regular); box.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, M.u(20));
        box.setTextColor(0xff000000); box.setBackgroundColor(0xffffffff);
        box.setPadding(M.px(10), 0, M.px(10), 0); box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        box.setText(apps.name()); box.setSelection(box.length());
        box.setOnEditorActionListener((v, action, e) -> { typed(); return true; });
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(M.px(250), M.px(44));
        lp.leftMargin = M.px(48 + LEFT_W - 262); lp.topMargin = M.px(TOP + row * ROW + 14);
        root.addView(box, lp);
        typing = true; view.invalidate();
        root.setTranslationY(-M.u(130)); // clear of the keyboard
        box.requestFocus();
        box.post(() -> { if (box != null) keyboard().showSoftInput(box, 0); });
    }

    private void typed() {
        if (box == null) return;
        apps.name(box.getText().toString());
        keyboard().hideSoftInputFromWindow(box.getWindowToken(), 0);
        android.widget.EditText old = box; box = null; typing = false;
        root.setTranslationY(0);
        view.requestFocus(); view.invalidate();
        root.post(() -> root.removeView(old));
    }

    /** Newer Android closes the keyboard itself on the first Back; the next one lands here. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (!typing || e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_UP) typed();
        return true;
    }

    @Override protected void onPause() { typed(); super.onPause(); }

    private android.view.inputmethod.InputMethodManager keyboard() { return (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE); }
}
