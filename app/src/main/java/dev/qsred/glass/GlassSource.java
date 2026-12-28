package dev.qsred.glass;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.widget.FrameLayout;

/** Records its children into a RenderNode so GlassView can refract them. */
public class GlassSource extends FrameLayout {
    final Object node = Build.VERSION.SDK_INT >= 31 ? new RenderNode("src") : null;
    public GlassSource(Context c) { super(c); }
    protected void dispatchDraw(Canvas canvas) {
        if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated()) { super.dispatchDraw(canvas); return; }
        RenderNode n = (RenderNode) node;
        n.setPosition(0, 0, getWidth(), getHeight());
        RecordingCanvas r = n.beginRecording();
        try { super.dispatchDraw(r); } finally { n.endRecording(); }
        canvas.drawRenderNode(n);
    }
}
