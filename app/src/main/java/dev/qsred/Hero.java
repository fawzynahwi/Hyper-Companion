package dev.qsred;
import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.widget.LinearLayout;

/** Header panel: an accent gradient with slowly drifting orbs of light. */
class Hero extends LinearLayout {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private final int accent;
    private final float d;
    Hero(Context c, int accent) {
        super(c);
        this.accent = accent;
        d = getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        setGravity(android.view.Gravity.BOTTOM);
        setWillNotDraw(false);
    }
    static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
            (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
            (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), t = SystemClock.uptimeMillis() / 2600f;
        clip.reset();
        clip.addRoundRect(0, 0, w, h, 36 * d, 36 * d, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        p.setShader(new LinearGradient(0, 0, w, h, accent, mix(accent, Color.BLACK, 0.68f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        orb(c, w * (0.82f + 0.08f * (float) Math.sin(t)), h * (0.18f + 0.15f * (float) Math.cos(t)), h * 0.8f, 0x66FFFFFF);
        orb(c, w * (0.45f + 0.2f * (float) Math.cos(t * 0.7f)), h * 1.05f, h * 0.7f, 0x55000000 | (mix(accent, 0xFFFF9A3C, 0.6f) & 0xFFFFFF));
        c.restore();
        postInvalidateDelayed(32);
    }
    private void orb(Canvas c, float x, float y, float r, int color) {
        p.setShader(new RadialGradient(x, y, r, color, color & 0xFFFFFF, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }
}
