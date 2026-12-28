package dev.qsred.glass;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.view.View;

/** Frosted pill: blurred, saturated backdrop, a magnified rim and a light-catching edge. */
public class GlassView extends View {
    private GlassSource source;
    private float radius;
    private int tint;
    private Object body, lens;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    public GlassView(Context c) { super(c); }
    public void setSource(GlassSource s) { source = s; }
    public void setShape(int r, boolean unused) { radius = r; }
    public void setTint(int t) { tint = t; }

    private RenderNode capture(RenderNode n, float blur, float zoom) {
        int[] a = new int[2], b = new int[2];
        getLocationInWindow(a); source.getLocationInWindow(b);
        n.setPosition(0, 0, getWidth(), getHeight());
        ColorMatrix m = new ColorMatrix(); m.setSaturation(1.8f);
        n.setRenderEffect(RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(m),
            RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)));
        RecordingCanvas c = n.beginRecording();
        c.scale(zoom, zoom, getWidth() / 2f, getHeight() / 2f);
        c.translate(b[0] - a[0], b[1] - a[1]);
        c.drawRenderNode((RenderNode) source.node);
        n.endRecording();
        return n;
    }

    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        Path pill = new Path();
        pill.addRoundRect(0, 0, w, h, radius, radius, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(pill);
        if (Build.VERSION.SDK_INT >= 31 && canvas.isHardwareAccelerated() && source != null) {
            if (body == null) { body = new RenderNode("body"); lens = new RenderNode("lens"); }
            // Rim: zoomed and barely blurred, so content bends at the edge. Centre: frosted.
            canvas.drawRenderNode(capture((RenderNode) lens, 3 * d, 1.12f));
            float in = 7 * d;
            Path core = new Path();
            core.addRoundRect(in, in, w - in, h - in, radius - in, radius - in, Path.Direction.CW);
            canvas.save(); canvas.clipPath(core);
            canvas.drawRenderNode(capture((RenderNode) body, 18 * d, 1f));
            canvas.restore();
        }
        canvas.drawColor(tint);
        canvas.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.2f * d);
        paint.setShader(new LinearGradient(0, 0, w, h, new int[]{0xAAFFFFFF, 0x14FFFFFF, 0x55FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(d / 2, d / 2, w - d / 2, h - d / 2, radius, radius, paint);
    }
}
