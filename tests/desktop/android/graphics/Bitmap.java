package android.graphics;

import java.awt.image.BufferedImage;

public class Bitmap {
    public enum Config { RGB_565, ARGB_8888 }
    public final BufferedImage image;
    public Bitmap(BufferedImage image) { this.image = image; }
    public static Bitmap createBitmap(int[] colours, int w, int h, Config config) {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        i.setRGB(0, 0, w, h, colours, 0, w);
        return new Bitmap(i);
    }
    public int getWidth() { return image.getWidth(); }
    public int getHeight() { return image.getHeight(); }
}
