package org.openpmca.filmlab;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The film stocks. A look is a tone curve (one, shared by R, G and B) followed by a 3x3 colour
 * matrix, which is what the camera's image pipeline accepts. Bodies without that get the nearest
 * settings of their own colour controls instead. The shelf previews run the same curve and matrix.
 * The numbers are hand-tuned impressions, not measurements of the films. No Android here.
 */
public final class Film {
    public final String id, brand, name;
    public final int iso, color;
    private boolean mono;
    // tone: black and white points, midtone power, S-curve strength
    private float black, white, gamma, punch;
    // colour: for mono, red/green/blue are how much each channel counts towards grey
    private float chroma, red, green, blue, redToGreen, blueToGreen;
    private int kelvin, exposure, sharpness;
    // the stand-in on bodies without curve and matrix
    private String style;
    private int saturation, contrast, amber, magenta;

    private Film(String id, String brand, String name, int iso, int color) {
        this.id = id; this.brand = brand; this.name = name; this.iso = iso; this.color = color;
    }

    private Film tone(float black, float white, float gamma, float punch) {
        this.black = black; this.white = white; this.gamma = gamma; this.punch = punch;
        return this;
    }

    private Film colour(float chroma, float red, float green, float blue, float redToGreen, float blueToGreen) {
        this.chroma = chroma; this.red = red; this.green = green; this.blue = blue;
        this.redToGreen = redToGreen; this.blueToGreen = blueToGreen;
        return this;
    }

    private Film mono(float red, float green, float blue) {
        mono = true; this.red = red; this.green = green; this.blue = blue;
        style = "mono";
        return this;
    }

    private Film standIn(String style, int saturation, int contrast, int amber, int magenta) {
        this.style = style; this.saturation = saturation; this.contrast = contrast;
        this.amber = amber; this.magenta = magenta;
        return this;
    }

    private Film shoot(int exposure, int sharpness, int kelvin) {
        this.exposure = exposure; this.sharpness = sharpness; this.kelvin = kelvin;
        return this;
    }

    private static Film film(String id, String brand, String name, int iso, int color) {
        return new Film(id, brand, name, iso, color);
    }

