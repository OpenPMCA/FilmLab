package org.openpmca.filmlab;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/** Draws FilmLab's screens on a desktop, over the preview scene standing in for the live view. */
public class Shots implements Lab.Photos {
    private static final int W = 854;
    private final int[] scene = Scene.render();

    private BufferedImage developed(Film film) {
        return Bitmap.createBitmap(film.develop(scene), Scene.W, Scene.H, Bitmap.Config.RGB_565).image;
    }

    public Bitmap thumb(String path) { return new Bitmap(developed(Film.ALL[path.length() % Film.ALL.length])); }
    public Bitmap full(String path) { return thumb(path); }

    private static void save(Lab lab, BufferedImage live, long now, long pressed, File to) throws Exception {
        BufferedImage out = new BufferedImage(W, Lab.H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, W, Lab.H);
        if (live != null) g.drawImage(live, 0, -45, W, 570, null);
        Canvas canvas = new Canvas(g);
        lab.draw(canvas, now);
        lab.curtain(canvas, pressed, now);
        g.dispose();
        ImageIO.write(out, "png", to);
    }

    /** a few frames so that anything easing into place has arrived */
    private static void settle(Lab lab, long until) {
        Graphics2D g = new BufferedImage(W, Lab.H, BufferedImage.TYPE_INT_RGB).createGraphics();
        for (long t = until - 1500; t < until; t += 16) lab.draw(new Canvas(g), t);
        g.dispose();
    }

    public static void all(File dir, File icon) throws Exception {
        Shots s = new Shots();
        dir.mkdirs();
        Lab lab = new Lab();
        lab.width = W;
        lab.photos = s;
        int[] pick = {2, 10, 16};
        String[] names = {"shelf-portra", "shelf-velvia", "shelf-cinestill"};
        for (int i = 0; i < pick.length; i++) {
            lab.selected = pick[i];
            settle(lab, 5000 * (i + 1));
            save(lab, s.developed(lab.focused()), 5000 * (i + 1), -10000, new File(dir, names[i] + ".png"));
        }
        // the longest label, focused and at the side
        for (int i = 0; i < 2; i++) {
            lab.selected = Film.indexOf("delta3200") + 1 + i;
            settle(lab, 16000 + i * 1000);
            save(lab, s.developed(lab.focused()), 16000 + i * 1000, -10000, new File(dir, "shelf-long-" + i + ".png"));
        }
        lab.selected = 0;
        settle(lab, 18000);
        save(lab, s.developed(Film.ALL[0]), 18000, -10000, new File(dir, "shelf-prints.png"));

        lab.selected = 4;
        lab.length = 0;
        lab.up(19900);
        settle(lab, 19990);
        save(lab, s.developed(lab.focused()), 20000 - 10, -10000, new File(dir, "shelf-length.png"));
        lab.length = 1;
        lab.enter(20000);
        long[] at = {150, 500, 1250, 1850, 2350};
        for (int i = 0; i < at.length; i++)
            save(lab, null, 20000 + at[i], -10000, new File(dir, "load-" + (i + 1) + ".png"));
        BufferedImage live = s.developed(lab.loaded);
        lab.tick(20000 + Lab.LOAD_MS);
        save(lab, live, 22550, -10000, new File(dir, "shoot-opening.png"));
        lab.exposed(12, 25000);
        save(lab, live, 27000, -10000, new File(dir, "shoot.png"));
        save(lab, live, 28060, 28000, new File(dir, "shutter.png"));
        lab.exposed(24, 29000);
        save(lab, null, 29300, -10000, new File(dir, "rewind.png"));
        lab.tick(29000 + Lab.REWIND_MS + 700);
        lab.prints = new ArrayList<Rolls.Shot>();
        for (int k = 0; k < 8; k++) lab.prints.add(new Rolls.Shot("/DCIM/R" + k + ".JPG", lab.loaded.id, k + 1, 1));
        save(lab, null, 29000 + Lab.REWIND_MS + 700 + 520, -10000, new File(dir, "developing.png"));
        lab.back(30500);
        lab.tick(31000);
        List<Rolls.Shot> prints = new ArrayList<Rolls.Shot>();
        for (int i = 0; i < 11; i++)
            prints.add(new Rolls.Shot("/DCIM/DSC" + "0000000000000000".substring(0, i + 1) + ".JPG",
                    Film.ALL[(i / 4) * 5].id, 12 - i, 1));
        lab.sheet(32000);
        lab.prints = prints;
        lab.right(33000);
        save(lab, null, 34000, -10000, new File(dir, "prints.png"));
        lab.enter(35000);
        save(lab, null, 36000, -10000, new File(dir, "print.png"));

        // the launcher icon is the app's own cassette
        BufferedImage i = new BufferedImage(48, 48, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = i.createGraphics();
        Canvas canvas = new Canvas(g);
        canvas.translate(24, 27);
        lab.canister(canvas, Film.ALL[Film.indexOf("gold200")], 0, 0, 0.4f, 0);
        g.dispose();
        ImageIO.write(i, "png", icon);
    }
}
