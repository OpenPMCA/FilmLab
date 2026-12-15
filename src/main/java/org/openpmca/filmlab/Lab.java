package org.openpmca.filmlab;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

import java.util.Collections;
import java.util.List;

/**
 * The whole interface: which screen is up, what is selected, and how it is drawn. Coordinates are
 * square pixels on a screen 480 high; the view scales to the panel. Time comes in from outside, so
 * every frame of every animation can be drawn on a desktop.
 */
final class Lab {
    static final int SHELF = 0, LOADING = 1, SHOOT = 2, REWIND = 3, SHEET = 4, PRINT = 5;
    static final int H = 480;
    static final long LOAD_MS = 2400, REWIND_MS = 900, SHUTTER_MS = 260, OPEN_MS = 380, FADE_MS = 220, DEVELOP_MS = 420;
    /** exposures on a roll; 0 is a roll that never ends */
    static final int[] LENGTHS = {24, 36, 0};
    private static final int CARD = 214, TABLE = 290, COLS = 4, ROWS = 3;

    private static final int INK = 0xff14110f, TABLE_TOP = 0xff221d19, CREAM = 0xfff4ecdf,
            DIM = 0xff8d8175, AMBER = 0xffffb347;

    /** the photos behind the contact sheet; null while one is still being decoded */
    interface Photos { Bitmap thumb(String path); Bitmap full(String path); }

    int screen = SHELF;
    /** when the current screen came up */
    long since;
    /** shelf selection: 0 is the prints tile, then the films */
    int selected = 1;
    Film loaded;
    int frame;
    long exposedAt = -10000;
    List<Rolls.Shot> prints = Collections.emptyList();
    int print;
    String error;
    Photos photos;
    /** the roll length chosen on the shelf, as an index into LENGTHS */
    int length = 2;
    /** the roll ran out: rewinding it, then its prints coming up on the sheet */
    boolean finished, developing;
    int width = 854;

    private float scroll = 1;
    private long drawnAt;
    private int back = SHELF;
    private long lengthAt = -10000;
    /** the loaded roll's length, fixed when it was loaded */
    private int exposures;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint image = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final Rect src = new Rect();
    private final Path path = new Path();
    private final Bitmap[] previews = new Bitmap[Film.ALL.length];
    private int[] scene;
    private Shader tableShade;

    // ------------------------------------------------------------------ input

    Film focused() { return selected == 0 ? null : Film.ALL[selected - 1]; }

    private void go(int to, long now) { screen = to; since = now; }

    void left(long now) { step(-1, now); }
    void right(long now) { step(1, now); }

    private void step(int by, long now) {
        if (screen == SHELF) selected = Film.clamp(selected + by, 0, Film.ALL.length);
        else if ((screen == SHEET || screen == PRINT) && !prints.isEmpty())
            print = Film.clamp(print + by, 0, prints.size() - 1);
    }

    void up(long now) {
        if (screen == SHEET) step(-columns(), now);
        else if (screen == SHELF) { length = (length + 1) % LENGTHS.length; lengthAt = now; }
    }

    /** a roll with an end: no looking at the pictures until it is finished */
    boolean limited() { return exposures > 0; }

    void down(long now) {
        if (screen == SHEET) step(columns(), now);
        else if (screen == SHELF) sheet(now);
    }

    void enter(long now) {
        if (screen == SHELF) {
            if (selected == 0) { sheet(now); return; }
            loaded = focused();
            frame = 0;
            exposures = LENGTHS[length];
            finished = developing = false;
            go(LOADING, now);
        } else if (screen == SHEET && !prints.isEmpty()) {
            go(PRINT, now);
        } else if (screen == PRINT) {
            go(SHEET, now);
        }
    }

    /** MENU. False when there is nowhere left to go back to and the app should close. */
    boolean back(long now) {
        if (screen == SHELF) return false;
        if (screen == SHOOT) go(REWIND, now);
        else if (screen == SHEET && developing) { developing = false; go(SHELF, now); }
        else if (screen == PRINT) go(SHEET, now);
        else if (screen == SHEET) go(back, now);
        else if (screen == LOADING) go(SHELF, now);
        return true;
    }

