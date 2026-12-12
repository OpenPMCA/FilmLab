package org.openpmca.filmlab;

/** The picture every film is previewed on, painted in code: dusk over a lake. No Android here. */
final class Scene {
    static final int W = 240, H = 160;
    private static final int HORIZON = 94;

    static int[] render() {
        int[] px = new int[W * H];
        for (int y = 0; y < H; y++)
            for (int x = 0; x < W; x++) {
                int c;
                if (y < HORIZON) {
                    c = above(x, y);
                } else {                                   // the lake mirrors what is above it
                    int ripple = (int) (Math.sin(y * 1.9 + noise(x / 9f, y / 2f) * 6) * (y - HORIZON) / 9);
                    int my = Math.max(0, 2 * HORIZON - y - 1);
                    c = mix(above(clamp(x + ripple), my), 0xff16303f, 0.34f);
                    if (noise(x / 14f, y * 0.9f) > 0.72f) c = mix(c, 0xffcfd8d6, 0.16f);
                }
                px[y * W + x] = c;
            }
        meadow(px);
        cabin(px, 162, 112);
        pine(px, 20, 158, 74); pine(px, 40, 160, 52); pine(px, 222, 160, 62); pine(px, 204, 158, 40);
        canoe(px, 92, 118);
        return px;
    }

    private static int above(int x, int y) {
        float t = y / (float) HORIZON;
        int c = t < 0.55f ? mix(0xff2b5c9e, 0xff8fb4d4, t / 0.55f) : mix(0xff8fb4d4, 0xffffc58a, (t - 0.55f) / 0.45f);
        float d = (float) Math.sqrt((x - 172) * (x - 172) + (y - 50) * (y - 50));
        c = mix(c, 0xfffff1c2, Math.max(0, 1 - d / 52f) * 0.75f);
        c = mix(c, 0xfffffbe8, edge(9 - d));
        float cloud = noise(x / 26f, y / 7f) * 0.7f + noise(x / 9f, y / 4f) * 0.3f;
        if (y < 56 && cloud > 0.55f) c = mix(c, 0xfff6d9cf, (cloud - 0.55f) * 2.2f);
        // three ridges, back to front
        float far = 52 + 26 * noise(x / 38f, 3) + 7 * noise(x / 11f, 9);
        float snow = Math.max(0, 66 - far) * 0.55f + 3 * noise(x / 3f, 2) - 1.5f;     // thins out down the slopes
        c = mix(c, mix(0xfff2e7e6, 0xff7d7fa8, edge(y - far - snow)), edge(y - far));
        float mid = 70 + 18 * noise(x / 30f, 21) + 4 * noise(x / 7f, 5);
        c = mix(c, 0xff4d5b7c, edge(y - mid));
        float near = 82 + 11 * noise(x / 24f, 40) + 2.5f * noise(x / 3f, 1);
        c = mix(c, 0xff24403f, edge(y - near));
        return c;
    }

    private static void meadow(int[] px) {
        for (int x = 0; x < W; x++) {
            float top = 128 + 12 * noise(x / 46f, 77) - Math.max(0, x - 130) * 0.14f;
            for (int y = (int) top - 1; y < H; y++) {
                if (y < 0) continue;
                float g = noise(x / 2f, y / 3f);
                int c = mix(0xff6f8f2e, 0xff33521f, (y - top) / 34f);
                c = mix(c, 0xffc9a23c, Math.max(0, g - 0.55f) * 1.6f);
                if (noise(x * 0.8f, y * 0.8f) > 0.83f) c = noise(x / 5f, 4) > 0.5f ? 0xffe8c93a : 0xffd95f4b;
                px[y * W + x] = mix(px[y * W + x], c, edge(y - top));
            }
        }
    }

    private static void cabin(int[] px, int left, int top) {
        for (int y = 0; y < 18; y++)
            for (int x = 0; x < 30; x++) set(px, left + x, top + y + 8, x < 3 ? 0xff7a1f1a : 0xffb23a2e);
        for (int y = 0; y < 10; y++)
            for (int x = 15 - y * 2; x <= 15 + y * 2; x++) set(px, left + x, top + y, 0xff3b2a2c);
        for (int y = 14; y < 21; y++)
            for (int x = 6; x < 12; x++) set(px, left + x, top + y, 0xffffd36b);
        for (int y = 15; y < 26; y++)
            for (int x = 19; x < 25; x++) set(px, left + x, top + y, 0xff4a2a20);
    }

    private static void pine(int[] px, int cx, int base, int height) {
        for (int i = 0; i < height; i++) {
            int y = base - height + i;
            int half = (int) (i * 0.22f + (i % 9) * 0.7f);
            if (i > height - 7) half = 2;
            for (int x = -half; x <= half; x++) set(px, cx + x, y, x < 0 ? 0xff1b3426 : 0xff10241b);
        }
    }

    private static void canoe(int[] px, int left, int top) {
        for (int x = 0; x < 34; x++) {
            int lift = x < 5 ? 5 - x : x > 28 ? x - 28 : 0;
            for (int y = 3 - lift / 2; y < 7 - lift / 3; y++) set(px, left + x, top + y, 0xffd0492f);
        }
        for (int y = -5; y < 3; y++) for (int x = 14; x < 19; x++) set(px, left + x, top + y, 0xffe9b23c);
        for (int y = -10; y < -5; y++) for (int x = 15; x < 19; x++) set(px, left + x, top + y, 0xffc98a68);
    }

    private static void set(int[] px, int x, int y, int c) {
        if (x >= 0 && x < W && y >= 0 && y < H) px[y * W + x] = c;
    }

    private static int clamp(int x) { return x < 0 ? 0 : x >= W ? W - 1 : x; }

    /** 0 above a boundary, 1 below it, blended over one pixel */
    private static float edge(float d) { return d <= -0.5f ? 0 : d >= 0.5f ? 1 : d + 0.5f; }

    static int mix(int a, int b, float t) {
        if (t <= 0) return a;
        if (t >= 1) return b;
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return 0xff000000 | r << 16 | g << 8 | bl;
    }

    private static float hash(int x, int y) {
        int n = x * 374761393 + y * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xffff) / 65535f;
    }

    private static float noise(float x, float y) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y);
        float fx = x - ix, fy = y - iy;
        fx = fx * fx * (3 - 2 * fx); fy = fy * fy * (3 - 2 * fy);
        float a = hash(ix, iy) + (hash(ix + 1, iy) - hash(ix, iy)) * fx;
        float b = hash(ix, iy + 1) + (hash(ix + 1, iy + 1) - hash(ix, iy + 1)) * fx;
        return a + (b - a) * fy;
    }
}
