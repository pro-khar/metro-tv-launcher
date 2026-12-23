package dev.prakhar.metro;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
import java.util.List;

/** One tile: what it shows, where it sits and what it opens. */
final class Tile {
    /** One side of a live tile. */
    static final class Face {
        Bitmap icon;        // the app's own icon, only when no white mark could be made
        Bitmap mark;        // white logo
        boolean word;       // the mark spells the name, so the title is left off
        Bitmap art;         // a show from inside the app; name and small describe it
        String name;        // the name itself, set large
        float progress;     // how much of the show has been watched
        Drawable glyph;
        String text, small;
        int count = -1;
    }

    final String key;
    String title;
    int size = M.MEDIUM;
    int color;          // 0 = follow the accent
    boolean app, slide;
    boolean watch;      // a streaming app, so it may have shows to put on the tile
    Runnable open;
    android.content.pm.ActivityInfo info; // only in the all-apps list
    Face tiny;          // what a small tile shows
    final List<Face> faces = new ArrayList<>();
    final RectF at = new RectF();
    int section;
    TileView view;

    Tile(String key, String title) { this.key = key; this.title = title; }
    boolean feed;       // a show in the sections below the home view
    boolean tall;       // tonight's pick, the full width of the screen
    int cols() { return size == M.WIDE ? 4 : size == M.MEDIUM ? 2 : 1; }
    int rows() { return size == M.SMALL ? 1 : 2; }
}