    /** the contact sheet, from the shelf or while shooting */
    void sheet(long now) {
        if (screen != SHELF && screen != SHOOT) return;
        if (screen == SHOOT && limited()) return;       // no peeking before the roll is developed
        developing = false;
        back = screen;
        print = 0;
        go(SHEET, now);
    }

    /** photos landed on the card from the loaded film */
    void exposed(int count, long now) {
        frame += count;
        exposedAt = now;
        if (screen == SHOOT && limited() && frame >= exposures) {
            finished = true;
            go(REWIND, now);
        }
    }

    /** moves on from the animations that end by themselves */
    void tick(long now) {
        if (screen == LOADING && now - since >= LOAD_MS) go(SHOOT, now);
        else if (screen == REWIND && now - since >= REWIND_MS + (finished ? 700 : 0)) {
            if (finished) {                                // straight to the roll's prints, developing
                finished = false;
                developing = true;
                back = SHELF;
                print = 0;
                go(SHEET, now);
            } else go(SHELF, now);
        }
    }

    // ------------------------------------------------------------------ drawing

    /** draws the current screen; true while something is still moving */
    boolean draw(Canvas c, long now) {
        tick(now);
        long dt = Math.min(100, Math.max(0, now - drawnAt));
        drawnAt = now;
        c.drawColor(0, PorterDuff.Mode.CLEAR);          // whatever is not painted shows the live view
        boolean moving = false;
        switch (screen) {
            case SHELF: moving = shelf(c, now, dt); break;
            case LOADING: loading(c, (now - since) / (float) LOAD_MS); moving = true; break;
            case SHOOT: moving = shoot(c, now); break;
            case REWIND: rewind(c, (now - since) / (float) REWIND_MS); moving = true; break;
            case SHEET: moving = contactSheet(c, now); break;
            case PRINT: moving = fullPrint(c, now); break;
        }
        if (error != null) {
            fill(c, 0, 0, width, 36, 0xe0a02820);
            text(c, error, width / 2f, 24, 16, CREAM, Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
        }
        return moving;
    }

    private boolean shelf(Canvas c, long now, long dt) {
        float target = selected;
        scroll += (target - scroll) * (1 - (float) Math.exp(-dt / 70f));
        if (Math.abs(target - scroll) < 0.004f) scroll = target;

        if (tableShade == null)
            tableShade = new LinearGradient(0, TABLE - 60, 0, TABLE, 0, TABLE_TOP, Shader.TileMode.CLAMP);
        paint.setShader(tableShade);
        c.drawRect(0, TABLE - 60, width, TABLE, paint);
        paint.setShader(null);
        fill(c, 0, TABLE, width, H, INK);
        fill(c, 0, TABLE, width, TABLE + 1, 0x33f4ecdf);

        float middle = width / 2f;
        for (int pass = 0; pass < 2; pass++) {          // the chosen card last, on top of its neighbours
            for (int i = 0; i <= Film.ALL.length; i++) {
                float away = i - scroll;
                float near = Math.max(0, 1 - Math.abs(away));
                if ((near > 0.5f) != (pass == 1)) continue;
                float x = middle + away * CARD + Math.signum(away) * Math.min(1, Math.abs(away)) * 30;
                if (x < -CARD || x > width + CARD) continue;
                card(c, i, x, 376 - near * 22, 0.84f + near * 0.42f, near);
            }
        }
        lengthPill(c, now);
        // where on the shelf this is
        float left = middle - Film.ALL.length * 5;
        for (int i = 0; i <= Film.ALL.length; i++) {
            int colour = i == selected ? AMBER : 0xff4a413a;
            fill(c, left + i * 10, H - 12, left + i * 10 + 6, H - 8, colour);
        }
        return scroll != target || now - lengthAt < 320;
    }

    /** the roll length, top right; up changes it */
    private void lengthPill(Canvas c, long now) {
        int n = LENGTHS[length];
        String s = n == 0 ? "\u221e" : String.valueOf(n);
        float pop = bounce((now - lengthAt) / 320f);
        float w = 104, r = width - 18, t = 18;
        round(c, r - w, t, r, t + 34, 17, 0xd914110f);
        c.save();
        c.translate(r - w + 26, t + 17);
        c.scale(0.18f + 0.04f * (1 - pop), 0.18f + 0.04f * (1 - pop));
        canister(c, focused() == null ? Film.ALL[0] : focused(), 0, 0, 1, pop * 2);
        c.restore();
        text(c, s, r - 44, t + 24 + (1 - pop) * 4, 19, AMBER, Paint.Align.CENTER, Typeface.MONOSPACE);
        text(c, "EXP", r - 14, t + 23, 10, DIM, Paint.Align.RIGHT, Typeface.DEFAULT_BOLD);
    }

    private void card(Canvas c, int index, float x, float y, float scale, float near) {
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        if (index == 0) {
            for (int i = 2; i >= 0; i--) {
                c.save();
                c.rotate((i - 1) * 7);
                fill(c, -52, -40, 52, 34, i == 0 ? CREAM : 0xffcdc3b4);
                fill(c, -46, -34, 46, 20, i == 0 ? 0xff3b332d : 0xffa99f91);
                c.restore();
            }
            path.reset();
            path.moveTo(-30, 12); path.lineTo(-8, -18); path.lineTo(6, 2); path.lineTo(16, -8); path.lineTo(34, 12);
            path.close();
            solid(AMBER);
            c.drawPath(path, paint);
            text(c, "Prints", 0, 70, 17, near > 0.5f ? CREAM : DIM, Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
        } else {
            Film film = Film.ALL[index - 1];
            strip(c, -56, -43, 156, 86, index - 1);
            canister(c, film, -72, 0, 1, 0);
            text(c, film.name, 0, 70, 17, near > 0.5f ? CREAM : DIM, Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
        }
        c.restore();
    }

    /** a piece of developed film with the film's preview on it */
    private void strip(Canvas c, float x, float y, float w, float h, int film) {
        fill(c, x, y, x + w, y + h, 0xff2a1c14);
        for (float hole = x + 5; hole < x + w - 8; hole += 13) {
            round(c, hole, y + 3, hole + 7, y + 10, 2, 0xffd9cbb8);
            round(c, hole, y + h - 10, hole + 7, y + h - 3, 2, 0xffd9cbb8);
        }
        blit(c, preview(film), x + 24, y + 13, x + w - 6, y + h - 13);
    }

    private Bitmap preview(int film) {
        if (previews[film] == null) {
            if (scene == null) scene = Scene.render();
            previews[film] = Bitmap.createBitmap(Film.ALL[film].develop(scene), Scene.W, Scene.H, Bitmap.Config.RGB_565);
        }
        return previews[film];
    }

    /** a 135 cassette lying on its end, centred on (x, y); spin turns the spool knob */
    void canister(Canvas c, Film film, float x, float y, float scale, float spin) {
        c.save();
        c.translate(x, y);
        c.scale(scale, scale);
        round(c, -9, -60, 9, -46, 3, 0xff57504a);                    // spool knob
        for (int i = 0; i < 4; i++) {
            float at = -8 + ((i * 5 + spin * 40) % 18);
            fill(c, at, -58, at + 1.5f, -48, 0xff2c2825);
        }
        round(c, -30, -50, 30, -38, 4, 0xffb9b2aa);                  // end caps
        round(c, -30, 38, 30, 50, 4, 0xffb9b2aa);
        round(c, -27, -42, 27, 42, 3, film.color);
        fill(c, -27, -22, 27, 22, CREAM);
        fill(c, -27, -42, -18, 42, 0x40000000);                      // the roundness of the tin
        fill(c, 8, -42, 14, 42, 0x38ffffff);
        text(c, String.valueOf(film.iso), 0, 7, film.iso > 999 ? 18 : 21, INK, Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
        text(c, "135", 0, 36, 10, 0xb0ffffff, Paint.Align.CENTER, Typeface.MONOSPACE);
        c.restore();
    }

    /**
     * The cassette drops into the open camera, the leader is drawn across to the take-up spool,
     * the back swings shut and the counter winds on to the first frame.
     */
    private void loading(Canvas c, float t) {
        fill(c, 0, 0, width, H, INK);
        float middle = width / 2f;
        float appear = ease(t / 0.14f);
        c.save();
        c.translate(middle, 224 + (1 - appear) * 40);

        round(c, -290, -150, 290, 150, 26, 0xff2b2622);                        // the camera's back, open
        round(c, -278, -138, 278, 138, 18, 0xff100e0d);
        round(c, -255, -96, -165, 96, 10, 0xff1d1a17);                         // cassette bay
        round(c, -130, -80, 130, 80, 4, 0xff050505);                           // film gate
        fill(c, -130, -98, 130, -92, 0xff8a817a);                              // guide rails
        fill(c, -130, 92, 130, 98, 0xff8a817a);

        float drop = bounce((t - 0.08f) / 0.24f);
        float pull = ease((t - 0.36f) / 0.28f);
        float wind = ease((t - 0.62f) / 0.16f);

        spool(c, 210, wind * 3 + pull * 0.5f);
        if (pull > 0) leader(c, -182, -182 + 392 * pull, wind * 60);
        canister(c, loaded, -210, (1 - drop) * -320, 1.45f, pull * 4 + wind * 2);

        float shut = ease((t - 0.74f) / 0.13f);
        if (shut > 0) {                                                        // the door closes from the right
            float edge = 290 - 580 * shut;
            round(c, edge, -150, 290 + (1 - shut) * 30, 150, 26, 0xff332d28);
            if (shut > 0.98f) {
                round(c, -64, -40, 64, 40, 8, 0xff0b0a09);
                roll(c, t > 0.91f ? (t - 0.91f) / 0.06f : 0, 0, 16);
            }
        }
        c.restore();

        float label = ease((t - 0.2f) / 0.2f);
        text(c, loaded.brand + " " + loaded.name, middle, 440 + (1 - label) * 16, 30,
                alpha(CREAM, label), Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
    }

    /** the frame counter window winding from S to 1 */
    private void roll(Canvas c, float t, float x, float y) {
        float k = ease(t);
        c.save();
        c.clipRect(x - 40, y - 46, x + 40, y + 6);
        text(c, "S", x, y - k * 52, 46, AMBER, Paint.Align.CENTER, Typeface.MONOSPACE);
        text(c, "1", x, y + (1 - k) * 52, 46, AMBER, Paint.Align.CENTER, Typeface.MONOSPACE);
        c.restore();
    }

    private void leader(Canvas c, float from, float to, float travel) {
        if (to <= from) return;
        c.save();
        c.clipRect(from, -96, to, 96);
        fill(c, from, -74, to, 74, 0xff6b4128);
        for (float x = from + (travel % 22) - 22; x < to; x += 22) {
            round(c, x, -68, x + 11, -56, 2, 0xff050505);
            round(c, x, 56, x + 11, 68, 2, 0xff050505);
        }
        c.restore();
    }

    private void spool(Canvas c, float x, float turns) {
        round(c, x - 30, -96, x + 30, 96, 12, 0xff57504a);
        for (int i = 0; i < 6; i++) {
            float at = x - 28 + ((i * 10 + turns * 60) % 56);
            fill(c, at, -92, at + 3, 92, 0x55000000);
        }
    }

    private void rewind(Canvas c, float t) {
        fill(c, 0, 0, width, H, INK);
        float middle = width / 2f;
        float in = ease(t / 0.75f);
        float away = ease((t - 0.75f) / 0.25f);
        c.save();
        c.translate(middle, 224 + away * 300);
        float tail = 330 * (1 - in);
        if (tail > 1) {
            c.save();
            c.translate(-120, 0);
            leader(c, 0, tail, -in * 500);
            c.restore();
        }
        canister(c, loaded, -130 + in * 130, 0, 1.6f, -in * 9);
        c.restore();
        text(c, loaded.brand + " " + loaded.name, middle, 440, 30, alpha(CREAM, 1 - away),
                Paint.Align.CENTER, Typeface.DEFAULT_BOLD);
        if (finished) text(c, "End of roll", middle, 60, 22, alpha(AMBER, ease(t * 3)),
                Paint.Align.CENTER, Typeface.MONOSPACE);
    }

    private boolean shoot(Canvas c, long now) {
        float top = H - 52;
        fill(c, 0, top, width, H, 0xe60d0b0a);
        for (float x = 6; x < width; x += 24) round(c, x, top + 4, x + 11, top + 11, 2, 0x55f4ecdf);
        fill(c, 18, top + 20, 26, H - 9, loaded.color);
        text(c, (loaded.brand + " " + loaded.name).toUpperCase(java.util.Locale.US), 38, H - 17, 19, CREAM,
                Paint.Align.LEFT, Typeface.MONOSPACE);
        text(c, "ISO " + loaded.iso, width - 130, H - 17, 17, DIM, Paint.Align.RIGHT, Typeface.MONOSPACE);

        long wound = now - exposedAt;
        float k = ease(wound / 320f);
        c.save();
        c.clipRect(width - 110, top + 14, width - 14, H - 4);
        round(c, width - 104, top + 16, width - 18, H - 6, 6, 0xff1f1b18);
        int counter = limited() ? 20 : 24;
        if (k < 1 && frame > 0)
            text(c, String.valueOf(frame - 1), width - 61 - (limited() ? 14 : 0), H - 15 - k * 34, counter, AMBER, Paint.Align.CENTER, Typeface.MONOSPACE);
        text(c, String.valueOf(frame), width - 61 - (limited() ? 14 : 0), H - 15 + (1 - k) * 34, counter, AMBER, Paint.Align.CENTER, Typeface.MONOSPACE);
        if (limited()) text(c, "/" + exposures, width - 24, H - 15, 14, DIM, Paint.Align.RIGHT, Typeface.MONOSPACE);
        c.restore();

        long age = now - since;
        if (age < OPEN_MS) {                              // the back opens onto the live view
            float open = ease(age / (float) OPEN_MS);
            fill(c, 0, 0, width * (1 - open) / 2, H, INK);
            fill(c, width - width * (1 - open) / 2, 0, width, H, INK);
        }
        return age < OPEN_MS || wound < 320;
    }

    /** the two curtains crossing when the shutter fires; drawn by the view on top of the shooting screen */
    boolean curtain(Canvas c, long pressedAt, long now) {
        long age = now - pressedAt;
        if (screen != SHOOT || age < 0 || age >= SHUTTER_MS) return false;
        float closed = age < 100 ? age / 100f : 1 - (age - 100) / (float) (SHUTTER_MS - 100);
        fill(c, 0, 0, width, H / 2f * closed, 0xff000000);
        fill(c, 0, H - H / 2f * closed, width, H, 0xff000000);
        return true;
    }

    private int columns() { return width >= 800 ? COLS : COLS - 1; }

    private boolean contactSheet(Canvas c, long now) {
        fill(c, 0, 0, width, H, INK);
        String title = developing && loaded != null ? loaded.brand + " " + loaded.name : "Prints";
        text(c, title, 24, 38, 26, CREAM, Paint.Align.LEFT, Typeface.DEFAULT_BOLD);
        boolean moving = now - since < FADE_MS;
        if (prints.isEmpty()) {
            for (int i = 0; i < 3; i++) fill(c, width / 2f - 190 + i * 130, 190, width / 2f - 70 + i * 130, 270, 0xff1f1b18);
            text(c, "No prints yet", width / 2f, 316, 20, DIM, Paint.Align.CENTER, Typeface.DEFAULT);
        } else {
            text(c, (print + 1) + " / " + prints.size(), width - 24, 36, 17, DIM, Paint.Align.RIGHT, Typeface.MONOSPACE);
            int cols = columns();
            float cw = (width - 32) / (float) cols, ch = 140;
            int first = print / cols / ROWS * cols * ROWS;
            for (int i = first; i < Math.min(prints.size(), first + cols * ROWS); i++) {
                Rolls.Shot shot = prints.get(i);
                float x = 16 + (i - first) % cols * cw, y = 56 + (i - first) / cols * ch;
                boolean on = i == print;
                if (on) round(c, x + 2, y + 2, x + cw - 2, y + ch - 2, 6, AMBER);
                fill(c, x + 6, y + 6, x + cw - 6, y + ch - 6, 0xff2a1c14);
                Bitmap thumb = photos == null ? null : photos.thumb(shot.path);
                if (thumb == null) moving = true;
                else fit(c, thumb, x + 12, y + 12, x + cw - 12, y + ch - 30);
                if (developing) {                          // each print comes up out of the dark, one after the other
                    float dark = 1 - ease((now - since - FADE_MS - (i - first) * 140) / (float) DEVELOP_MS);
                    if (dark > 0) { fill(c, x + 12, y + 12, x + cw - 12, y + ch - 30, alpha(0xff2a1c14, dark)); moving = true; }
                }
                Film film = film(shot.film);
                if (film != null) {
                    fill(c, x + 12, y + ch - 23, x + 18, y + ch - 11, film.color);
                    text(c, film.name, x + 24, y + ch - 12, 13, CREAM, Paint.Align.LEFT, Typeface.MONOSPACE);
                }
                text(c, shot.frame + "A", x + cw - 12, y + ch - 12, 13, AMBER, Paint.Align.RIGHT, Typeface.MONOSPACE);
            }
        }
        veil(c, now);
        return moving;
    }

    private boolean fullPrint(Canvas c, long now) {
        fill(c, 0, 0, width, H, 0xff000000);
        Rolls.Shot shot = prints.get(print);
        Bitmap full = photos == null ? null : photos.full(shot.path);
        if (full != null) fit(c, full, 16, 12, width - 16, H - 52);
        Film film = film(shot.film);
        if (film != null) {
            fill(c, 18, H - 34, 26, H - 14, film.color);
            text(c, film.brand + " " + film.name + "  " + shot.frame + "A", 36, H - 18, 18, CREAM,
                    Paint.Align.LEFT, Typeface.MONOSPACE);
        }
        text(c, shot.path.substring(shot.path.lastIndexOf('/') + 1), width - 18, H - 18, 16, DIM,
                Paint.Align.RIGHT, Typeface.MONOSPACE);
        veil(c, now);
        return full == null || now - since < FADE_MS;
    }

    private void veil(Canvas c, long now) {
        float left = 1 - (now - since) / (float) FADE_MS;
        if (left > 0) fill(c, 0, 0, width, H, alpha(INK, left));
    }

    private static Film film(String id) {
        int i = Film.indexOf(id);
        return i < 0 ? null : Film.ALL[i];
    }

    // ------------------------------------------------------------------ small drawing helpers

    private void solid(int colour) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
    }

    private void fill(Canvas c, float l, float t, float r, float b, int colour) {
        solid(colour);
        c.drawRect(l, t, r, b, paint);
    }

    private void round(Canvas c, float l, float t, float r, float b, float radius, int colour) {
        solid(colour);
        rect.set(l, t, r, b);
        c.drawRoundRect(rect, radius, radius, paint);
    }

    private void text(Canvas c, String s, float x, float y, float size, int colour, Paint.Align align, Typeface face) {
        solid(colour);
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setTypeface(face);
        c.drawText(s, x, y, paint);
    }

    private void blit(Canvas c, Bitmap bitmap, float l, float t, float r, float b) {
        src.set(0, 0, bitmap.getWidth(), bitmap.getHeight());
        rect.set(l, t, r, b);
        c.drawBitmap(bitmap, src, rect, image);
    }

    /** the whole picture inside the box, keeping its shape */
    private void fit(Canvas c, Bitmap bitmap, float l, float t, float r, float b) {
        float s = Math.min((r - l) / bitmap.getWidth(), (b - t) / bitmap.getHeight());
        float w = bitmap.getWidth() * s, h = bitmap.getHeight() * s;
        float x = (l + r - w) / 2, y = (t + b - h) / 2;
        blit(c, bitmap, x, y, x + w, y + h);
    }

    static int alpha(int colour, float a) {
        int full = colour >>> 24;
        return (colour & 0xffffff) | (int) (full * Math.max(0, Math.min(1, a))) << 24;
    }

    /** slow out of the start and into the end */
    static float ease(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        return t * t * (3 - 2 * t);
    }

    /** falls, overshoots a little and settles */
    static float bounce(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        float u = t - 1;
        return u * u * (2.4f * u + 1.4f) + 1;
    }
}
