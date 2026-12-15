package org.openpmca.filmlab;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.media.ExifInterface;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Connects the keys, the camera and the card to {@link Lab}. */
public class MainActivity extends Activity implements SurfaceHolder.Callback, Lab.Photos {
    private static final String TAG = "FilmLab";
    // Sony's key scan codes (com.sony.scalar.sysutil.ScalarInput)
    private static final int UP = 103, DOWN = 108, LEFT = 105, RIGHT = 106, CENTRE = 232, MENU = 514, SK1 = 229,
            TRASH = 595, SK2 = 513, PLAY = 207, HALF = 516, FULL = 518;
    private static final int SETTLE_MS = 180, SWEEP_MS = 500, SWEEPS = 16, DRAIN_MS = 2000, STUCK_MS = 6000;

    private final Lab lab = new Lab();
    private final Handler main = new Handler();
    private Handler worker;
    private CameraRig rig;
    private Rolls rolls;
    private View view;
    private SurfaceView live;
    private boolean surfaceReady, resumed, shutterHeld;
    /** exposingSince: the shutter is busy. unwrittenSince: a picture is not yet on the card. 0 when neither. */
    private long exposingSince, unwrittenSince, pressedAt = -10000;
    /** only the newest chain of card sweeps keeps running */
    private volatile int chain;
    private int screen = Lab.SHELF;
    /** the film on the camera, and the one about to be */
    private Film onCamera, wanted;
    private float aspect;
    /** where the loaded roll starts in the record of shots */
    private volatile int rollStart;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        rig = new CameraRig(prefs);
        rolls = new Rolls(new File(getFilesDir(), "rolls.tsv"));
        lab.length = Math.max(0, Math.min(Lab.LENGTHS.length - 1, prefs.getInt("length", 2)));
        int last = Film.indexOf(prefs.getString("film", ""));
        if (last >= 0) lab.selected = last + 1;
        lab.photos = this;

        HandlerThread thread = new HandlerThread("card");
        thread.start();
        worker = new Handler(thread.getLooper());

