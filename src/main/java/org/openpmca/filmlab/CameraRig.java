package org.openpmca.filmlab;

import android.content.SharedPreferences;
import android.hardware.Camera;
import android.util.Log;
import android.view.SurfaceHolder;

import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Sony's camera, reached by reflection so no Sony classes are needed to build. Everything set here is
 * put back on close, and remembered in preferences so a crash is undone at the next start.
 * Call from the main thread only.
 */
final class CameraRig {
    private static final String TAG = "FilmLab", SONY = "com.sony.scalar.hardware.CameraEx", SAVED = "restore:";
    private static final int[] IDENTITY = {1024, 0, 0, 0, 1024, 0, 0, 0, 1024};

    private final SharedPreferences prefs;
    private Object cameraEx, table;
    private Camera camera;
    /** this body takes a tone curve and a colour matrix */
    private boolean pipeline;

    CameraRig(SharedPreferences prefs) { this.prefs = prefs; }

    boolean isOpen() { return camera != null; }

    /** onShutter runs when the camera has taken the picture */
    void open(final Runnable onShutter) throws Exception {
        Class<?> cx = Class.forName(SONY);
        cameraEx = cx.getMethod("open", int.class, Class.forName(SONY + "$OpenOptions")).invoke(null, 0, null);
        camera = (Camera) call("getNormalCamera");
        try {
            Class<?> listener = Class.forName(SONY + "$ShutterListener");
            Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[]{listener},
                    new InvocationHandler() {
                        public Object invoke(Object self, Method method, Object[] args) {
                            if ("onShutter".equals(method.getName())) onShutter.run();
                            if ("hashCode".equals(method.getName())) return System.identityHashCode(self);
                            if ("equals".equals(method.getName())) return self == args[0];
                            return null;
                        }
                    });
            cx.getMethod("setShutterListener", listener).invoke(cameraEx, proxy);
        } catch (Exception e) { Log.w(TAG, "no shutter listener", e); }
        try {
            Object modifier = modifier(camera.getParameters());
            pipeline = flag(modifier, "isExtendedGammaTableSupported") && flag(modifier, "isRGBMatrixSupported");
        } catch (Exception e) { pipeline = false; }
    }

    void preview(SurfaceHolder holder) throws Exception {
        camera.setPreviewDisplay(holder);
        camera.startPreview();
    }

    /** puts the film's look on live view and on the pictures taken from now on; null takes it off */
    void load(Film film) {
        if (camera == null) return;
        if (film == null) { restore(); return; }
        final Camera.Parameters now = camera.getParameters();
        final Map<String, String> before = saved();
        // planned from what the camera held before this app touched it, so exposure shifts do not add up
        Map<String, String> plan = film.plan(new Film.Source() {
            public String get(String key) { return before.containsKey(key) ? before.get(key) : now.get(key); }
        }, pipeline);
        SharedPreferences.Editor keep = prefs.edit();
        for (String key : plan.keySet())
            if (!before.containsKey(key)) keep.putString(SAVED + key, now.get(key));
        keep.commit();
        // anything the last film set and this one does not goes back first
        Map<String, String> all = new HashMap<String, String>(before);
        all.putAll(plan);
        set(all);
        if (!pipeline) return;
        try {
            writeCurve(film.curve());
            writeMatrix(film.matrix());
            // a body can report the feature and drop the value without a word
            Object after = modifier(camera.getParameters());
            int[] held = (int[]) method(after, "getRGBMatrix").invoke(after);
            if (held == null || Arrays.equals(held, IDENTITY) && !Arrays.equals(film.matrix(), IDENTITY))
                throw new IllegalStateException("matrix not kept");
        } catch (Exception e) {
            Log.e(TAG, "curve and matrix refused, using the colour controls", e);
            clearPipeline();
            pipeline = false;
            load(film);
        }
    }

    private Object review;
    private int reviewWas = -1;

    /** no picture shown after each shot, as on film, until reviewBack */
    void reviewOff() {
        if (cameraEx == null) return;
        try {
            if (review == null) {
                review = Class.forName(SONY + "$AutoPictureReviewControl").newInstance();
                cameraEx.getClass().getMethod("setAutoPictureReviewControl", review.getClass()).invoke(cameraEx, review);
            }
            if (reviewWas < 0) reviewWas = (Integer) method(review, "getPictureReviewTime").invoke(review);
            method(review, "setPictureReviewTime", int.class).invoke(review, 0);
        } catch (Exception e) { Log.w(TAG, "review", e); }
    }

    void reviewBack() {
        if (review == null || reviewWas < 0) return;
        try { method(review, "setPictureReviewTime", int.class).invoke(review, reviewWas); }
        catch (Exception e) { Log.w(TAG, "review back", e); }
        reviewWas = -1;
    }

    void focus() { try { camera.autoFocus(null); } catch (RuntimeException e) { Log.w(TAG, "focus", e); } }

    void unfocus() { try { camera.cancelAutoFocus(); } catch (RuntimeException e) { Log.w(TAG, "unfocus", e); } }

    boolean shoot() {
        try { camera.takePicture(null, null, null); return true; }
        catch (RuntimeException e) { Log.w(TAG, "shutter", e); return false; }
    }

    /** the shutter key is up: without this Sony's camera does not take the next picture */
    void shutterDone() {
        try { if (cameraEx != null) call("cancelTakePicture"); } catch (Exception e) { Log.w(TAG, "cancel", e); }
    }

    void close() {
        if (cameraEx == null) return;
        reviewBack();
        try { restore(); } catch (RuntimeException e) { Log.e(TAG, "settings not restored", e); }
        try { camera.stopPreview(); } catch (RuntimeException e) { Log.w(TAG, "stop", e); }
        try { call("release"); } catch (Exception e) { Log.e(TAG, "release", e); }
        cameraEx = null;
        camera = null;
        table = null;
        review = null;
    }

    private void restore() {
        if (pipeline) clearPipeline();
        Map<String, String> before = saved();
        if (before.isEmpty()) return;
        set(before);
        SharedPreferences.Editor gone = prefs.edit();
        for (String key : before.keySet()) gone.remove(SAVED + key);
        gone.commit();
    }

    private Map<String, String> saved() {
        Map<String, String> out = new HashMap<String, String>();
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet())
            if (e.getKey().startsWith(SAVED)) out.put(e.getKey().substring(SAVED.length()), String.valueOf(e.getValue()));
        return out;
    }

    private void set(Map<String, String> values) {
        Camera.Parameters p = camera.getParameters();
        for (Map.Entry<String, String> e : values.entrySet()) p.set(e.getKey(), e.getValue());
        try {
            camera.setParameters(p);
        } catch (RuntimeException refused) {                   // one at a time, so one refusal does not lose the rest
            for (Map.Entry<String, String> e : values.entrySet()) {
                try {
                    Camera.Parameters one = camera.getParameters();
                    one.set(e.getKey(), e.getValue());
                    camera.setParameters(one);
                } catch (RuntimeException ignored) { Log.w(TAG, "refused " + e.getKey() + "=" + e.getValue()); }
            }
        }
    }

    private void writeCurve(int[] curve) throws Exception {
        Object next = call("createGammaTable");
        method(next, "setPictureEffectGammaForceOff", boolean.class).invoke(next, true);
        byte[] bytes = new byte[curve.length * 2];
        for (int i = 0; i < curve.length; i++) {
            bytes[2 * i] = (byte) curve[i];
            bytes[2 * i + 1] = (byte) (curve[i] >> 8);
        }
        method(next, "write", java.io.InputStream.class).invoke(next, new ByteArrayInputStream(bytes));
        setCurve(next);
    }

    private void setCurve(Object next) throws Exception {
        cameraEx.getClass().getMethod("setExtendedGammaTable", Class.forName(SONY + "$GammaTable"))
                .invoke(cameraEx, next);
        if (table != null) method(table, "release").invoke(table);
        table = next;
    }

    private void writeMatrix(int[] matrix) throws Exception {
        Camera.Parameters p = camera.getParameters();
        Object modifier = modifier(p);
        method(modifier, "setRGBMatrix", int[].class).invoke(modifier, (Object) matrix);
        camera.setParameters(p);
    }

    private void clearPipeline() {
        try { setCurve(null); } catch (Exception e) { Log.e(TAG, "curve not cleared", e); }
        try { writeMatrix(IDENTITY); } catch (Exception e) { Log.e(TAG, "matrix not cleared", e); }
    }

    private Object modifier(Camera.Parameters p) throws Exception {
        return cameraEx.getClass().getMethod("createParametersModifier", Camera.Parameters.class).invoke(cameraEx, p);
    }

    private Object call(String name) throws Exception {
        return cameraEx.getClass().getMethod(name).invoke(cameraEx);
    }

    private static Method method(Object on, String name, Class<?>... args) throws NoSuchMethodException {
        return on.getClass().getMethod(name, args);
    }

    private static boolean flag(Object on, String name) throws Exception {
        return (Boolean) method(on, name).invoke(on);
    }
}