    public static final Film[] ALL = {
        film("portra160", "Kodak", "Portra 160", 160, 0xffe8b98a).tone(.028f, .985f, .95f, .06f)
            .colour(.90f, 1.025f, 1f, .965f, .03f, 0f).standIn("portrait", -1, -2, 2, 1).shoot(1, 0, 0),
        film("portra400", "Kodak", "Portra 400", 400, 0xffd9966b).tone(.035f, .985f, .92f, .12f)
            .colour(.95f, 1.045f, 1f, .945f, .04f, .02f).standIn("portrait", 0, -1, 3, 0).shoot(1, 0, 0),
        film("portra800", "Kodak", "Portra 800", 800, 0xffb8735c).tone(.045f, .975f, .91f, .22f)
            .colour(1.02f, 1.06f, .995f, .93f, .04f, .03f).standIn("portrait", 0, 0, 3, 2).shoot(1, -1, 0),
        film("gold200", "Kodak", "Gold 200", 200, 0xffe0a526).tone(.022f, .99f, .95f, .28f)
            .colour(1.12f, 1.085f, 1.01f, .865f, .05f, 0f).standIn("standard", 1, 0, 5, 1).shoot(1, 0, 0),
        film("color200", "Kodak", "ColorPlus 200", 200, 0xffc9702e).tone(.04f, .97f, .97f, .18f)
            .colour(.98f, 1.065f, .99f, .90f, .03f, .04f).standIn("standard", 0, 1, 4, 2).shoot(0, -1, 0),
        film("ektar100", "Kodak", "Ektar 100", 100, 0xffc2453a).tone(.005f, .995f, 1.04f, .42f)
            .colour(1.30f, 1.035f, .985f, .975f, -.04f, 0f).standIn("vivid", 2, 1, 1, 1).shoot(0, 1, 0),
        film("e100", "Kodak", "Ektachrome E100", 100, 0xff3f7fc4).tone(.008f, .995f, 1.02f, .34f)
            .colour(1.12f, .965f, 1f, 1.055f, 0f, 0f).standIn("clear", 1, 1, -2, 0).shoot(-1, 0, 0),
        film("trix400", "Kodak", "Tri-X 400", 400, 0xff8c8c8c).tone(.01f, .99f, 1.02f, .48f)
            .mono(.40f, .48f, .12f).standIn("mono", 0, 2, 0, 0).shoot(0, 2, 0),
        film("tmax100", "Kodak", "T-Max 100", 100, 0xffb4b4b4).tone(.006f, .992f, 1f, .26f)
            .mono(.27f, .63f, .10f).standIn("mono", 0, 0, 0, 0).shoot(0, 3, 0),
        film("velvia50", "Fujifilm", "Velvia 50", 50, 0xff8a3f9e).tone(0f, .995f, 1.10f, .50f)
            .colour(1.42f, 1.015f, .975f, 1.02f, -.06f, -.03f).standIn("vivid", 3, 2, 0, 2).shoot(-1, 1, 0),
        film("provia100", "Fujifilm", "Provia 100F", 100, 0xff2f62b0).tone(.01f, .995f, 1.01f, .30f)
            .colour(1.10f, .99f, 1f, 1.02f, 0f, 0f).standIn("standard", 1, 1, -1, 0).shoot(0, 0, 0),
        film("superia", "Fujifilm", "Superia 400", 400, 0xff3a9a63).tone(.025f, .985f, .98f, .28f)
            .colour(1.06f, .975f, 1.015f, .985f, -.02f, .07f).standIn("standard", 1, 0, -1, -3).shoot(0, 0, 0),
        film("hp5", "Ilford", "HP5 Plus", 400, 0xff5f7a70).tone(.04f, .975f, .95f, .24f)
            .mono(.30f, .59f, .11f).standIn("mono", 0, -1, 0, 0).shoot(1, 1, 0),
        film("delta3200", "Ilford", "Delta 3200", 3200, 0xff47505c).tone(.07f, .965f, .88f, .34f)
            .mono(.34f, .52f, .14f).standIn("mono", 0, 1, 0, 0).shoot(0, 0, 0),
        film("cine50d", "CineStill", "50D", 50, 0xff3fa9a0).tone(.03f, .975f, .97f, .20f)
            .colour(1f, 1.01f, .995f, 1.005f, -.02f, .04f).standIn("neutral", -1, -1, -1, 1).shoot(0, 0, 5500),
        film("cine800t", "CineStill", "800T", 800, 0xffd2455f).tone(.04f, .975f, .93f, .22f)
            .colour(1f, .96f, .995f, 1.06f, -.02f, .07f).standIn("neutral", 0, 0, -1, 1).shoot(1, 0, 3200),
    };

