package android.graphics;

public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, FILTER_BITMAP_FLAG = 2;
    public enum Style { FILL, STROKE }
    public enum Align { LEFT, CENTER, RIGHT }
    int colour = 0xff000000;
    float stroke = 1, size = 12;
    Style style = Style.FILL;
    Align align = Align.LEFT;
    Typeface face = Typeface.DEFAULT;
    Shader shader;

    public Paint(int flags) {}
    public void setColor(int c) { colour = c; }
    public void setStyle(Style s) { style = s; }
    public void setTextSize(float s) { size = s; }
    public void setTextAlign(Align a) { align = a; }
    public void setTypeface(Typeface t) { face = t; }
    public void setShader(Shader s) { shader = s; }
    java.awt.Font font() { return new java.awt.Font(face.family, face.weight, 1).deriveFont(size); }
    public float measureText(String s) {
        return (float) font().getStringBounds(s, new java.awt.font.FontRenderContext(null, true, true)).getWidth();
    }
}