        FrameLayout root = new FrameLayout(this);
        live = new SurfaceView(this);
        live.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
        live.getHolder().addCallback(this);
        root.addView(live);
        view = new LabView(this);
        root.addView(view);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        aspect = displayAspect();
        Intent info = new Intent("com.android.server.DAConnectionManagerService.AppInfoReceive");
        info.putExtra("package_name", getPackageName());
        info.putExtra("class_name", getClass().getName());
        sendBroadcast(info);
        markCard();
        if (lab.screen != Lab.SHEET && lab.screen != Lab.PRINT) openCamera();
        view.invalidate();
    }

    @Override
    protected void onPause() {
        resumed = false;
        main.removeCallbacksAndMessages(null);
        // releasing the camera while it is still writing a picture hangs it
        long drain = DRAIN_MS - (SystemClock.uptimeMillis() - unwrittenSince);
        if (unwrittenSince != 0 && drain > 0) SystemClock.sleep(drain);
        if (lab.loaded != null) sweep(lab.loaded.id, SWEEPS);
        closeCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        worker.getLooper().quit();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ camera

    private void openCamera() {
        if (rig.isOpen()) return;
        try {
            rig.open(new Runnable() {
                public void run() {
                    main.post(new Runnable() {
                        public void run() {
                            exposingSince = 0;
                            if (!shutterHeld) rig.shutterDone();
                        }
                    });
                }
            });
            lab.error = null;
            if (lab.screen == Lab.SHOOT && lab.limited()) rig.reviewOff();
            startPreview();
            onCamera = null;
            wanted = null;
            sync();
        } catch (Throwable t) {
            Log.e(TAG, "camera did not open", t);
            lab.error = "Camera unavailable";
        }
    }

    private void closeCamera() {
        rig.close();
        onCamera = null;
        wanted = null;
    }

    private void startPreview() {
        if (!surfaceReady || !rig.isOpen()) return;
        try {
            rig.preview(live.getHolder());
        } catch (Exception e) {                       // just reopened, the camera can refuse the first time
            Log.w(TAG, "preview", e);
            main.postDelayed(new Runnable() { public void run() { startPreview(); } }, 250);
        }
    }

    public void surfaceCreated(SurfaceHolder holder) { surfaceReady = true; startPreview(); }
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
    public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; }

    /** brings camera and card in line with the screen the lab is on */
    private void sync() {
        if (lab.screen != screen) {
            int from = screen;
            screen = lab.screen;
            boolean album = screen == Lab.SHEET || screen == Lab.PRINT;
            boolean wasAlbum = from == Lab.SHEET || from == Lab.PRINT;
            if (screen == Lab.LOADING) newRoll();
            if (screen == Lab.SHOOT && lab.limited()) rig.reviewOff();
            if (from == Lab.SHOOT) rig.reviewBack();
            if (screen == Lab.REWIND) sweep(lab.loaded.id, SWEEPS);
            if (album && !wasAlbum) {                 // the camera will not decode photos while it is held
                closeCamera();
                lab.prints = lab.developing ? rolls.since(rollStart) : rolls.onCard();
            } else if (wasAlbum && !album && resumed) {
                openCamera();
            }
            live.setVisibility(album ? View.INVISIBLE : View.VISIBLE);
        }
        if (!rig.isOpen()) return;
        Film film = screen == Lab.SHELF ? lab.focused() : lab.loaded;
        if (film == wanted) return;
        wanted = film;
        main.removeCallbacks(applyLook);
        // on the shelf, wait for the scrolling to stop
        main.postDelayed(applyLook, screen == Lab.SHELF ? SETTLE_MS : 0);
    }

    private final Runnable applyLook = new Runnable() {
        public void run() {
            if (!rig.isOpen() || wanted == onCamera) return;
            try {
                rig.load(wanted);
                onCamera = wanted;
            } catch (RuntimeException e) {
                Log.e(TAG, "look not applied", e);
                lab.error = "Film not applied";
                view.invalidate();
            }
        }
    };

    // ------------------------------------------------------------------ card

    private static File dcim() { return new File(Environment.getExternalStorageDirectory(), "DCIM"); }

    private void markCard() {
        worker.post(new Runnable() { public void run() { rolls.mark(dcim()); } });
    }

    private void newRoll() {
        getPreferences(MODE_PRIVATE).edit().putString("film", lab.loaded.id).putInt("length", lab.length).commit();
        chain++;                                      // ends the sweeps still running for the last one
        worker.post(new Runnable() { public void run() { rolls.mark(dcim()); rolls.newRoll(); rollStart = rolls.count(); } });
    }

    /** looks for new pictures until they have been written out, and counts them on the roll */
    private void sweep(String film, int times) { sweep(film, times, ++chain); }

    private void sweep(final String film, final int times, final int of) {
        worker.post(new Runnable() {
            public void run() {
                if (of != chain) return;
                final int added = rolls.sweep(dcim(), film);
                if (added > 0) main.post(new Runnable() {
                    public void run() {
                        unwrittenSince = 0;
                        lab.exposed(added, SystemClock.uptimeMillis());
                        view.invalidate();
                    }
                });
                if (times > 1) worker.postDelayed(new Runnable() {
                    public void run() { sweep(film, times - 1, of); }
                }, SWEEP_MS);
            }
        });
    }

    // ------------------------------------------------------------------ pictures for the contact sheet

    private final Map<String, Bitmap> thumbs = new HashMap<String, Bitmap>();
    private final Set<String> decoding = new HashSet<String>();
    private String fullPath;
    private Bitmap full;

    public Bitmap thumb(final String path) {
        Bitmap ready = thumbs.get(path);
        if (ready == null && decoding.add(path)) decode(path, false);
        return ready;
    }

    public Bitmap full(String path) {
        if (path.equals(fullPath)) return full;
        if (decoding.add("full:" + path)) decode(path, true);
        return null;
    }

    private void decode(final String path, final boolean big) {
        worker.post(new Runnable() {
            public void run() {
                Bitmap found = null;
                try {
                    if (!big) {
                        byte[] embedded = new ExifInterface(path).getThumbnail();
                        if (embedded != null) found = BitmapFactory.decodeByteArray(embedded, 0, embedded.length);
                    }
                    if (found == null) found = shrunk(path, big ? 960 : 200);
                } catch (Throwable t) {                              // including out of memory
                    Log.w(TAG, "cannot show " + path, t);
                }
                if (found == null) found = Bitmap.createBitmap(3, 2, Bitmap.Config.RGB_565);
                final Bitmap bitmap = found;
                main.post(new Runnable() {
                    public void run() {
                        if (big) {
                            fullPath = path;
                            full = bitmap;
                            decoding.remove("full:" + path);
                        } else {
                            if (thumbs.size() > 60) thumbs.clear();
                            thumbs.put(path, bitmap);
                            decoding.remove(path);
                        }
                        view.invalidate();
                    }
                });
            }
        });
    }

    private static Bitmap shrunk(String path, int width) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, options);
        options.inSampleSize = 1;
        while (options.outWidth / (options.inSampleSize * 2) >= width) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(path, options);
    }

    // ------------------------------------------------------------------ screen and keys

    /** the panel's shape: its pixels are not square on every body */
    private static float displayAspect() {
        try {
            Class<?> c = Class.forName("com.sony.scalar.hardware.avio.DisplayManager");
            Object manager = c.newInstance();
            Object device = c.getMethod("getActiveDevice").invoke(manager);
            Object info = c.getMethod("getDeviceInfo", String.class).invoke(manager, device);
            switch (info.getClass().getField("aspect").getInt(info)) {
                case 1: return 3f / 2;
                case 2: return 16f / 9;
                case 3: return 4f / 3;
                case 4: return 5f / 3;
                case 5: return 11f / 9;
                default: return 0;
            }
        } catch (Throwable notSony) {
            return 0;
        }
    }

    private final class LabView extends View {
        LabView(Context context) { super(context); }

        @Override
        protected void onDraw(Canvas canvas) {
            float shape = aspect > 0 ? aspect : getWidth() / (float) getHeight();
            lab.width = Math.round(Lab.H * shape);
            canvas.save();
            canvas.scale(getWidth() / (float) lab.width, getHeight() / (float) Lab.H);
            long now = SystemClock.uptimeMillis();
            boolean moving = lab.draw(canvas, now);
            moving |= lab.curtain(canvas, pressedAt, now);
            canvas.restore();
            if (lab.screen != screen) main.post(new Runnable() { public void run() { sync(); } });
            if (moving) invalidate();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        long now = SystemClock.uptimeMillis();
        boolean exposing = exposingSince != 0 && now - exposingSince < STUCK_MS;
        // leaving while the picture is being written hangs the camera
        boolean capturing = exposing || (unwrittenSince != 0 && now - unwrittenSince < STUCK_MS);
        boolean repeat = event.getRepeatCount() > 0;
        switch (event.getScanCode()) {
            case LEFT: case 523: case 526: case 529: case 634: lab.left(now); break;
            case RIGHT: case 522: case 525: case 528: case 635: lab.right(now); break;
            case UP: lab.up(now); break;
            case DOWN: if (!capturing) lab.down(now); break;
            case CENTRE: if (!repeat) lab.enter(now); break;
            case MENU: case SK1: case TRASH: case SK2:
                if (!repeat && !capturing && !lab.back(now)) finish();
                break;
            case PLAY: if (!repeat && !capturing) lab.sheet(now); break;
            case HALF: if (lab.screen == Lab.SHOOT && !repeat) rig.focus(); break;
            case FULL:
                if (lab.screen == Lab.SHOOT && !repeat && !exposing && rig.isOpen() && onCamera == lab.loaded) {
                    shutterHeld = true;
                    if (rig.shoot()) {
                        exposingSince = unwrittenSince = pressedAt = now;
                        sweep(lab.loaded.id, SWEEPS);
                    }
                }
                break;
            default: return super.onKeyDown(keyCode, event);
        }
        sync();
        view.invalidate();
        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        switch (event.getScanCode()) {
            case HALF: if (lab.screen == Lab.SHOOT && rig.isOpen()) rig.unfocus(); return true;
            case FULL:
                if (shutterHeld && rig.isOpen()) rig.shutterDone();
                shutterHeld = false;
                return true;
            case LEFT: case RIGHT: case UP: case DOWN: case CENTRE: case MENU: case SK1: case TRASH: case SK2:
            case PLAY: case 522: case 523: case 525: case 526: case 528: case 529: case 634: case 635:
                return true;
            default: return super.onKeyUp(keyCode, event);
        }
    }

    @Override
    public void onBackPressed() {
        if (!lab.back(SystemClock.uptimeMillis())) finish();
        else { sync(); view.invalidate(); }
    }
}