    public static int indexOf(String id) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].id.equals(id)) return i;
        return -1;
    }

    public boolean mono() { return mono; }

    /** 1024 entries of 10 bits; entry i = i would leave the camera's own tones. Never falls. */
    public int[] curve() {
        int[] c = new int[1024];
        for (int i = 0; i < 1024; i++) {
            double t = Math.pow(i / 1023.0, gamma);
            t += punch * (t * t * (3 - 2 * t) - t);
            c[i] = clamp((int) Math.round((black + (white - black) * t) * 1023), 0, 1023);
        }
        return c;
    }

    /** row-major, one row per output channel, 1024 = 1.0 */
    public int[] matrix() {
        double[] m = new double[9];
        double[] gain = {red, green, blue};
        if (mono) {
            for (int i = 0; i < 9; i++) m[i] = gain[i % 3] / (red + green + blue);
        } else {
            double[] luma = {.299, .587, .114};
            for (int row = 0; row < 3; row++)
                for (int col = 0; col < 3; col++)
                    m[row * 3 + col] = (1 - chroma) * luma[col] + (row == col ? chroma : 0);
            // hue twists, each taken off the diagonal so a grey keeps its level
            m[3] += redToGreen; m[4] -= redToGreen;
            m[5] += blueToGreen; m[4] -= blueToGreen;
            for (int i = 0; i < 9; i++) m[i] *= gain[i / 3];
        }
        int[] out = new int[9];
        for (int i = 0; i < 9; i++) out[i] = (int) Math.round(m[i] * 1024);
        return out;
    }

    /** the look on ARGB pixels, in the camera's order: curve, then matrix */
    public int[] develop(int[] src) {
        int[] curve = curve(), m = matrix(), out = new int[src.length];
        double push = Math.pow(2, exposure / 3.0 * 0.6);
        // the preview scene is daylight: a tungsten white balance turns it blue
        double cast = kelvin > 0 ? (kelvin - 5500) / 5500.0 * 0.5 : 0;
        int[] r = table(curve, push * (1 + cast)), g = table(curve, push), b = table(curve, push * (1 - cast));
        for (int i = 0; i < src.length; i++) {
            int p = src[i];
            int red = r[(p >> 16) & 255], green = g[(p >> 8) & 255], blue = b[p & 255];
            out[i] = 0xff000000
                    | to8(m[0] * red + m[1] * green + m[2] * blue) << 16
                    | to8(m[3] * red + m[4] * green + m[5] * blue) << 8
                    | to8(m[6] * red + m[7] * green + m[8] * blue);
        }
        return out;
    }

    private static int[] table(int[] curve, double gain) {
        int[] t = new int[256];
        for (int v = 0; v < 256; v++) t[v] = curve[clamp((int) (v * gain * 1023 / 255 + .5), 0, 1023)];
        return t;
    }

    private static int to8(int q10) { return (clamp(q10 >> 10, 0, 1023) * 255 + 511) / 1023; }

    /** what the camera says about its parameters */
    public interface Source { String get(String key); }

    /**
     * The camera parameters to set for this film. With pipeline the curve and matrix carry the look,
     * so the colour controls are left neutral. A key the camera does not have is left out (so all
     * that is set can be put back), as is a value the camera does not list.
     */
    public Map<String, String> plan(Source cam, boolean pipeline) {
        Map<String, String> out = new LinkedHashMap<String, String>();
        put(out, cam, "color-mode", mono ? "mono" : pipeline ? "standard" : style);
        put(out, cam, "saturation", String.valueOf(pipeline ? 0 : saturation));
        put(out, cam, "contrast", String.valueOf(pipeline ? 0 : contrast));
        put(out, cam, "sharpness", String.valueOf(sharpness));
        put(out, cam, "whitebalance", kelvin > 0 ? "color-temp" : "auto");
        if (kelvin > 0) put(out, cam, "color-temperture-white-balance", String.valueOf(kelvin)); // Sony's spelling
        put(out, cam, "light-balance-for-white-balance", String.valueOf(pipeline ? 0 : amber));
        put(out, cam, "color-compensation-for-white-balance", String.valueOf(pipeline ? 0 : magenta));
        put(out, cam, "picture-effect", "off");
        put(out, cam, "dro-mode", "off");
        put(out, cam, "exposure-compensation", String.valueOf(clamp(
                number(cam.get("exposure-compensation"), 0) + exposure,
                number(cam.get("min-exposure-compensation"), -15),
                number(cam.get("max-exposure-compensation"), 15))));
        // RAW alone would lose the look
        if ("raw".equals(cam.get("storage-fmt"))) put(out, cam, "storage-fmt", "rawjpeg");
        return out;
    }

    private static void put(Map<String, String> out, Source cam, String key, String value) {
        if (cam.get(key) == null) return;
        String allowed = cam.get(key + "-values");
        if (allowed != null && !("," + allowed + ",").contains("," + value + ",")) return;
        out.put(key, value);
    }

    private static int number(String s, int fallback) {
        if (s == null) return fallback;
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    static int clamp(int v, int lo, int hi) { return v < lo ? lo : v > hi ? hi : v; }
}
