package android.graphics;

public class Typeface {
    final String family;
    final int weight;
    private Typeface(String family, int weight) { this.family = family; this.weight = weight; }
    public static final Typeface DEFAULT = new Typeface("SansSerif", java.awt.Font.PLAIN);
    public static final Typeface DEFAULT_BOLD = new Typeface("SansSerif", java.awt.Font.BOLD);
    public static final Typeface MONOSPACE = new Typeface("Monospaced", java.awt.Font.PLAIN);
}
