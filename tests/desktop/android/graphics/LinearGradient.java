package android.graphics;

public class LinearGradient extends Shader {
    public LinearGradient(float x0, float y0, float x1, float y1, int from, int to, Shader.TileMode mode) {
        paint = new java.awt.GradientPaint(x0, y0, new java.awt.Color(from, true), x1, y1, new java.awt.Color(to, true));
    }
}
