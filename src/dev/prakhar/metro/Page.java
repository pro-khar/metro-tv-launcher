package dev.prakhar.metro;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** A full screen behind the home screen: a heading over one drawn view, turning in and out like a page. */
abstract class Page extends Activity {
    final Handler ui = new Handler(Looper.getMainLooper());
    Apps apps;
    FrameLayout root;
    TextView title;
    int accent;
    boolean typing; // a text box has the keys
    private boolean leaving, pressed;

    abstract String heading();
    abstract View content();
    /** A key went down. ok is false for repeats of OK. */
    abstract void key(int k);
    abstract void ok();
    void hold() { }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        M.init(this, Math.max(dm.widthPixels, dm.heightPixels));
        apps = new Apps(this);
        accent = apps.prefs.getInt("accent", 0xff0050ef);
        root = new FrameLayout(this);
        root.addView(content(), new FrameLayout.LayoutParams(-1, -1));
        title = Panel.label(this, heading(), M.light, 84, 0xffffffff);
        title.setLetterSpacing(-.02f); title.setSingleLine(true);
        title.setPadding(0, 0, 0, M.px(18));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2);
        lp.leftMargin = M.px(M.MARGIN - 6); lp.topMargin = M.px(20);
        root.addView(title, lp);
        M.perspective(root, 1600);
        setContentView(root);
        root.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override protected void onResume() {
        super.onResume();
        M.readScale(this);
        leaving = pressed = false;
        root.animate().cancel();
        root.setPivotX(0); root.setPivotY(M.u(360));
        root.setRotationY(-60); root.setAlpha(0);
        root.postOnAnimation(() -> root.animate().rotationY(0).alpha(1).setStartDelay(M.ms(40)).setDuration(M.ms(450)).setInterpolator(M.EASE).withLayer().start());
    }

    /** Turns the page away, then does something. */
    void leave(Runnable then) {
        if (leaving) return;
        leaving = true;
        root.setPivotX(0);
        root.animate().rotationY(70).alpha(0).setStartDelay(0).setDuration(M.ms(200)).setInterpolator(M.EASE_OUT).withLayer().start();
        ui.postDelayed(then, M.ms(210));
    }

    void open(android.content.Intent i) {
        if (i == null || i.resolveActivity(getPackageManager()) == null) return;
        leave(() -> { try { startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); overridePendingTransition(0, 0); } catch (RuntimeException e) { onResume(); } });
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (typing) return super.dispatchKeyEvent(e);
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, dir = k >= KeyEvent.KEYCODE_DPAD_UP && k <= KeyEvent.KEYCODE_DPAD_RIGHT;
        if (k == KeyEvent.KEYCODE_BACK) { if (down && e.getRepeatCount() == 0) leave(() -> { finish(); overridePendingTransition(0, 0); }); return true; }
        if (!dir && !Home.isOk(k)) return super.dispatchKeyEvent(e);
        if (leaving) return true;
        if (dir) { if (down) key(k); }
        else if (down && e.getRepeatCount() == 0) pressed = true;
        else if (down && pressed && (e.isLongPress() || e.getEventTime() - e.getDownTime() > 500)) { pressed = false; hold(); }
        else if (!down && pressed) { pressed = false; ok(); }
        return true;
    }
}
