package org.openpmca.filmlab;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Host checks, no test library: run with test.sh. */
public class FilmLabTest {
    private static int checks;

    private static void check(boolean ok, String what) {
        checks++;
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) throws Exception {
        films();
        plan();
        rolls();
        screens();
        System.out.println("OK " + checks + " checks");
    }

    private static void films() {
        Set<String> ids = new HashSet<String>();
        for (Film f : Film.ALL) {
            check(ids.add(f.id), "duplicate " + f.id);
            int[] curve = f.curve(), m = f.matrix();
            for (int i = 1; i < 1024; i++) check(curve[i] >= curve[i - 1], f.id + " curve falls at " + i);
            check(curve[0] >= 0 && curve[1023] <= 1023, f.id + " curve range");
            for (int i = 0; i < 9; i++) check(Math.abs(m[i]) <= 1800, f.id + " matrix entry " + m[i]);
            for (int row = 0; row < 3; row++) {             // a grey stays close to grey
                int sum = m[row * 3] + m[row * 3 + 1] + m[row * 3 + 2];
                check(Math.abs(sum - 1024) <= 200, f.id + " row " + row + " sums to " + sum);
            }
            if (f.mono()) {
                int out = f.develop(new int[]{0xffc04020})[0];
                check(((out >> 16) & 255) == ((out >> 8) & 255) && ((out >> 8) & 255) == (out & 255), f.id + " not grey");
            }
        }
        int grey = 0xff808080;
        int tungsten = Film.ALL[Film.indexOf("cine800t")].develop(new int[]{grey})[0];
        check((tungsten & 255) > ((tungsten >> 16) & 255), "800T is blue in daylight");
        int gold = Film.ALL[Film.indexOf("gold200")].develop(new int[]{grey})[0];
        check(((gold >> 16) & 255) > (gold & 255), "Gold is warm");
    }

    private static Film.Source source(final Map<String, String> m) {
        return new Film.Source() { public String get(String k) { return m.get(k); } };
    }

    private static void plan() {
        Map<String, String> cam = new HashMap<String, String>();
        for (String k : new String[]{"color-mode", "saturation", "contrast", "sharpness", "whitebalance",
                "light-balance-for-white-balance", "picture-effect", "storage-fmt"}) cam.put(k, "0");
        cam.put("color-mode-values", "standard,vivid,mono");
        cam.put("exposure-compensation", "14");
        cam.put("max-exposure-compensation", "15");
        cam.put("min-exposure-compensation", "-15");
        cam.put("storage-fmt", "raw");
        Film portra = Film.ALL[Film.indexOf("portra400")];
        Map<String, String> matrix = portra.plan(source(cam), true);
        check("standard".equals(matrix.get("color-mode")), "neutral style under the matrix");
        check("0".equals(matrix.get("saturation")), "no saturation under the matrix");
        check("15".equals(matrix.get("exposure-compensation")), "exposure clamped");
        check("rawjpeg".equals(matrix.get("storage-fmt")), "RAW alone gains a JPEG");
        check(!matrix.containsKey("dro-mode"), "a key the camera lacks is left alone");
        Map<String, String> plain = portra.plan(source(cam), false);
        check(!plain.containsKey("color-mode"), "a style the camera does not list is left out");
        check("3".equals(plain.get("light-balance-for-white-balance")), "stand-in warmth");
    }

    private static void rolls() throws Exception {
        File root = File.createTempFile("filmlab", "");
        check(root.delete() && root.mkdir(), "temp dir");
        File dcim = new File(root, "DCIM"), folder = new File(dcim, "100MSDCF"), log = new File(root, "rolls.tsv");
        check(folder.mkdirs(), "dcim");
        write(new File(folder, "DSC00001.JPG"), 10);
        Rolls rolls = new Rolls(log);
        rolls.mark(dcim);
        rolls.newRoll();
        File shot = new File(folder, "DSC00002.JPG");
        write(shot, 5);
        check(rolls.sweep(dcim, "gold200") == 0, "not counted while it may still be growing");
        write(shot, 20);
        check(rolls.sweep(dcim, "gold200") == 0, "it grew");
        check(rolls.sweep(dcim, "gold200") == 1, "written out");
        check(rolls.sweep(dcim, "gold200") == 0, "counted once");
        Rolls again = new Rolls(log);
        check(again.onCard().size() == 1 && again.onCard().get(0).frame == 1, "read back");
        write(shot, 3);
        check(again.onCard().isEmpty(), "another photo under the same name is not ours");
        for (File f : new File[]{shot, new File(folder, "DSC00001.JPG"), folder, dcim, log, root}) f.delete();
    }

    private static void write(File f, int bytes) throws Exception {
        FileOutputStream out = new FileOutputStream(f);
        out.write(new byte[bytes]);
        out.close();
    }

    private static void screens() {
        Lab lab = new Lab();
        lab.left(0);
        lab.left(0);
        check(lab.selected == 0 && lab.focused() == null, "the shelf stops at the prints tile");
        for (int i = 0; i < 99; i++) lab.right(0);
        check(lab.selected == Film.ALL.length, "and at the last film");
        lab.enter(1000);
        check(lab.screen == Lab.LOADING && lab.loaded == Film.ALL[Film.ALL.length - 1], "loading");
        lab.tick(1000 + Lab.LOAD_MS);
        check(lab.screen == Lab.SHOOT, "loaded");
        lab.sheet(5000);
        check(lab.screen == Lab.SHEET && lab.back(5001) && lab.screen == Lab.SHOOT, "prints and back");
        check(lab.back(6000) && lab.screen == Lab.REWIND, "rewind");
        lab.tick(6000 + Lab.REWIND_MS);
        check(lab.screen == Lab.SHELF, "shelf");
        check(!lab.back(9000), "menu on the shelf closes");

        // a 24-exposure roll: no peeking, and when it runs out it rewinds and develops by itself
        lab.length = 0;
        lab.up(9500);
        lab.up(9500);
        lab.up(9500);
        check(lab.length == 0 && Lab.LENGTHS[lab.length] == 24, "up cycles the roll length");
        lab.enter(10000);
        lab.tick(10000 + Lab.LOAD_MS);
        check(lab.screen == Lab.SHOOT && lab.limited(), "a roll with an end");
        lab.sheet(13000);
        check(lab.screen == Lab.SHOOT, "no peeking at the prints mid-roll");
        lab.exposed(23, 14000);
        check(lab.screen == Lab.SHOOT, "one left");
        lab.exposed(1, 15000);
        check(lab.screen == Lab.REWIND && lab.finished, "the last frame rewinds the roll");
        lab.tick(15000 + Lab.REWIND_MS);
        check(lab.screen == Lab.REWIND, "a moment on the end of the roll");
        lab.tick(15000 + Lab.REWIND_MS + 700);
        check(lab.screen == Lab.SHEET && lab.developing && !lab.finished, "then its prints, developing");
        check(lab.back(20000) && lab.screen == Lab.SHELF && !lab.developing, "back to the shelf");
        lab.length = 2;
        lab.enter(21000);
        lab.tick(21000 + Lab.LOAD_MS);
        lab.exposed(500, 25000);
        check(lab.screen == Lab.SHOOT && !lab.limited(), "an endless roll never ends");
        lab.sheet(26000);
        check(lab.screen == Lab.SHEET, "and can be looked at any time");
    }
}
