package dev.prakhar.metro;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Metro message box: swings down from the top edge, buttons in a row. */
final class Panel extends FrameLayout {
    private final LinearLayout box, row;
    private int at;
    private boolean open;

    Panel(Context c) {
        super(c);
        setBackgroundColor(0x9e000000);
        setVisibility(GONE);
        box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(M.CHROME);
        box.setPadding(M.px(M.MARGIN), M.px(36), M.px(M.MARGIN), M.px(32));
        M.perspective(box, 900);
        addView(box, new LayoutParams(-1, -2, Gravity.TOP));
        row = new LinearLayout(c);
    }

    boolean isOpen() { return open; }

    static TextView label(Context c, String s, android.graphics.Typeface f, float size, int color) {
        TextView t = new TextView(c);
        t.setText(s); t.setTypeface(f); t.setTextColor(color); t.setIncludeFontPadding(false);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, M.u(size));
        return t;
    }

    void show(String title, String body, String[] names, Runnable[] acts) {
        box.removeAllViews(); row.removeAllViews();
        box.addView(label(getContext(), title, M.semilight, 42, 0xffffffff));
        TextView b = label(getContext(), body, M.regular, 21, M.SUBTLE);
        b.setPadding(0, M.px(10), 0, M.px(26));
        box.addView(b);
        for (int i = 0; i < names.length; i++) {
            TextView t = label(getContext(), names[i], M.semibold, 24, 0xffffffff);
            t.setGravity(Gravity.CENTER);
            t.setPadding(M.px(24), 0, M.px(24), M.px(3));
            t.setFocusable(true);
            t.setDefaultFocusHighlightEnabled(false);
            final Runnable r = acts[i];
            t.setOnClickListener(v -> { close(); r.run(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, M.px(52));
            lp.rightMargin = M.px(M.GAP);
            t.setMinWidth(M.px(150));
            row.addView(t, lp);
        }
        box.addView(row, new LinearLayout.LayoutParams(-2, -2));
        at = 0; paint();
        open = true;
        setVisibility(VISIBLE);
        animate().cancel(); box.animate().cancel();
        setAlpha(0); animate().alpha(1).setDuration(M.ms(200)).withEndAction(null).start();
        box.setPivotX(getRootView().getWidth() / 2f); box.setPivotY(0);
        box.setRotationX(-85); box.setAlpha(.4f);
        box.animate().rotationX(0).alpha(1).setDuration(M.ms(420)).setInterpolator(M.EASE).withLayer().start();
    }

    void close() {
        if (!open) return;
        open = false;
        box.animate().rotationX(-85).alpha(0).setDuration(M.ms(250)).setInterpolator(M.EASE_OUT).withLayer().start();
        animate().alpha(0).setStartDelay(M.ms(100)).setDuration(M.ms(180)).withEndAction(() -> { animate().setStartDelay(0); if (!open) setVisibility(GONE); }).start();
    }

    private void paint() {
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView t = (TextView) row.getChildAt(i);
            GradientDrawable g = new GradientDrawable();
            g.setStroke(M.px(3), 0xffffffff);
            g.setColor(i == at ? 0xffffffff : 0);
            t.setBackground(g);
            t.setTextColor(i == at ? 0xff000000 : 0xffffffff);
        }
        View v = row.getChildAt(at);
        if (v != null) v.requestFocus();
    }

    /** Every key goes to the panel while it is open. */
    void key(KeyEvent e) {
        if (e.getAction() != KeyEvent.ACTION_DOWN) return;
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK) close();
        else if (k == KeyEvent.KEYCODE_DPAD_LEFT && at > 0) { at--; paint(); }
        else if (k == KeyEvent.KEYCODE_DPAD_RIGHT && at < row.getChildCount() - 1) { at++; paint(); }
        else if (Home.isOk(k) && e.getRepeatCount() == 0) row.getChildAt(at).performClick();
    }
}
